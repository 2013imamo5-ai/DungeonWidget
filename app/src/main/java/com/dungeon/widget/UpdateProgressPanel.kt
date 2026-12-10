package com.dungeon.widget

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView

/**
 * Progress display shared by portrait and landscape screens.
 * Transfer and PackageInstaller staging use actual byte percentages.
 * Final system installation is indeterminate, never a fake percentage.
 */
internal class UpdateProgressPanel(ctx:Context):LinearLayout(ctx){
    private fun dp(value:Int)=(value*resources.displayMetrics.density+0.5f).toInt()
    private val title=TextView(ctx)
    private val description=TextView(ctx)
    private val downloadLabel=TextView(ctx)
    private val installLabel=TextView(ctx)
    private val downloadBar=progressBar(ctx,Color.rgb(115,188,153))
    private val installBar=progressBar(ctx,Color.rgb(224,175,102))
    private var last:UpdateChecker.ProgressState?=null

    private fun progressBar(ctx:Context,color:Int)=
        ProgressBar(ctx,null,android.R.attr.progressBarStyleHorizontal).apply{
            max=100
            progress=0
            isIndeterminate=false
            progressTintList=ColorStateList.valueOf(color)
            indeterminateTintList=ColorStateList.valueOf(color)
            progressBackgroundTintList=ColorStateList.valueOf(
                Color.rgb(53,66,79))
        }

    private fun label(t:TextView,size:Float,col:Int){
        t.textSize=size
        t.setTextColor(col)
        t.gravity=Gravity.START
    }
    init{
        orientation=VERTICAL
        setPadding(dp(10),dp(8),dp(10),dp(8))
        background=GradientDrawable().apply{
            setColor(Color.rgb(25,36,49))
            setStroke(dp(1),Color.rgb(122,98,68))
            cornerRadius=dp(10).toFloat()
        }
        label(title,13f,Color.rgb(237,201,141))
        label(description,11f,Color.rgb(213,222,230))
        label(downloadLabel,11f,Color.rgb(194,204,217))
        label(installLabel,11f,Color.rgb(194,204,217))
        addView(title,LayoutParams(-1,-2))
        addView(description,LayoutParams(-1,-2))
        addView(downloadLabel,LayoutParams(-1,-2).apply{topMargin=dp(5)})
        addView(downloadBar,LayoutParams(-1,dp(9)).apply{topMargin=dp(2)})
        addView(installLabel,LayoutParams(-1,-2).apply{topMargin=dp(4)})
        addView(installBar,LayoutParams(-1,dp(9)).apply{topMargin=dp(2)})
        visibility=View.GONE
    }
    fun render(state:UpdateChecker.ProgressState?){
        if(state==last)return
        last=state
        if(state==null){
            visibility=View.GONE
            return
        }
        visibility=View.VISIBLE
        title.text=if(state.version.isBlank())"⬇ ОБНОВЛЕНИЕ"
            else "⬇ ОБНОВЛЕНИЕ · v"+state.version
        description.text=state.detail
        downloadBar.isIndeterminate=state.downloadIndeterminate
        if(!state.downloadIndeterminate)
            downloadBar.progress=state.downloadPercent
        installBar.isIndeterminate=state.installIndeterminate
        if(!state.installIndeterminate)
            installBar.progress=state.installPercent
        downloadLabel.text=when{
            state.downloadIndeterminate->"Загрузка APK: ожидание данных"
            else->"Загрузка APK: "+state.downloadPercent+"%"
        }
        installLabel.text=when{
            state.stage=="installing"||state.stage=="confirmation"->
                "Установка: ожидаем результат Android"
            state.installIndeterminate->"Установка: выполняется"
            else->"Подготовка к установке: "+state.installPercent+"%"
        }
    }
}
