package com.dungeon.widget

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import kotlin.math.abs
import kotlin.math.sin

/**
 * Frame-clocked enemy animation and silhouette details.
 *
 * The simulation, pathfinding, stats and save data are not changed.
 * Existing per-biome pixel characters provide the body artwork.
 * These layered sprite poses distinguish roles and make five combat
 * states visible at small phone/widget resolutions.
 */
internal object EnemyVisuals {
    enum class Role { STANDARD, FAST, TANK, CASTER, ELITE, BOSS }
    enum class State { IDLE, WALK, ATTACK, HIT, DEATH }

    data class Pose(
        val role:Role,
        val state:State,
        val phase:Float,
        val time:Float,
        val opacity:Int=255
    )

    private val paint=Paint(Paint.ANTI_ALIAS_FLAG).apply{
        isFilterBitmap=false
        style=Paint.Style.FILL
    }

    private fun rect(c:Canvas,x:Float,y:Float,w:Float,h:Float,color:Int){
        paint.style=Paint.Style.FILL
        paint.color=color
        c.drawRect(x,y,x+w,y+h,paint)
    }
    private fun line(c:Canvas,x:Float,y:Float,x2:Float,y2:Float,color:Int,width:Float){
        paint.style=Paint.Style.STROKE
        paint.strokeWidth=width
        paint.strokeCap=Paint.Cap.SQUARE
        paint.color=color
        c.drawLine(x,y,x2,y2,paint)
        paint.style=Paint.Style.FILL
    }
    private fun approach(t:Float):Float {
        val x=t.coerceIn(0f,1f)
        return x*x*(3f-2f*x)
    }

    /** Archetypes are derived from existing enemy names, so old saves work. */
    fun role(name:String,kind:String):Role{
        if(kind=="boss")return Role.BOSS
        if(kind=="elite")return Role.ELITE
        val n=name.lowercase()
        return when{
            listOf("крыса","летуч","мышь","паук","волк","бес","охотник")
                .any{it in n}->Role.FAST
            listOf("страж","рыцарь","голем","титан")
                .any{it in n}->Role.TANK
            listOf("призрак","дух","лич","культист","демон","споровик","слиз")
                .any{it in n}->Role.CASTER
            else->Role.STANDARD
        }
    }

    fun pose(name:String,kind:String,live:Boolean,active:Boolean,
        defeated:Boolean,combatAge:Int,enemyRetaliated:Boolean,
        now:Long,seed:Int):Pose{
        val role=role(name,kind)
        if(defeated){
            val age=combatAge.coerceIn(0,1000)
            val alpha=(255f*(1f-approach((age-450f)/420f)))
                .toInt().coerceIn(0,255)
            return Pose(role,State.DEATH,0f,
                approach(age/680f),alpha)
        }
        val period=when(role){
            Role.FAST->105.0
            Role.TANK,Role.BOSS->245.0
            Role.CASTER->225.0
            else->170.0
        }
        val phase=if(live)sin((now+seed*71L)/period).toFloat() else 0f
        if(live && active && combatAge in 0..245)
            return Pose(role,State.HIT,phase,approach(combatAge/245f))
        if(live && active && enemyRetaliated && combatAge in 300..800){
            val t=(combatAge-300f)/500f
            return Pose(role,State.ATTACK,phase,t.coerceIn(0f,1f))
        }
        val patrolling=live && !active &&
            sin((now+seed*79L)/970.0)>-0.30
        return Pose(role,if(patrolling)State.WALK else State.IDLE,
            phase,0f)
    }

    /**
     * Transform around the character's feet rather than the picture center,
     * so strides, recoils and falling never slide the enemy off its tile.
     */
    fun transform(c:Canvas,x:Float,y:Float,pose:Pose){
        when(pose.state){
            State.IDLE->{
                c.translate(0f,pose.phase*0.55f)
                c.scale(1f+pose.phase*0.012f,
                    1f-pose.phase*0.013f,x,y+13f)
            }
            State.WALK->{
                c.translate(pose.phase*(if(pose.role==Role.FAST)2.2f else 1.15f),
                    -abs(pose.phase)*(if(pose.role==Role.TANK)0.7f else 1.7f))
                c.rotate(pose.phase*2.7f,x,y+14f)
            }
            State.HIT->{
                val recoil=1f-pose.time
                c.translate(-3.8f*recoil,-1.7f*recoil)
                c.rotate(-10f*recoil,x,y+13f)
                c.scale(1f+0.07f*recoil,1f-0.06f*recoil,x,y+13f)
            }
            State.ATTACK->{
                val windup=approach(pose.time/0.32f)
                val strike=approach((pose.time-0.32f)/0.28f)
                val recover=approach((pose.time-0.60f)/0.40f)
                val lean=-7f*windup+17f*strike-10f*recover
                c.rotate(lean,x,y+11f)
                c.translate(3.2f*strike*(1f-recover),
                    -1.6f*windup+1.6f*strike)
            }
            State.DEATH->{
                // Visible collapse onto the ground, then fade. The last
                // frame is a low shadow rather than a disappearing sprite.
                c.translate(4.5f*pose.time,4.0f*pose.time)
                c.rotate(29f*pose.time,x,y+15f)
                c.scale(1f+0.18f*pose.time,
                    1f-0.79f*pose.time,x,y+16f)
            }
        }
    }

    /**
     * Additional pixel art: moving lower limbs, shoulder outlines, weapons
     * and spell accents. Distinct from the old static torso sprites.
     */
    fun details(c:Canvas,x:Float,y:Float,pose:Pose,biome:Int,now:Long){
        val stride=if(pose.state==State.WALK)pose.phase*4.2f else 0f
        val edge=when(pose.role){
            Role.FAST->0xFFA8D4B5.toInt()
            Role.TANK->0xFF9BA8B8.toInt()
            Role.CASTER->0xFFB4A8EC.toInt()
            Role.ELITE->0xFFEAC27A.toInt()
            Role.BOSS->0xFFF2B16F.toInt()
            else->0xFFD8CCAD.toInt()
        }
        val shade=when(biome){
            1->0xFF50785C.toInt()
            2->0xFF855253.toInt()
            3->0xFF547C96.toInt()
            else->0xFF655E77.toInt()
        }
        when(pose.role){
            Role.STANDARD->{
                // Knee and sword-hand highlights swing with each walk frame.
                line(c,x-7f,y+14f,x-8f-stride,y+23f,edge,2.1f)
                line(c,x+8f,y+14f,x+8f+stride,y+23f,edge,2.1f)
                rect(c,x+16f,y-11f,3f,8f,edge)
                rect(c,x-11f,y-30f,6f,2f,edge)
            }
            Role.FAST->{
                // Lean agile creatures and scavengers; legs/claws alternate.
                line(c,x-14f,y+12f,x-16f+stride,y+20f,edge,3f)
                line(c,x+13f,y+12f,x+16f-stride,y+20f,edge,3f)
                line(c,x-20f,y+20f,x-13f+stride,y+20f,shade,2f)
                line(c,x+13f-stride,y+20f,x+20f,y+20f,shade,2f)
                rect(c,x-17f,y-19f,4f,3f,edge)
                rect(c,x+13f,y-19f,4f,3f,edge)
            }
            Role.TANK->{
                // Wide pauldrons and knee plates distinguish heavy enemies.
                rect(c,x-24f,y-18f,9f,8f,shade)
                rect(c,x+15f,y-18f,9f,8f,shade)
                rect(c,x-23f,y-19f,7f,3f,edge)
                rect(c,x+16f,y-19f,7f,3f,edge)
                rect(c,x-13f-stride*0.3f,y+17f,9f,5f,edge)
                rect(c,x+4f+stride*0.3f,y+17f,9f,5f,edge)
                rect(c,x-4f,y-8f,8f,2f,edge)
            }
            Role.CASTER->{
                // Floating spell motes and a flickering runic core.
                val flicker=if(pose.state==State.IDLE||pose.state==State.WALK)
                    sin(now/190.0).toFloat()*3f else 0f
                rect(c,x-3f,y-10f,6f,8f,shade)
                rect(c,x-2f,y-8f,4f,4f,edge)
                rect(c,x-22f,y-17f+flicker,5f,5f,edge)
                rect(c,x+18f,y-22f-flicker,4f,4f,edge)
                line(c,x+23f,y+9f,x+23f,y-24f,edge,2.8f)
                rect(c,x+20f,y-28f,7f,7f,shade)
            }
            Role.ELITE->{
                // Gold crested shoulder guards, distinct at small zoom.
                rect(c,x-25f,y-22f,12f,7f,0xFF8F6748.toInt())
                rect(c,x+13f,y-22f,12f,7f,0xFF8F6748.toInt())
                rect(c,x-22f,y-23f,8f,3f,edge)
                rect(c,x+14f,y-23f,8f,3f,edge)
                rect(c,x-3f,y-30f,6f,6f,edge)
                line(c,x-4f,y+16f,x-4f-stride*0.4f,y+25f,edge,2f)
                line(c,x+4f,y+16f,x+4f+stride*0.4f,y+25f,edge,2f)
            }
            Role.BOSS->{
                rect(c,x-11f,y-32f,7f,3f,edge)
                rect(c,x+5f,y-32f,7f,3f,edge)
                rect(c,x-4f,y-4f,8f,8f,shade)
                rect(c,x-2f,y-3f,4f,5f,edge)
                rect(c,x-24f,y-16f,10f,4f,edge)
                rect(c,x+14f,y-16f,10f,4f,edge)
                line(c,x-13f,y+21f,x-13f-stride*0.3f,y+29f,edge,3f)
                line(c,x+13f,y+21f,x+13f+stride*0.3f,y+29f,edge,3f)
            }
        }
        // Weapon/hand cue has a distinct arc during retaliation.
        if(pose.state==State.ATTACK){
            val thrust=approach((pose.time-0.22f)/0.38f)
            val retract=approach((pose.time-0.72f)/0.28f)
            val reach=thrust*(1f-retract)
            val height=if(pose.role==Role.CASTER)-13f else -2f
            line(c,x+12f,y+height,
                x+21f+11f*reach,y-13f+height-13f*reach,
                edge,if(pose.role==Role.TANK)4f else 2.4f)
        }
    }

    /** Lightweight hit and attack effects aligned to the actual foe. */
    fun effects(c:Canvas,x:Float,y:Float,pose:Pose,warning:Boolean){
        when(pose.state){
            State.HIT->{
                val alpha=(190f*(1f-pose.time)).toInt().coerceIn(0,255)
                val impact=Color.argb(alpha,255,242,202)
                line(c,x-15f,y-27f,x-5f,y-37f,impact,2.5f)
                line(c,x+4f,y-32f,x+14f,y-42f,impact,2.5f)
                rect(c,x-3f,y-12f,6f,5f,impact)
            }
            State.ATTACK->{
                if(pose.time in 0.23f..0.73f){
                    val glow=if(pose.role==Role.CASTER)
                        0xFFA6C9FA.toInt() else 0xFFEDB48E.toInt()
                    line(c,x+15f,y-26f,x+29f,y-33f,glow,2f)
                    line(c,x+20f,y-22f,x+32f,y-18f,glow,2f)
                }
            }
            State.DEATH->{
                val fade=(1f-pose.time).coerceIn(0f,1f)
                val dust=Color.argb((145f*fade).toInt(),153,141,127)
                for(i in 0..5){
                    val side=if(i%2==0)1f else -1f
                    val travel=pose.time*(9f+i*3f)
                    rect(c,x+side*travel,y+4f-(i%3)*7f-pose.time*7f,
                        if(i%3==0)3f else 2f,2f,dust)
                }
            }
            else->Unit
        }
        if(warning && pose.state!=State.DEATH){
            rect(c,x-17f,y+15f,34f,2f,0xFFBF6056.toInt())
            rect(c,x-15f,y+11f,3f,3f,0xFFF7B085.toInt())
            rect(c,x+12f,y+11f,3f,3f,0xFFF7B085.toInt())
        }
    }
}
