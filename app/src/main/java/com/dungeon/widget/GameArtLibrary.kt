package com.dungeon.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.util.LruCache
import org.json.JSONObject
import kotlin.math.atan2
import kotlin.math.roundToInt

/**
 * Offline graphics foundation for the game (not the home-screen widget).
 *
 * New artwork is added to assets/game_art without editing game logic.
 * Every character and equippable item uses the SAME sheet dimensions, frame
 * timing and pivot. Invalid or absent art never produces partial characters:
 * the old procedural renderer remains the compatibility fallback.
 */
internal object GameArtLibrary {
    private const val ROOT="game_art/"
    private const val CACHE_BYTES=12*1024*1024

    enum class Direction {
        N, NE, E, SE, S, SW, W, NW;
        companion object {
            fun fromVector(dx:Float,dy:Float):Direction{
                if(dx==0f && dy==0f)return S
                val clockwise=(atan2(dy.toDouble(),dx.toDouble())*
                    4.0/Math.PI).roundToInt()
                return values()[(clockwise+10)%8]
            }
            fun fromExploration(value:Int)=when(value){
                0->N;1->E;3->W;else->S
            }
        }
    }

    data class Clip(
        val count:Int,
        val frameMs:Int,
        val width:Int,
        val height:Int,
        val footX:Int,
        val footY:Int,
        val scale:Float
    ){
        fun frame(ageMs:Long):Int =
            ((ageMs.coerceAtLeast(0L)/frameMs.coerceAtLeast(1)) %
                count.coerceAtLeast(1)).toInt()
    }

    data class ItemPart(val slot:String,val family:String){
        val id:String get()="${slot}_${family}"
    }

    private class Cache(ctx:Context){
        private val assets=ctx.applicationContext.assets
        private val bitmaps=object:LruCache<String,Bitmap>(CACHE_BYTES){
            override fun sizeOf(key:String,value:Bitmap):Int=value.byteCount
        }
        private val missing=HashSet<String>()
        val clips:Map<String,Clip>

        init{
            val spec=JSONObject(assets.open(ROOT+"catalog.json")
                .bufferedReader(Charsets.UTF_8).use{it.readText()})
            val actors=spec.getJSONObject("actors")
            val hero=actors.getJSONObject("hero")
            val size=hero.getInt("frameSize")
            val pivot=hero.getJSONArray("footPivot")
            val scale=hero.getDouble("sceneScale").toFloat()
            val animations=hero.getJSONObject("animations")
            val parsed=mutableMapOf<String,Clip>()
            for(action in animations.keys()){
                val definition=animations.getJSONObject(action)
                parsed[action]=Clip(
                    definition.getInt("frames"),
                    definition.getInt("frameMs"),
                    size,size,
                    pivot.getInt(0),pivot.getInt(1),scale)
            }
            clips=parsed.toMap()
        }

        @Synchronized fun sheet(path:String):Bitmap?{
            bitmaps.get(path)?.let{return it}
            if(path in missing)return null
            return try{
                val options=BitmapFactory.Options().apply{
                    inScaled=false
                    inPreferredConfig=Bitmap.Config.ARGB_8888
                }
                val bmp=assets.open(ROOT+path).use{
                    BitmapFactory.decodeStream(it,null,options)
                }
                if(bmp==null) {
                    missing.add(path);null
                }else{
                    bitmaps.put(path,bmp);bmp
                }
            }catch(_:Exception){
                missing.add(path);null
            }
        }

        @Synchronized fun sheetForClip(path:String,clip:Clip):Bitmap?{
            val image=sheet(path)?:return null
            // No silent scaling of inconsistent AI-generated frames.
            if(image.width!=clip.width*clip.count ||
               image.height!=clip.height)return null
            return image
        }
    }

    @Volatile private var instance:Cache?=null
    private fun cache(context:Context):Cache{
        instance?.let{return it}
        return synchronized(this){
            instance?:Cache(context).also{instance=it}
        }
    }
    private val nearest=Paint().apply{isAntiAlias=false;isFilterBitmap=false}

    private fun path(actor:String,action:String,direction:Direction,layer:String)=
        "actors/$actor/$action/${direction.name}/$layer.png"

    /**
     * Draw any named world prop or enemy atlas frame at a chosen foot pivot.
     * This is the same low-level operation used by the layered hero.
     */
    fun drawSheetFrame(canvas:Canvas,bitmap:Bitmap,clip:Clip,frame:Int,
        x:Float,y:Float){
        val index=frame.coerceIn(0,clip.count-1)
        val src=Rect(index*clip.width,0,
            (index+1)*clip.width,clip.height)
        val left=x-clip.footX*clip.scale
        val top=y-clip.footY*clip.scale
        val dest=RectF(left,top,left+clip.width*clip.scale,
            top+clip.height*clip.scale)
        canvas.drawBitmap(bitmap,src,dest,nearest)
    }

    /**
     * Eight-direction render with equipment layering. False means not yet
     * production ready for this exact pose/item combination. Callers must
     * use their previous hero renderer instead of silently omitting armor.
     */
    fun drawHero(context:Context?,canvas:Canvas,x:Float,y:Float,
        h:HeroState,walk:Boolean,hitAge:Int,dx:Float,dy:Float,
        now:Long,forcedDirection:Direction?=null):Boolean{
        if(context==null)return false
        val cache=runCatching{cache(context)}.getOrNull()?:return false
        val action=when{
            hitAge in 0..570->"attack"
            h.exploreAction=="loot" || h.event=="chest"->"interact"
            walk->"walk"
            else->"idle"
        }
        val clip=cache.clips[action]?:return false
        val direction=forcedDirection?:when{
            (dx!=0f || dy!=0f) && hitAge<9000->
                Direction.fromVector(dx,dy)
            walk && (h.exploreX!=h.explorePreviousX ||
                h.exploreY!=h.explorePreviousY)->
                Direction.fromVector((h.exploreX-h.explorePreviousX).toFloat(),
                    (h.exploreY-h.explorePreviousY).toFloat())
            else->Direction.fromExploration(h.exploreFacing)
        }
        val base=cache.sheetForClip(
            path("hero",action,direction,"base"),clip)?:return false
        val itemParts=HeroVisualParts.visible(h)
        // Do not draw the base unless every equipped visible layer is ready.
        // This avoids appearing to lose gear whenever an asset is missing.
        val overlays=ArrayList<Pair<Int,Bitmap>>(itemParts.size)
        for(part in itemParts){
            val filename=path("hero",action,direction,part.id)
            val sheet=cache.sheetForClip(filename,clip)?:return false
            overlays.add(HeroVisualParts.drawOrder(part.slot) to sheet)
        }
        val age=if(action=="attack")hitAge.toLong()
            else if(action=="walk")now
            else if(action=="interact")now
            else now
        val index=clip.frame(age)
        // Behind-the-body layers are rendered before the naked character;
        // the equipment itself is independent and can be hot-swapped.
        overlays.sortedBy{it.first}.filter{it.first<0}.forEach{
            drawSheetFrame(canvas,it.second,clip,index,x,y+13f)
        }
        drawSheetFrame(canvas,base,clip,index,x,y+13f)
        overlays.sortedBy{it.first}.filter{it.first>=0}.forEach{
            drawSheetFrame(canvas,it.second,clip,index,x,y+13f)
        }
        return true
    }

    /** Existing game props and future enemies can share this API. */
    fun drawActor(context:Context?,canvas:Canvas,
        actor:String,action:String,direction:Direction,layer:String,
        clip:Clip,frame:Int,x:Float,y:Float):Boolean{
        if(context==null)return false
        val atlas=runCatching{cache(context)}.getOrNull()?:return false
        val sheet=atlas.sheetForClip(path(actor,action,direction,layer),clip)
            ?:return false
        drawSheetFrame(canvas,sheet,clip,frame,x,y)
        return true
    }
}

/**
 * Stable visual families independent of random loot UUIDs.
 * A new item name requires at most one family mapping, never a renderer edit.
 */
internal object HeroVisualParts {
    private fun category(name:String):String{
        val n=name.lowercase()
        return when{
            "лук" in n || "арбалет" in n->"bow"
            "посох" in n || "жезл" in n->"staff"
            "топор" in n->"axe"
            "молот" in n || "булава" in n->"hammer"
            "кинжал" in n->"dagger"
            else->"sword"
        }
    }
    private fun armor(name:String):String{
        val n=name.lowercase()
        return when{
            "кольчуг" in n->"chainmail"
            "мант" in n || "роб" in n->"robe"
            "кожан" in n || "кожа" in n->"leather"
            "панцир" in n || "лат" in n || "доспех" in n->"plate"
            else->"leather"
        }
    }
    fun drawOrder(slot:String):Int=when(slot){
        "cape_back","back"->-10
        "boots"->5
        "armor"->10
        "gloves"->20
        "helmet"->30
        "offhand"->40
        "weapon"->50
        "scarf"->55
        else->60
    }
    fun visible(h:HeroState):List<GameArtLibrary.ItemPart>{
        val items=ArrayList<GameArtLibrary.ItemPart>(7)
        fun add(slot:String,family:String){
            items.add(GameArtLibrary.ItemPart(slot,family))
        }
        val weapon=h.weaponItem?.name?:h.weaponName
        if(weapon.isNotBlank())add("weapon",category(weapon))
        val chest=h.armorItem?.name?:h.armorName
        if(chest.isNotBlank())add("armor",armor(chest))
        val head=h.gear.firstOrNull{it.id==h.equipment["helmet"]}
        if(head!=null)add("helmet",if("корон" in head.name.lowercase())
            "crown" else "steel")
        val gloves=h.gear.firstOrNull{it.id==h.equipment["gloves"]}
        if(gloves!=null)add("gloves","standard")
        val boots=h.gear.firstOrNull{it.id==h.equipment["boots"]}
        if(boots!=null)add("boots","standard")
        // Future slots already have stable render layers.
        h.equipment["offhand"]?.let{add("offhand","shield")}
        h.equipment["cape"]?.let{add("cape_back","cloth")}
        return items
    }
}
