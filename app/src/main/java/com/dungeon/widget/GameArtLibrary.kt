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
    private const val ATLAS="actors/hero/hero_atlas.webp"
    private const val SHEET_WIDTH=96
    private const val DIRECTIONS=8
    private val atlasActions=listOf("idle","walk","run")
    private const val VISUAL_PREFS="dungeon_visual_preview"

    /** Game-only preview toggle; does not affect hero saves or home widgets. */
    fun enabled(context:Context):Boolean =
        context.getSharedPreferences(VISUAL_PREFS,Context.MODE_PRIVATE)
            .getBoolean("glb_hero_enabled",true)

    fun setEnabled(context:Context,value:Boolean) {
        context.getSharedPreferences(VISUAL_PREFS,Context.MODE_PRIVATE)
            .edit().putBoolean("glb_hero_enabled",value).apply()
    }

    fun runPreview(context:Context):Boolean =
        context.getSharedPreferences(VISUAL_PREFS,Context.MODE_PRIVATE)
            .getBoolean("glb_run_preview",false)

    fun setRunPreview(context:Context,value:Boolean) {
        context.getSharedPreferences(VISUAL_PREFS,Context.MODE_PRIVATE)
            .edit().putBoolean("glb_run_preview",value).apply()
    }

    /** Independent game-only graphics mode; never applied to RemoteViews. */
    fun smoothGraphics(context:Context):Boolean =
        context.getSharedPreferences(VISUAL_PREFS,Context.MODE_PRIVATE)
            .getBoolean("smooth_graphics",true)

    fun setSmoothGraphics(context:Context,value:Boolean) {
        context.getSharedPreferences(VISUAL_PREFS,Context.MODE_PRIVATE)
            .edit().putBoolean("smooth_graphics",value).apply()
    }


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
    private val smooth=Paint().apply{isAntiAlias=true;isFilterBitmap=true}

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
     * Preview renderer for genuine GLB animation frames.
     * One atlas holds idle, walk and run, each for eight directions.
     * Combat stays with the previous equipment-aware procedural renderer.
     */
    fun drawHero(context:Context?,canvas:Canvas,x:Float,y:Float,
        h:HeroState,walk:Boolean,hitAge:Int,dx:Float,dy:Float,
        now:Long,forcedDirection:Direction?=null,
        sceneScale:Float=1f,smoothEdges:Boolean=false):Boolean{
        if(context==null || !enabled(context))return false
        // Do not swap the fully-rendered GLB character for the old
        // procedural hero during combat, chest opening or looting.
        // Such swaps caused giant gold/red figures to replace the hero
        // in mid-encounter. The game keeps existing combat hit effects
        // while dedicated GLB attack/gear layers are prepared.
        val cache=runCatching{cache(context)}.getOrNull()?:return false
        val action=when{
            walk && runPreview(context)->"run"
            walk->"walk"
            else->"idle"
        }
        val clip=cache.clips[action]?:return false
        val atlas=cache.sheet(ATLAS)?:return false
        if(atlas.width!=SHEET_WIDTH*8 ||
            atlas.height!=SHEET_WIDTH*DIRECTIONS*atlasActions.size)return false
        val direction=forcedDirection?:when{
            // Follow the active opponent while attacking; the GLB remains
            // visually consistent between walk/idle and combat.
            dx!=0f || dy!=0f->Direction.fromVector(dx,dy)
            walk && (h.exploreX!=h.explorePreviousX ||
                h.exploreY!=h.explorePreviousY)->
                Direction.fromVector(
                    (h.exploreX-h.explorePreviousX).toFloat(),
                    (h.exploreY-h.explorePreviousY).toFloat())
            else->Direction.fromExploration(h.exploreFacing)
        }
        val frame=clip.frame(now)
        val atlasRow=atlasActions.indexOf(action)*DIRECTIONS+direction.ordinal
        val src=Rect(frame*SHEET_WIDTH,atlasRow*SHEET_WIDTH,
            (frame+1)*SHEET_WIDTH,(atlasRow+1)*SHEET_WIDTH)
        val scale=clip.scale*sceneScale
        val left=x-clip.footX*scale
        val top=y+13f-clip.footY*scale
        // The source GLB has no attack animation. A small full-body weight
        // transfer plus synchronized hand/weapon motion makes the attack
        // readable while keeping the imported base character unchanged.
        val attackAge=if(hitAge in 0..580 && h.lastDamage>0)hitAge else -1
        val pose=HeroEquipmentVisual.attackPose(attackAge,h.attackVisual)
        canvas.save()
        if(pose.active){
            canvas.rotate(pose.bodyTilt,
                left+clip.footX*scale,top+clip.footY*scale)
        }
        canvas.drawBitmap(atlas,src,RectF(left,top,
            left+clip.width*scale,top+clip.height*scale),
            if(smoothEdges)smooth else nearest)
        HeroEquipmentVisual.draw(canvas,h,direction,action,frame,left,top,
            scale,pose)
        canvas.restore()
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
