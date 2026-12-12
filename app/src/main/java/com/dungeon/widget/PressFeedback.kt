package com.dungeon.widget

import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.view.MotionEvent
import android.view.View

/**
 * Consistent visible feedback for all interactive game controls.
 * A bounded amber ripple and a short press scale work with TextView,
 * inventory tiles, tabs and existing background drawables.
 */
internal object PressFeedback {
    fun attach(view:View,radiusDp:Int=10){
        val radius=radiusDp*view.resources.displayMetrics.density
        val mask=GradientDrawable().apply{
            setColor(Color.WHITE)
            cornerRadius=radius
        }
        view.foreground=RippleDrawable(
            ColorStateList(
                arrayOf(intArrayOf(android.R.attr.state_pressed),intArrayOf()),
                intArrayOf(Color.argb(95,236,190,103),Color.TRANSPARENT)),null,mask)
        view.isClickable=true
        view.isFocusable=true
        view.setOnTouchListener{v,event->
            when(event.actionMasked){
                MotionEvent.ACTION_DOWN->{
                    v.animate().cancel()
                    v.animate().scaleX(0.975f).scaleY(0.975f)
                        .setDuration(65L).start()
                }
                MotionEvent.ACTION_UP,MotionEvent.ACTION_CANCEL->{
                    v.animate().cancel()
                    v.animate().scaleX(1f).scaleY(1f)
                        .setDuration(115L).start()
                }
            }
            false
        }
    }
}
