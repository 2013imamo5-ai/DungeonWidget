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

    // Original artwork sampled from the approved concept board. The
    // corners, metal edging, icons, logotype and ornament are real pixels.
    // Only the center and straight rails are stretched to fit Android views.
    private var atlas:Bitmap?=null
    private val art=HashMap<Int,Bitmap>()
    @Synchronized private fun atlas(ctx:Context):Bitmap {
        atlas?.let{return it}
        return ctx.applicationContext.assets.open("ui/gothic_reference.webp").use{
            BitmapFactory.decodeStream(it)
                ?:throw IllegalStateException("Missing UI texture")
        }.also{atlas=it}
    }
    private fun crop(ctx:Context,x:Int,y:Int,w:Int,h:Int):Bitmap=
        Bitmap.createBitmap(atlas(ctx),x,y,w,h)

    fun frame(ctx:Context,fill:Int=panel,edge:Int=bronze,
        radius:Int=12):Drawable {
        val active=fill==selected
        val isPanel=fill==panel||fill==ink||
            fill==0xFF15151F.toInt()||fill==0xFF1B211D.toInt()||
            fill==0xFF111913.toInt()||fill==0xFF090B13.toInt()||
            radius>=15
        val index=if(active)2 else if(isPanel)0 else 1
        val src=atlas(ctx)
        return TexturedFrame(src,when(index){
            0->Rect(0,0,64,64)
            2->Rect(128,0,192,40)
            else->Rect(64,0,128,40)
        },ctx.resources.displayMetrics.density,index,
            if(edge!=bronze&&edge!=gold&&edge!=0xFF655741.toInt())edge else null)
    }

    fun backdrop(ctx:Context,color:Int=ink):Drawable=
        TexturedFrame(atlas(ctx),Rect(0,0,64,64),
            ctx.resources.displayMetrics.density,0,null,true)

    // Remove the reference-board background, including its bluish texture.
    // Use separate masks for warm lettering and colored illustrated icons.
    // Preserve enclosed dark areas of icons (shield, hood, gear, etc.).
    @Synchronized private fun artwork(ctx:Context,key:Int,source:Rect):Bitmap{
        art[key]?.let{return it}
        val bmp=crop(ctx,source.left,source.top,source.width(),source.height())
            .copy(Bitmap.Config.ARGB_8888,true)
        val w=bmp.width;val h=bmp.height
        val px=IntArray(w*h)
        bmp.getPixels(px,0,w,0,0,w,h)
        fun bright(q:Int)=maxOf(Color.red(q),Color.green(q),Color.blue(q))
        fun background(q:Int):Boolean{
            val r=Color.red(q);val g=Color.green(q);val b=Color.blue(q)
            return maxOf(r,g,b)<70 || (r<g+8 && r<b+8 && maxOf(r,g,b)<102)
        }
        val outside=BooleanArray(px.size)
        val queue=IntArray(px.size)
        var head=0;var tail=0
        fun push(i:Int){
            if(i in px.indices && !outside[i]&&background(px[i])){
                outside[i]=true;queue[tail++]=i
            }
        }
        for(x in 0 until w){push(x);push((h-1)*w+x)}
        for(y in 0 until h){push(y*w);push(y*w+w-1)}
        while(head<tail){
            val i=queue[head++];val x=i%w;val y=i/w
            if(x>0)push(i-1);if(x<w-1)push(i+1)
            if(y>0)push(i-w);if(y<h-1)push(i+w)
        }
        for(i in px.indices){
            val q=px[i]
            val r=Color.red(q);val g=Color.green(q);val b=Color.blue(q)
            val a=when(key){
                // The logotype is gold, not blue-gray or the red guide rules.
                100->if(r<g+5||g<b+4||g*100<r*52)0
                    else ((g-48)*255/42).coerceIn(0,255)
                // Red/gold ornamental divider, with a transparent surround.
                101->if(r<maxOf(g,b)+9)0
                    else ((r-54)*255/60).coerceIn(0,255)
                else->if(outside[i])0
                    else if(background(q)&&bright(q)<90) {
                        val x=i%w;val y=i/w
                        val touches=(x>0&&outside[i-1])||
                            (x<w-1&&outside[i+1])||
                            (y>0&&outside[i-w])||
                            (y<h-1&&outside[i+w])
                        if(touches)((bright(q)-65)*255/30).coerceIn(0,255)
                        else 255
                    }else 255
            }
            px[i]=Color.argb(a,r,g,b)
        }
        bmp.setPixels(px,0,w,0,0,w,h)
        art[key]=bmp
        return bmp
    }
    fun logo(ctx:Context)=artwork(ctx,100,Rect(0,125,256,160))
    fun icon(ctx:Context,index:Int):Bitmap{
        val n=index.coerceIn(0,7)
        val x=(n%6)*32;val y=64+(n/6)*32
        return artwork(ctx,n,Rect(x,y,x+32,y+32))
    }
    private fun ornament(ctx:Context):Drawable{
        val b=artwork(ctx,101,Rect(72,48,184,60))
        val d=android.graphics.drawable.BitmapDrawable(ctx.resources,b)
        val density=ctx.resources.displayMetrics.density
        d.setBounds(0,0,(112*density).toInt(),(9*density).toInt())
        d.isFilterBitmap=true
        return d
    }
    fun heading(view:TextView){
        view.typeface=regular
        view.setTextColor(gold)
        view.letterSpacing=0.045f
        view.setCompoundDrawables(null,null,null,ornament(view.context))
        view.compoundDrawablePadding=(2*view.resources.displayMetrics.density).toInt()
    }
    private class TexturedFrame(
        private val bitmap:Bitmap,private val source:Rect,private val dp:Float,
        private val kind:Int,private val tint:Int?,private val outer:Boolean=false
    ):Drawable(){
        private val p=Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
        private val corner=if(kind==0)15 else 13
        private val centerPaint=Paint(Paint.FILTER_BITMAP_FLAG)
        private val centerTile=Bitmap.createBitmap(bitmap,
            source.left+corner,source.top+corner,
            source.width()-corner*2,source.height()-corner*2)
        private val tileShader=BitmapShader(centerTile,Shader.TileMode.MIRROR,Shader.TileMode.MIRROR).apply{
            setLocalMatrix(Matrix().apply{setScale(dp.coerceAtLeast(1f),dp.coerceAtLeast(1f))})
        }
        private val xs=intArrayOf(source.left,source.left+corner,
            source.right-corner,source.right)
        private val ys=intArrayOf(source.top,source.top+corner,
            source.bottom-corner,source.bottom)
        private val src=Rect();private val dst=RectF()
        private val dx=FloatArray(4);private val dy=FloatArray(4)
        override fun draw(c:Canvas){
            val b=bounds
            if(b.width()<2||b.height()<2)return
            val cap=min(if(outer)10f*dp else if(kind==0)9f*dp else 8f*dp,
                min(b.width(),b.height())*0.43f)
            dx[0]=b.left.toFloat();dx[1]=b.left+cap
            dx[2]=b.right-cap;dx[3]=b.right.toFloat()
            dy[0]=b.top.toFloat();dy[1]=b.top+cap
            dy[2]=b.bottom-cap;dy[3]=b.bottom.toFloat()
            // 9-slice: all corner pixels retain their aspect ratio.
            for(y in 0..2)for(x in 0..2){
                src.set(xs[x],ys[y],xs[x+1],ys[y+1])
                dst.set(dx[x],dy[y],dx[x+1],dy[y+1])
                if(x==1&&y==1){
                    // Tile the original dark material instead of blowing up
                    // one tiny patch into a smeared full-screen rectangle.
                    centerPaint.shader=tileShader
                    centerPaint.alpha=p.alpha
                    c.drawRect(dst,centerPaint)
                }else c.drawBitmap(bitmap,src,dst,p)
            }
            // Rarity remains a narrow colored inner edge, not a substitute
            // for the original painted metal frame.
            if(tint!=null&&kind!=0&&b.width()>20&&b.height()>20){
                val old=p.color
                p.style=Paint.Style.STROKE;p.strokeWidth=dp*0.7f
                p.color=tint
                c.drawRect(b.left+cap,b.top+cap,b.right-cap,b.bottom-cap,p)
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
