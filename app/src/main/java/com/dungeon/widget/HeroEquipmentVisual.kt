package com.dungeon.widget

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import kotlin.math.sin
import kotlin.math.abs

/**
 * Lightweight, independent equipment overlay for the game's GLB-derived hero.
 *
 * Coordinates are registered in 96x96 frame space, matching the imported
 * GLB atlas. Each layer is selected from the actual equipped Gear slot;
 * walk/run offsets follow the same frame clock as the body. The geometry is
 * deliberately separate from stats and saves so future authored RGBA layers
 * can replace each slot without changing combat or inventory code.
 * This is a first visual pass, not an animation exported from the GLB rig.
 */
internal object HeroEquipmentVisual {
    private data class Rig(
        val headX: Float, val headY: Float,
        val chestX: Float, val chestY: Float,
        val mainX: Float, val mainY: Float,
        val offX: Float, val offY: Float,
        val footLX: Float, val footLY: Float,
        val footRX: Float, val footRY: Float
    )

    // Fixed per-direction anchors measured from the real 8-way GLB frames.
    // Values are virtual 96x96 pixels, independent of screen zoom/density.
    private val rigs = arrayOf(
        Rig(46f,37f,46f,49f,58f,53f,36f,53f,37f,80f,55f,80f), // N
        Rig(45f,37f,46f,49f,55f,54f,35f,53f,43f,81f,54f,80f), // NE
        Rig(51f,37f,49f,50f,57f,53f,39f,52f,45f,82f,56f,82f), // E
        Rig(52f,37f,52f,50f,61f,54f,39f,54f,43f,84f,59f,82f), // SE
        Rig(48f,37f,49f,51f,59f,56f,36f,54f,41f,86f,57f,88f), // S
        Rig(45f,37f,48f,50f,40f,56f,59f,54f,42f,84f,57f,87f), // SW
        Rig(43f,38f,46f,50f,39f,53f,56f,53f,42f,85f,53f,86f), // W
        Rig(43f,37f,44f,49f,40f,54f,58f,52f,41f,81f,55f,82f)  // NW
    )


    /**
     * The imported GLB contains no attack clip. These reproducible, time-based
     * equipment poses are the first non-destructive combat animation layer.
     * Full authored rig animations can be substituted later.
     */
    data class AttackPose(
        val active:Boolean=false,
        val rotation:Float=0f,
        val bodyTilt:Float=0f,
        val reachX:Float=0f,
        val reachY:Float=0f,
        val guard:Float=0f,
        val trailAlpha:Int=0
    )
    private fun ease(t:Float):Float {
        val x=t.coerceIn(0f,1f)
        return x*x*(3f-2f*x)
    }
    fun attackPose(age:Int,style:String):AttackPose {
        if(age !in 0..580)return AttackPose()
        val t=age.toFloat()
        if(style=="arrow"||style=="magic"){
            val draw=ease(t/185f)
            val release=ease((t-185f)/130f)
            val settle=ease((t-315f)/235f)
            val effort=if(t<315f)draw*(1f-release)
                else (1f-settle)*0.12f
            return AttackPose(true,
                rotation=-13f*effort,
                bodyTilt=-1.1f*effort,
                reachX=3.0f*effort,
                reachY=-1.8f*effort,
                guard=0.4f*effort)
        }
        val smash=style=="smash"
        val prepare=if(smash)180f else 130f
        val strike=if(smash)155f else 135f
        val swingStart=if(smash)-43f else -37f
        val swingEnd=if(smash)78f else 70f
        val a=ease(t/prepare)
        val b=ease((t-prepare)/strike)
        val c=ease((t-prepare-strike)/(580f-prepare-strike))
        val rotation=when{
            t<prepare->swingStart*a
            t<prepare+strike->swingStart+(swingEnd-swingStart)*b
            else->swingEnd*(1f-c)
        }
        val strikeEffort=if(t<prepare)0f
            else if(t<prepare+strike)b
            else 1f-c
        val trail=if(t in prepare..(prepare+strike+50f))
            ((1f-abs(t-(prepare+strike*0.67f))/(strike*0.75f))
                .coerceIn(0f,1f)*135f).toInt() else 0
        return AttackPose(true,rotation,
            bodyTilt=(if(smash)2.6f else 1.8f)*strikeEffort
                -(if(smash)2.0f else 1.2f)*a*(1f-b),
            reachX=2.8f*strikeEffort,
            reachY=-2.2f*a*(1f-b)+2.5f*strikeEffort,
            guard=(0.45f*a+0.55f*strikeEffort)*(1f-c*0.65f),
            trailAlpha=trail)
    }

    private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { isFilterBitmap = true }
    private val steel = Color.rgb(117, 129, 143)
    private val steelLight = Color.rgb(178, 186, 189)
    private val steelDark = Color.rgb(49, 59, 73)
    private val leather = Color.rgb(102, 70, 53)
    private val leatherLight = Color.rgb(149, 104, 68)
    private val leatherDark = Color.rgb(47, 37, 39)
    private val oldGold = Color.rgb(171, 130, 76)
    private val cloth = Color.rgb(75, 58, 84)

    private fun fill(c:Canvas,x:Float,y:Float,w:Float,h:Float,color:Int){
        p.style=Paint.Style.FILL;p.color=color;p.alpha=Color.alpha(color)
        c.drawRect(x,y,x+w,y+h,p)
    }
    private fun round(c:Canvas,x:Float,y:Float,w:Float,h:Float,r:Float,color:Int){
        p.style=Paint.Style.FILL;p.color=color;p.alpha=Color.alpha(color)
        c.drawRoundRect(RectF(x,y,x+w,y+h),r,r,p)
    }
    private fun stroke(c:Canvas,x:Float,y:Float,x2:Float,y2:Float,col:Int,width:Float=1f){
        p.color=col;p.alpha=Color.alpha(col);p.style=Paint.Style.STROKE
        p.strokeCap=Paint.Cap.ROUND;p.strokeWidth=width
        c.drawLine(x,y,x2,y2,p);p.style=Paint.Style.FILL
    }
    private fun poly(c:Canvas,col:Int,vararg a:Float){
        if(a.size<6)return
        val path=Path().apply{
            moveTo(a[0],a[1]);var i=2
            while(i<a.size){lineTo(a[i],a[i+1]);i+=2}
            close()
        }
        p.color=col;p.alpha=Color.alpha(col);p.style=Paint.Style.FILL
        c.drawPath(path,p)
    }
    private fun gem(rarity:Int)=when(rarity){
        1->Color.rgb(114,157,137)
        2->Color.rgb(96,148,192)
        3->Color.rgb(145,102,171)
        4->Color.rgb(208,162,94)
        else->oldGold
    }
    private fun equipped(h:HeroState,slot:String):Gear? =
        h.gear.firstOrNull{it.id==h.equipment[slot]}

    /** Draw the body-aligned equipment in a stable back-to-front order. */
    fun draw(c:Canvas,h:HeroState,direction:GameArtLibrary.Direction,
        action:String,frame:Int,left:Float,top:Float,scale:Float,
        pose:AttackPose=AttackPose()){
        val r=rigs[direction.ordinal]
        val phase=if(action=="idle")0f else
            sin(frame*2.0*Math.PI/8.0).toFloat()
        val bob=if(action=="idle")0f else abs(phase)*0.45f
        val handSide=if(r.mainX>=r.chestX)1f else -1f
        val gripX=r.mainX+phase*0.65f+pose.reachX*handSide
        val gripY=r.mainY-(if(action=="run")phase*1.6f else phase*0.7f)+
            pose.reachY
        val rear=direction==GameArtLibrary.Direction.N ||
            direction==GameArtLibrary.Direction.NE ||
            direction==GameArtLibrary.Direction.NW
        val shield=equipped(h,"offhand")
        val item=equipped(h,"weapon")
        val name=(item?.name?:h.weaponName).lowercase()
        c.save()
        c.translate(left,top)
        c.scale(scale,scale)

        // Behind-the-body equipment stays behind the tunic for rear views.
        if(rear){
            shield?.let{shield(c,r,it.name,it.rarity,phase,pose.guard)}
            if(name.isNotBlank())weapon(c,r,name,item?.rarity?:0,
                direction,pose,gripX,gripY)
        }
        val body=equipped(h,"armor")
        val armorName=(body?.name?:h.armorName).lowercase()
        if(armorName.isNotBlank())chest(c,r,armorName,body?.rarity?:0,bob)
        equipped(h,"boots")?.let{boots(c,r,it.rarity,phase)}
        equipped(h,"helmet")?.let{helmet(c,r,it.name,it.rarity,direction,bob)}
        equipped(h,"amulet")?.let{amulet(c,r,it.rarity,bob)}
        if(name.isNotBlank()){
            // A short visible forearm joins the real moving hand socket
            // to the weapon grip. No free-floating weapon or detached glove.
            val startX=r.chestX+handSide*8f
            val startY=r.chestY-0.8f+bob
            stroke(c,startX,startY,gripX,gripY,leatherDark,4f)
            stroke(c,startX,startY,gripX,gripY,leatherLight,2f)
        }
        equipped(h,"gloves")?.let{
            gloves(c,r,it.rarity,phase,gripX,gripY,pose.guard)
        }
        if(!rear){
            shield?.let{shield(c,r,it.name,it.rarity,phase,pose.guard)}
            if(name.isNotBlank())weapon(c,r,name,item?.rarity?:0,
                direction,pose,gripX,gripY)
        }
        c.restore()
    }

    private fun chest(c:Canvas,r:Rig,name:String,rarity:Int,bob:Float){
        val x=r.chestX;val y=r.chestY+bob
        val robe=name.contains("мант")||name.contains("роб")
        val chain=name.contains("кольчуг")
        val plate=name.contains("панцир")||name.contains("лат")||name.contains("доспех") &&
            !name.contains("кож") && rarity>=2
        val material=when{
            robe->cloth
            chain->Color.rgb(96,104,116)
            plate->steel
            else->leather
        }
        // Preserve the silhouette: underlay covers the front of the tunic
        // without replacing its shoulders, arms, beard or head.
        poly(c,leatherDark,x-8f,y-9f,x+7f,y-9f,x+9f,y-1f,
            x+7f,y+11f,x-8f,y+11f,x-10f,y-1f)
        poly(c,material,x-7f,y-8f,x+6f,y-8f,x+8f,y-1f,
            x+6f,y+10f,x-7f,y+10f,x-9f,y-1f)
        if(robe){
            poly(c,Color.rgb(59,47,75),x-7f,y+4f,x+7f,y+4f,
                x+10f,y+17f,x-10f,y+17f)
            stroke(c,x,y-7f,x,y+14f,oldGold,0.8f)
        }else if(chain){
            for(j in 0..4)for(i in 0..3){
                val xx=x-6f+i*3.5f+(j%2)*1.5f
                val yy=y-6f+j*3f
                stroke(c,xx,yy,xx+1.5f,yy+1.7f,steelLight,0.8f)
            }
        }else if(plate){
            poly(c,steelLight,x-5f,y-7f,x+4f,y-7f,
                x+6f,y-3f,x,y+2f,x-6f,y-3f)
            stroke(c,x,y+2f,x,y+9f,steelDark,1.3f)
            stroke(c,x-7f,y+8f,x+6f,y+8f,steelLight,1.2f)
            round(c,x-12f,y-9f,5f,7f,1.5f,steel)
            round(c,x+7f,y-9f,5f,7f,1.5f,steel)
        }else{
            stroke(c,x-5f,y-8f,x+5f,y+8f,leatherLight,1.7f)
            stroke(c,x+5f,y-8f,x-5f,y+8f,leatherDark,1.2f)
        }
        // Belt & material trim communicate changes at small game zoom.
        fill(c,x-7f,y+8f,13f,2f,leatherDark)
        fill(c,x-1.6f,y+7.5f,3.2f,3f,gem(rarity))
        if(rarity>=2){
            round(c,x-1f,y-3f,2f,2.4f,1f,gem(rarity))
        }
    }

    private fun helmet(c:Canvas,r:Rig,name:String,rarity:Int,
        direction:GameArtLibrary.Direction,bob:Float){
        val x=r.headX;val y=r.headY+bob
        val n=name.lowercase()
        val hood=n.contains("капюш")
        val crown=n.contains("корон")
        val metal=if(hood)cloth else steel
        val shine=if(hood)Color.rgb(113,81,120) else steelLight
        // Helmet fits over hair but keeps the chin visible in front views.
        poly(c,steelDark,x-7f,y-5f,x-5f,y-9f,x+4f,y-9f,
            x+7f,y-5f,x+8f,y+1f,x-8f,y+1f)
        poly(c,metal,x-6f,y-5f,x-4f,y-8f,x+3f,y-8f,
            x+6f,y-4f,x+6f,y,x-6f,y)
        stroke(c,x-6f,y,x+6f,y,shine,1.3f)
        if(crown){
            for(i in -1..1)poly(c,oldGold,x+i*4f-1f,y-7f,
                x+i*4f,y-12f,x+i*4f+1f,y-7f)
        }else if(!hood){
            stroke(c,x,y-8f,x,y-1f,gem(rarity),1f)
            // Short side cheekplates, not a fully obscuring dark face mask.
            if(direction in listOf(GameArtLibrary.Direction.S,
                    GameArtLibrary.Direction.SE,GameArtLibrary.Direction.SW)){
                fill(c,x-6f,y+1f,2f,4f,steelDark)
                fill(c,x+4f,y+1f,2f,4f,steelDark)
            }
        }
    }

    private fun boots(c:Canvas,r:Rig,rarity:Int,phase:Float){
        val mat=if(rarity>=2)steel else leather
        val trim=if(rarity>=2)steelLight else leatherLight
        val yShift=phase*1.1f
        for(i in 0..1){
            val x=if(i==0)r.footLX else r.footRX
            val y=if(i==0)r.footLY+yShift else r.footRY-yShift
            round(c,x-3f,y-6f,6f,8f,1.4f,mat)
            stroke(c,x-2.7f,y-3f,x+2.7f,y-3f,trim,1f)
        }
    }
    private fun gloves(c:Canvas,r:Rig,rarity:Int,phase:Float,
        gripX:Float,gripY:Float,guard:Float){
        val mat=if(rarity>=2)steel else leather
        val trim=if(rarity>=2)steelLight else leatherLight
        round(c,gripX-3f,gripY-2f,6f,6f,1.5f,mat)
        stroke(c,gripX-2f,gripY-1f,gripX+2f,gripY-1f,trim,0.7f)
        val y=r.offY-phase*1.5f-guard*2f
        round(c,r.offX-3f,y-2f,6f,6f,1.5f,mat)
        stroke(c,r.offX-2f,y-1f,r.offX+2f,y-1f,trim,0.7f)
    }
    private fun amulet(c:Canvas,r:Rig,rarity:Int,bob:Float){
        fill(c,r.chestX-1.2f,r.chestY-2f+bob,2.4f,3f,gem(rarity))
    }

    private fun weapon(c:Canvas,r:Rig,name:String,rarity:Int,
        d:GameArtLibrary.Direction,pose:AttackPose,x:Float,y:Float){
        val n=name.lowercase()
        val isBow="лук" in n || "арбалет" in n
        val isStaff="посох" in n || "жезл" in n
        val isAxe="топор" in n
        val isHammer="молот" in n || "булав" in n
        val isDagger="кинжал" in n
        // Angles follow the model's eight facing directions, not screen
        // coordinates of the previous fixed diagonal sword.
        val resting=when(d){
            GameArtLibrary.Direction.N->175f
            GameArtLibrary.Direction.NE->140f
            GameArtLibrary.Direction.E->105f
            GameArtLibrary.Direction.SE->70f
            GameArtLibrary.Direction.S->35f
            GameArtLibrary.Direction.SW->-70f
            GameArtLibrary.Direction.W->-105f
            GameArtLibrary.Direction.NW->-140f
        }
        val mirrored=if(d==GameArtLibrary.Direction.W ||
            d==GameArtLibrary.Direction.SW ||
            d==GameArtLibrary.Direction.NW) -1f else 1f
        val rotate=resting+pose.rotation*mirrored*
            (if(isBow||isStaff)0.52f else 1f)
        c.save()
        c.translate(x,y)
        c.rotate(rotate)
        // The entire weapon transforms about the hand: fingers remain
        // at (0,0) while the head sweeps through wind-up / strike / recoil.
        val bladeColor=gem(rarity)
        if(isBow){
            stroke(c,-4f,-17f,5f,0f,leatherDark,3f)
            stroke(c,5f,0f,-4f,17f,leatherLight,3f)
            stroke(c,-4f,-17f,-4f,17f,steelLight,0.85f)
            val pulled=(pose.reachX/3f).coerceIn(0f,1f)
            if(pulled>0.01f){
                stroke(c,-4f,0f,1f+pulled*5f,0f,steelLight,1f)
                stroke(c,2f,0f,2f,-20f,oldGold,1.3f)
            }
        }else if(isStaff){
            stroke(c,0f,7f,0f,-29f,leatherDark,4f)
            stroke(c,-0.5f,7f,-0.5f,-28f,leatherLight,2f)
            round(c,-4f,-34f,8f,8f,2f,bladeColor)
            round(c,-1.7f,-31.7f,3.4f,3.4f,1f,steelLight)
        }else if(isAxe || isHammer){
            stroke(c,0f,7f,0f,-26f,leatherDark,4f)
            stroke(c,-0.7f,6f,-0.7f,-25f,leatherLight,2.4f)
            if(isAxe){
                poly(c,steelDark,-3f,-28f,9f,-30f,11f,-21f,
                    -3f,-19f)
                poly(c,steelLight,-2f,-27f,8f,-28f,9f,-25f,
                    -2f,-23f)
            }else{
                round(c,-9f,-29f,18f,9f,1.4f,steelDark)
                round(c,-7f,-28f,14f,6f,1f,steelLight)
            }
            stroke(c,0f,-25f,0f,-21f,bladeColor,1.2f)
        }else{
            val len=if(isDagger)13f else 26f
            // Grip and cross-guard are in the hand, blade extends away
            // from it. Reduced decorative detail at the actual game scale.
            stroke(c,0f,7f,0f,-8f,leatherDark,4f)
            stroke(c,0f,6f,0f,-8f,leatherLight,2f)
            stroke(c,-5f,-8f,5f,-8f,oldGold,2.4f)
            poly(c,steelDark,-3.1f,-9f,-2.5f,-len-9f,
                0f,-len-13f,2.5f,-len-9f,3.1f,-9f)
            poly(c,steelLight,-1.7f,-10f,-1.6f,-len-8f,
                0f,-len-11f,0f,-10f)
            if(rarity>=2)round(c,-1.5f,-6f,3f,3f,1f,bladeColor)
        }
        if(pose.trailAlpha>0 && !isBow && !isStaff){
            val ghost=Color.argb(pose.trailAlpha,203,213,218)
            p.color=ghost;p.alpha=pose.trailAlpha
            p.style=Paint.Style.STROKE
            p.strokeWidth=1.6f
            p.strokeCap=Paint.Cap.ROUND
            c.drawArc(RectF(-23f,-38f,23f,8f),
                205f,70f,false,p)
            p.style=Paint.Style.FILL
        }
        c.restore()
    }

    private fun shield(c:Canvas,r:Rig,name:String,rarity:Int,
        phase:Float,guard:Float){
        val x=r.offX-phase*0.8f
        val y=r.offY-phase*1.2f-5f-guard*3f
        val trim=gem(rarity)
        c.save()
        c.rotate(-guard*10f,x,y)
        poly(c,steelDark,x-7f,y-8f,x+7f,y-8f,x+8f,y+2f,
            x,y+11f,x-8f,y+2f)
        poly(c,Color.rgb(63,73,93),x-5f,y-6f,x+5f,y-6f,x+6f,y+1f,
            x,y+8f,x-6f,y+1f)
        stroke(c,x-5f,y-5f,x+5f,y-5f,trim,1.1f)
        stroke(c,x,y-5f,x,y+6f,trim,1.1f)
        stroke(c,x-3.6f,y,x+3.6f,y,trim,1.1f)
        round(c,x-1.5f,y-1.5f,3f,3f,1f,steelLight)
        c.restore()
    }

}