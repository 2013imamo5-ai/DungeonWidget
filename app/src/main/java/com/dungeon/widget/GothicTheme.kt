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
    val muted=0xFFB4A7A7.toInt()
    private val regular=Typeface.create("serif",Typeface.NORMAL)
    private val bold=Typeface.create("serif",Typeface.BOLD)

    fun font(strong:Boolean)=if(strong)bold else regular

    fun frame(ctx:Context,fill:Int=panel,edge:Int=bronze,
        radius:Int=12):Drawable=Frame(fill,edge,ctx.resources.displayMetrics.density,radius)

    fun backdrop(ctx:Context,color:Int=ink):Drawable=
        Frame(color,0xFF755039.toInt(),ctx.resources.displayMetrics.density,18,true)

    fun heading(view:TextView){
        view.typeface=bold
        view.setTextColor(gold)
        view.letterSpacing=0.035f
    }

    private fun mix(c:Int,d:Int,t:Float):Int{
        val a=t.coerceIn(0f,1f)
        fun v(x:Int,y:Int)=(x+(y-x)*a).toInt().coerceIn(0,255)
        return Color.rgb(v(Color.red(c),Color.red(d)),
            v(Color.green(c),Color.green(d)),v(Color.blue(c),Color.blue(d)))
    }

    private class Frame(private val fill:Int,private val edge:Int,
        private val dp:Float,private val radius:Int,
        private val outer:Boolean=false):Drawable(){
        private val p=Paint(Paint.ANTI_ALIAS_FLAG)
        private val shape=Path()
        private var shader:LinearGradient?=null
        private var edgeShader:LinearGradient?=null
        private var grain:BitmapShader?=null
        private val grainBitmap=Bitmap.createBitmap(40,40,Bitmap.Config.ARGB_8888).apply{
            val pixels=IntArray(1600){i->
                val n=((i*7919+71) xor (i*11939 ushr 3)) and 31
                if(n<15)Color.argb(n/2,255,220,174)
                else Color.argb((n-15)/2,0,0,0)
            }
            setPixels(pixels,0,40,0,0,40,40)
        }
        override fun onBoundsChange(b:Rect){
            if(b.width()<=0||b.height()<=0)return
            shader=LinearGradient(b.left.toFloat(),b.top.toFloat(),b.right.toFloat(),
                b.bottom.toFloat(),intArrayOf(mix(fill,0xFF594044.toInt(),0.20f),
                fill,mix(fill,Color.BLACK,0.27f)),null,Shader.TileMode.CLAMP)
            edgeShader=LinearGradient(b.left.toFloat(),b.top.toFloat(),
                b.right.toFloat(),b.bottom.toFloat(),
                intArrayOf(mix(edge,0xFFFFD3A0.toInt(),0.48f),edge,
                    mix(edge,0xFF332026.toInt(),0.56f),mix(edge,gold,0.38f)),
                null,Shader.TileMode.CLAMP)
            grain=BitmapShader(grainBitmap,Shader.TileMode.REPEAT,Shader.TileMode.REPEAT)
        }
        private fun outline(l:Float,t:Float,r:Float,b:Float,k:Float){
            shape.reset();shape.moveTo(l+k,t);shape.lineTo(r-k,t)
            shape.lineTo(r,t+k);shape.lineTo(r,b-k);shape.lineTo(r-k,b)
            shape.lineTo(l+k,b);shape.lineTo(l,b-k);shape.lineTo(l,t+k);shape.close()
        }
        override fun draw(c:Canvas){
            val b=bounds
            if(b.width()<4||b.height()<4)return
            val l=b.left+1.4f*dp;val t=b.top+1.4f*dp
            val r=b.right-1.4f*dp;val bot=b.bottom-1.4f*dp
            if(r<=l||bot<=t)return
            val k=min(radius*dp*0.52f,min(r-l,bot-t)*0.20f)
            outline(l,t,r,bot,k)
            p.style=Paint.Style.FILL;p.shader=shader;p.color=Color.WHITE
            c.drawPath(shape,p)
            p.shader=grain;c.drawPath(shape,p)
            p.shader=null;p.style=Paint.Style.STROKE
            p.strokeWidth=1.8f*dp;p.color=0xFF08070D.toInt()
            c.drawPath(shape,p)
            p.strokeWidth=0.95f*dp;p.shader=edgeShader
            c.drawPath(shape,p)
            p.shader=null
            val inset=2.8f*dp
            if(r-l>inset*2+5&&bot-t>inset*2+5){
                outline(l+inset,t+inset,r-inset,bot-inset,(k-inset*0.5f).coerceAtLeast(1f))
                p.strokeWidth=0.6f*dp;p.color=mix(edge,fill,0.46f)
                c.drawPath(shape,p)
            }
            // Engraved stepped ornaments and rivets, reflected in four corners.
            val arm=min(if(outer)17f*dp else 9f*dp,min(r-l,bot-t)*0.22f)
            p.style=Paint.Style.FILL
            for(sx in listOf(1f,-1f))for(sy in listOf(1f,-1f)){
                val x=if(sx>0)l else r
                val y=if(sy>0)t else bot
                c.save();c.translate(x,y);c.scale(sx,sy)
                p.color=mix(edge,gold,0.34f)
                c.drawRect(k*0.55f,1.3f*dp,arm+k*0.30f,2.4f*dp,p)
                c.drawRect(1.3f*dp,k*0.55f,2.4f*dp,arm+k*0.30f,p)
                p.color=edge
                c.drawRect(k*0.50f,k*0.50f,k*0.50f+2.6f*dp,k*0.50f+2.6f*dp,p)
                p.color=0xFFEDC28C.toInt()
                c.drawRect(k*0.50f,k*0.50f,k*0.50f+0.9f*dp,k*0.50f+0.9f*dp,p)
                c.restore()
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
