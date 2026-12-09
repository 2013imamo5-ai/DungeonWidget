package com.dungeon.widget

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import kotlin.math.sin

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

    /** Drawn on top of the exact corresponding GLB body frame. */
    fun draw(c:Canvas,h:HeroState,direction:GameArtLibrary.Direction,
        action:String,frame:Int,left:Float,top:Float,scale:Float){
        val r=rigs[direction.ordinal]
        val phase=if(action=="idle")0f else
            sin(frame*2.0*Math.PI/(if(action=="run")8 else 8)).toFloat()
        val bob=if(action=="idle")0f else kotlin.math.abs(phase)*0.45f
        c.save();c.translate(left,top);c.scale(scale,scale)

        // The GLB base retains its original face/clothes. A basic leather vest
        // represents the legacy starting armor until a real item is equipped.
        val body=equipped(h,"armor")
        val armorName=(body?.name?:h.armorName).lowercase()
        if(armorName.isNotBlank())chest(c,r,armorName,body?.rarity?:0,bob)
        equipped(h,"boots")?.let{boots(c,r,it.rarity,phase)}
        equipped(h,"gloves")?.let{gloves(c,r,it.rarity,phase)}
        equipped(h,"helmet")?.let{helmet(c,r,it.name,it.rarity,direction,bob)}
        equipped(h,"amulet")?.let{amulet(c,r,it.rarity,bob)}

        // Weapon and shield are separate visual layers tied to their own slots.
        // Their anchors move slightly with the body frame's stride phase.
        val weapon=equipped(h,"weapon")
        val name=(weapon?.name?:h.weaponName).lowercase()
        if(name.isNotBlank())weapon(c,r,name,weapon?.rarity?:0,
            direction,phase,action)
        equipped(h,"offhand")?.let{shield(c,r,it.name,it.rarity,phase)}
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
    private fun gloves(c:Canvas,r:Rig,rarity:Int,phase:Float){
        val mat=if(rarity>=2)steel else leather
        val trim=if(rarity>=2)steelLight else leatherLight
        for(i in 0..1){
            val x=if(i==0)r.mainX else r.offX
            val y=if(i==0)r.mainY+phase*1.5f else r.offY-phase*1.5f
            round(c,x-3f,y-2f,6f,6f,1.5f,mat)
            stroke(c,x-2f,y-1f,x+2f,y-1f,trim,0.7f)
        }
    }
    private fun amulet(c:Canvas,r:Rig,rarity:Int,bob:Float){
        fill(c,r.chestX-1.2f,r.chestY-2f+bob,2.4f,3f,gem(rarity))
    }

    private fun weapon(c:Canvas,r:Rig,name:String,rarity:Int,
        d:GameArtLibrary.Direction,phase:Float,action:String){
        val x=r.mainX+phase*0.9f
        val y=r.mainY-(if(action=="run")phase*1.6f else phase*0.7f)
        val side=if(d.ordinal in 5..7)-1f else 1f
        val vertical=if(d==GameArtLibrary.Direction.S||
            d==GameArtLibrary.Direction.SE||d==GameArtLibrary.Direction.SW)1f else -1f
        val n=name.lowercase()
        val isBow=n.contains("лук")||n.contains("арбалет")
        val isStaff=n.contains("посох")||n.contains("жезл")
        val isAxe=n.contains("топор")||n.contains("молот")||n.contains("булав")
        val isDagger=n.contains("кинжал")
        val length=when{isStaff->25f;isDagger->12f;isBow->23f;else->20f}
        val ex=x+side*(if(vertical>0)9f else 11f)
        val ey=y+vertical*length
        if(isBow){
            val dx=side*12f
            poly(c,leatherLight,x+dx-2f,y-10f,x+dx+side*7f,y,
                x+dx-2f,y+10f,x+dx,y+9f,x+dx+side*4f,y)
            stroke(c,x+dx-1f,y-10f,x+dx-1f,y+10f,steelLight,0.7f)
            return
        }
        // Every weapon has a shared grip and an independent type-specific head.
        stroke(c,x,y,ex,ey,leatherDark,3f)
        stroke(c,x,y,ex,ey,if(isStaff)leatherLight else steel,1.6f)
        val gx=x+(ex-x)*0.20f
        val gy=y+(ey-y)*0.20f
        if(!isStaff){
            stroke(c,gx-side*4f,gy-vertical*1.5f,
                gx+side*4f,gy+vertical*1.5f,oldGold,2f)
            stroke(c,ex,ey,x+(ex-x)*0.33f,y+(ey-y)*0.33f,
                steelLight,if(isAxe)1.1f else 2f)
        }
        if(isAxe){
            poly(c,steelDark,ex-side*7f,ey-4f*vertical,ex+side*5f,ey-2f*vertical,
                ex+side*7f,ey+vertical*5f,ex-side*5f,ey+vertical*5f)
            stroke(c,ex-side*6f,ey-2f*vertical,ex+side*5f,ey,steelLight,1f)
        }else if(isStaff){
            round(c,ex-3.5f,ey-4f,7f,8f,2f,gem(rarity))
            round(c,ex-1.5f,ey-1.7f,3f,3f,1.3f,steelLight)
        }else{
            // Slightly tapered blade. Rarity only alters decorative detailing.
            poly(c,steelLight,ex,ey,x+(ex-x)*.47f+side*1f,
                y+(ey-y)*.47f,x+(ex-x)*.47f-side*1f,y+(ey-y)*.47f)
            if(rarity>=2){
                round(c,gx-1.3f,gy-1.3f,2.6f,2.6f,1f,gem(rarity))
            }
        }
    }

    private fun shield(c:Canvas,r:Rig,name:String,rarity:Int,phase:Float){
        val x=r.offX-phase*0.8f;val y=r.offY-phase*1.2f-5f
        val trim=gem(rarity)
        poly(c,steelDark,x-7f,y-8f,x+7f,y-8f,x+8f,y+2f,
            x,y+11f,x-8f,y+2f)
        poly(c,Color.rgb(63,73,93),x-5f,y-6f,x+5f,y-6f,x+6f,y+1f,
            x,y+8f,x-6f,y+1f)
        stroke(c,x-5f,y-5f,x+5f,y-5f,trim,1.1f)
        stroke(c,x,y-5f,x,y+6f,trim,1.1f)
        stroke(c,x-3.6f,y,x+3.6f,y,trim,1.1f)
        round(c,x-1.5f,y-1.5f,3f,3f,1f,steelLight)
    }
}