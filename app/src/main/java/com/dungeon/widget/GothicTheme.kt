package com.dungeon.widget

import android.content.Context
import android.graphics.*
import android.graphics.drawable.Drawable
import android.widget.TextView
import kotlin.math.min

/** One scalable dark-fantasy skin for all game controls; no rasterized text. */
internal object GothicTheme {
    val ink=0xFF0B0E16.toInt()
    val panel=0xFF191721.toInt()
    val button=0xFF201B22.toInt()
    val selected=0xFF651E34.toInt()
    val gold=0xFFE0B784.toInt()
    val bronze=0xFF94704F.toInt()
    val ivory=0xFFF2E5D3.toInt()
    val muted=0xFFC9BAAD.toInt()
    private val regular=Typeface.create("serif",Typeface.NORMAL)
    private val bold=Typeface.create("serif",Typeface.BOLD)

    fun font(strong:Boolean)=if(strong)bold else regular

    // Each asset is its own transparent PNG, prepared from the ten
    // approved standalone illustrations rather than cropped from a mockup.
    private val cache=HashMap<String,Bitmap>()
    @Synchronized private fun image(ctx:Context,name:String):Bitmap{
        cache[name]?.let{return it}
        return ctx.applicationContext.assets.open("ui/gothic/"+name+".png").use{
            BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply{
                inScaled=false;inPreferredConfig=Bitmap.Config.ARGB_8888
            })?:throw IllegalStateException("Missing UI image: "+name)
        }.also{cache[name]=it}
    }
    fun logo(ctx:Context)=image(ctx,"logo")
    fun icon(ctx:Context,index:Int):Bitmap{
        val names=listOf("expedition","loot","camp","hero","settings")
        return image(ctx,names[index.coerceIn(0,4)])
    }
    fun frame(ctx:Context,fill:Int=panel,edge:Int=bronze,
        radius:Int=12):Drawable{
        val isPanel=fill==panel||fill==ink||
            fill==0xFF15151F.toInt()||fill==0xFF1B211D.toInt()||
            fill==0xFF111913.toInt()||fill==0xFF090B13.toInt()||radius>=15
        val kind=if(fill==selected)2 else if(isPanel)0 else 1
        val asset=when(kind){0->"panel";2->"selected";else->"button"}
        return TexturedFrame(image(ctx,asset),ctx.resources.displayMetrics.density,
            kind,if(edge!=bronze&&edge!=gold&&edge!=0xFF655741.toInt())edge else null)
    }
    fun backdrop(ctx:Context,color:Int=ink):Drawable=
        TexturedFrame(image(ctx,"panel"),ctx.resources.displayMetrics.density,0,null,
            outer=true)
    fun sceneBorder(ctx:Context):Drawable=
        TexturedFrame(image(ctx,"panel"),ctx.resources.displayMetrics.density,0,null,
            borderOnly=true)
    private fun ornament(ctx:Context):Drawable{
        val b=image(ctx,"divider")
        val d=android.graphics.drawable.BitmapDrawable(ctx.resources,b)
        val density=ctx.resources.displayMetrics.density
        val width=(112*density).toInt()
        d.setBounds(0,0,width,(width.toFloat()*b.height/b.width).toInt().coerceAtLeast(1))
        d.isFilterBitmap=true
        return d
    }
    fun heading(view:TextView){
        view.typeface=bold
        view.setTextColor(gold)
        view.letterSpacing=0.018f
        view.setCompoundDrawables(null,null,null,ornament(view.context))
        view.compoundDrawablePadding=(3*view.resources.displayMetrics.density).toInt()
    }
    private var hudSkin:TexturedFrame?=null
    // HUD coordinates are logical pixels, not Android dp. Reuse one
    // drawable rather than allocating bitmaps on each animation frame.
    fun drawHudFrame(ctx:Context?,c:Canvas,x:Float,y:Float,w:Float,h:Float):Boolean{
        if(ctx==null)return false
        val skin=hudSkin?:TexturedFrame(image(ctx,"panel"),0.48f,0,null)
            .also{hudSkin=it}
        skin.setBounds(x.toInt(),y.toInt(),(x+w).toInt(),(y+h).toInt())
        skin.draw(c)
        return true
    }

    private class TexturedFrame(
        private val bitmap:Bitmap,private val dp:Float,
        private val kind:Int,private val tint:Int?,private val outer:Boolean=false,
        private val borderOnly:Boolean=false
    ):Drawable(){
        private val p=Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
        private val capX=if(kind==0)18 else 24
        private val capY=if(kind==0)15 else 24
        private val xs=intArrayOf(0,capX,bitmap.width-capX,bitmap.width)
        private val ys=intArrayOf(0,capY,bitmap.height-capY,bitmap.height)
        private val src=Rect();private val dst=RectF()
        private val dx=FloatArray(4);private val dy=FloatArray(4)
        private fun part(c:Canvas,x1:Int,y1:Int,x2:Int,y2:Int,
            l:Float,t:Float,r:Float,b:Float){
            if(x2<=x1||y2<=y1||r<=l||b<=t)return
            src.set(x1,y1,x2,y2);dst.set(l,t,r,b)
            c.drawBitmap(bitmap,src,dst,p)
        }
        override fun draw(c:Canvas){
            val b=bounds
            if(b.width()<2||b.height()<2)return
            val nominal=when{
                borderOnly->8f
                outer->10f
                kind==0->9f
                else->11f
            }*dp
            val cap=min(nominal,min(b.width(),b.height())*0.43f)
            val vertical=if(kind==0)cap*capY/capX else cap
            dx[0]=b.left.toFloat();dx[1]=b.left+cap
            dx[2]=b.right-cap;dx[3]=b.right.toFloat()
            dy[0]=b.top.toFloat();dy[1]=b.top+vertical
            dy[2]=b.bottom-vertical;dy[3]=b.bottom.toFloat()
            // Scale only the rails and center. A five-part horizontal
            // split preserves the small center ruby on the large panel.
            for(y in 0..2)for(x in 0..2){
                if(borderOnly&&x==1&&y==1)continue
                if(kind==0&&x==1&&y!=1){
                    val mid=bitmap.width/2
                    val half=if(outer||borderOnly)32 else 23
                    val destMid=(dx[1]+dx[2])*0.5f
                    val destHalf=min(half*cap/capX,(dx[2]-dx[1])*0.43f)
                    part(c,xs[1],ys[y],mid-half,ys[y+1],
                        dx[1],dy[y],destMid-destHalf,dy[y+1])
                    part(c,mid-half,ys[y],mid+half,ys[y+1],
                        destMid-destHalf,dy[y],destMid+destHalf,dy[y+1])
                    part(c,mid+half,ys[y],xs[2],ys[y+1],
                        destMid+destHalf,dy[y],dx[2],dy[y+1])
                }else part(c,xs[x],ys[y],xs[x+1],ys[y+1],
                    dx[x],dy[y],dx[x+1],dy[y+1])
            }
            if(tint!=null&&kind!=0&&b.width()>20&&b.height()>20){
                val old=p.color
                p.style=Paint.Style.STROKE;p.strokeWidth=dp*0.7f
                p.color=tint
                c.drawRect(b.left+cap,b.top+vertical,b.right-cap,b.bottom-vertical,p)
                p.color=old;p.style=Paint.Style.FILL
            }
        }
        override fun setAlpha(alpha:Int){p.alpha=alpha;invalidateSelf()}
        override fun setColorFilter(filter:ColorFilter?){p.colorFilter=filter;invalidateSelf()}
        @Deprecated("Drawable opacity") override fun getOpacity()=PixelFormat.TRANSLUCENT
    }

    /** Existing actor atlas and equipment overlay; presentation-only portrait. */
    fun portrait(ctx:Context,h:HeroState):Bitmap{
        val b=Bitmap.createBitmap(192,256,Bitmap.Config.ARGB_8888)
        val c=Canvas(b)
        val p=Paint(Paint.ANTI_ALIAS_FLAG)
        p.shader=RadialGradient(96f,135f,115f,
            intArrayOf(0xFF383039.toInt(),0xFF15131D.toInt(),0xFF0D0E15.toInt()),
            null,Shader.TileMode.CLAMP)
        c.drawRect(0f,0f,192f,256f,p);p.shader=null
        p.color=0xFF27212B.toInt();c.drawOval(24f,204f,168f,239f,p)
        p.style=Paint.Style.STROKE;p.color=bronze;p.strokeWidth=1.5f
        c.drawOval(24f,204f,168f,239f,p);p.style=Paint.Style.FILL
        val drawn=GameArtLibrary.drawHero(ctx,c,96f,205f,h,false,10000,
            0f,0f,0L,GameArtLibrary.Direction.S,2.6f,true)
        if(!drawn){
            val weapon=h.weaponItem
            if(weapon!=null){
                val icon=PixelGearIcon.create(weapon,112)
                c.drawBitmap(icon,null,RectF(40f,65f,152f,177f),p)
            }else{
                p.color=gold;p.typeface=bold;p.textSize=74f;p.textAlign=Paint.Align.CENTER
                c.drawText("♜",96f,155f,p)
            }
        }
        return b
    }
}
