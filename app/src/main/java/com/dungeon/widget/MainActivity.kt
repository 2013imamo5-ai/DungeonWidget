package com.dungeon.widget

import android.app.Activity
import android.app.Dialog
import android.app.AlertDialog
import android.content.pm.ActivityInfo
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.BitmapDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

class MainActivity:Activity(){
    private val handler=Handler(Looper.getMainLooper())
    private lateinit var root:LinearLayout
    private lateinit var header:ImageView
    private lateinit var headline:TextView
    private lateinit var scene:ImageView
    // The updater panel belongs to Settings, next to its controls.
    // Other game tabs and the landscape dungeon stay uncluttered.
    private var updateProgress:UpdateProgressPanel?=null
    private lateinit var narration:TextView
    private lateinit var tabs:LinearLayout
    private lateinit var body:LinearLayout
    private lateinit var details:ScrollView
    private var expeditionStatsView:TextView?=null
    private var pauseControl:TextView?=null
    private var potionControl:TextView?=null
    private var page=0
    private var sortMode=0
    private var frame=0
    private var lastUpdate=0L
    private var lastNumbers=0L
    private val dungeonMotion=DungeonMotion()
    private var lastWidgetRefresh=0L
    private var lastPageRefresh=0L
    private var state=HeroState()
    private var running=false
    private var roomEnteredAt=System.currentTimeMillis()
    private var previousRoomFrame:Bitmap?=null
    private var fullscreenDialog:Dialog?=null
    private var fullscreenView:ImageView?=null
    private var fullscreenLabel:TextView?=null
    private var fullscreenPause:TextView?=null
    private var fullscreenPotion:TextView?=null
    private var fullscreenPreviousOrientation:Int?=null
    private fun dp(n:Int)=(n*resources.displayMetrics.density+0.5f).toInt()
    private val gold get()=GothicTheme.gold
    private val muted get()=GothicTheme.muted
    private val ivory get()=GothicTheme.ivory
    private val panel get()=when(state.theme){1->0xFF15151F.toInt();2->0xFF1B211D.toInt();else->GothicTheme.panel}
    private val base get()=when(state.theme){1->0xFF090B13.toInt();2->0xFF111913.toInt();else->GothicTheme.ink}
    private var appliedTheme=-1
    private fun background(bg:Int=panel,stroke:Int=GothicTheme.bronze,radius:Int=16)=
        GothicTheme.frame(this,bg,stroke,radius)
    private fun text(t:String,size:Float=14f,shade:Int=ivory,bold:Boolean=false):TextView{
        return TextView(this).apply{
            this.text=t;textSize=size;setTextColor(shade)
            typeface=GothicTheme.font(bold)
            if(bold)letterSpacing=0.012f
            setPadding(dp(3),dp(3),dp(3),dp(3))
        }
    }
    private fun addLine(parent:LinearLayout,t:String,size:Float=14f,shade:Int=ivory,bold:Boolean=false):TextView{
        val v=text(t,size,shade,bold);parent.addView(v);return v
    }
    private fun gap(parent:LinearLayout,n:Int=8){
        parent.addView(View(this),LinearLayout.LayoutParams(1,dp(n)))
    }
    private fun card(parent:LinearLayout,title:String,bodyText:String="",content:(LinearLayout.()->Unit)?=null):LinearLayout{
        val c=LinearLayout(this).apply{
            orientation=LinearLayout.VERTICAL
            background=background()
            setPadding(dp(13),dp(12),dp(13),dp(12))
        }
        parent.addView(c,LinearLayout.LayoutParams(-1,-2).apply{bottomMargin=dp(10)})
        addLine(c,title,15f,gold,true).apply{
            GothicTheme.heading(this)
            gravity=Gravity.START or Gravity.CENTER_VERTICAL
            setPadding(dp(5),dp(3),dp(5),dp(4))
        }
        if(bodyText.isNotBlank())addLine(c,bodyText,13f,muted)
        if(content!=null){gap(c,6);c.content()}
        return c
    }
    private fun action(parent:LinearLayout,label:String,enabled:Boolean=true,tint:Boolean=false,fn:()->Unit):TextView{
        val v=text(label,14f,if(enabled)ivory else muted,true).apply{
            gravity=Gravity.CENTER
            setPadding(dp(12),dp(12),dp(12),dp(12))
            background=background(if(tint)GothicTheme.selected else GothicTheme.button,
                if(tint)gold else GothicTheme.bronze,12)
            alpha=if(enabled)1f else 0.5f
            if(enabled){
                setOnClickListener{fn()}
                PressFeedback.attach(this,12)
            }
        }
        parent.addView(v,LinearLayout.LayoutParams(-1,-2).apply{topMargin=dp(5)})
        return v
    }
    private fun row(parent:LinearLayout):LinearLayout{
        val l=LinearLayout(this).apply{orientation=LinearLayout.HORIZONTAL;gravity=Gravity.CENTER_VERTICAL}
        parent.addView(l,LinearLayout.LayoutParams(-1,-2));return l
    }
    private fun mini(parent:LinearLayout,label:String,fn:()->Unit){
        val v=text(label,12f,ivory,true).apply{
            gravity=Gravity.CENTER
            setPadding(dp(6),dp(10),dp(6),dp(10))
            val chosen=label.startsWith("✓")
            background=background(if(chosen)GothicTheme.selected else GothicTheme.button,
                if(chosen)gold else GothicTheme.bronze,9)
            setOnClickListener{fn()}
            PressFeedback.attach(this,9)
        }
        parent.addView(v,LinearLayout.LayoutParams(0,-2,1f).apply{marginEnd=dp(5)})
    }
    private val animator=object:Runnable{
        override fun run(){
            if(!running||isFinishing)return
            val now=System.currentTimeMillis()
            // Frequent reads keep the rendered position aligned with 1,050ms
            // simulation ticks. Previously a 950ms poll could leave the hero
            // stalled and then make him jump nearly one entire tile.
            if(now-lastUpdate>=180L){
                val beforeFloor=state.floor
                val beforeRoom=state.room
                state=DungeonGame.advance(this@MainActivity)
                if(beforeFloor!=state.floor||beforeRoom!=state.room){
                    // Save one frame of the outgoing room. The renderer
                    // crossfades it into the new room before returning to
                    // normal camera tracking.
                    val outgoing=if(fullscreenDialog?.isShowing==true)
                        fullscreenView?.drawable else scene.drawable
                    previousRoomFrame=(outgoing as? BitmapDrawable)?.bitmap
                    roomEnteredAt=now
                    dungeonMotion.reset()
                }
                lastUpdate=now
                if(now-lastNumbers>=540L){
                    updateNumbers()
                    lastNumbers=now
                }
                if(now-lastPageRefresh>=9000L)refreshPage()
            }
            val updateState=UpdateChecker.progress(this@MainActivity)
            updateProgress?.render(updateState)
            val age=(now-roomEnteredAt).coerceAtLeast(0).coerceAtMost(2000).toInt()
            if(age>=750)previousRoomFrame=null
            val clearGraphics=GameArtLibrary.smoothGraphics(this@MainActivity)
            if(fullscreenDialog?.isShowing==true){
                fullscreenView?.setImageDrawable(BitmapDrawable(resources,
                    DungeonScene.render(state,frame++,true,
                        if(clearGraphics)1.25f else 1.48f,age,true,
                        dungeonMotion,previousRoomFrame,this@MainActivity,
                        gameArt=GameArtLibrary.enabled(this@MainActivity),
                        highQuality=clearGraphics)).apply{isFilterBitmap=clearGraphics})
                fullscreenLabel?.text="♥ "+state.hp+"/"+state.maxHp+
                    "\nУровень "+state.level+" · Этаж "+(if(state.inCamp)0 else state.floor)+
                    "\n"+state.log
                fullscreenPause?.text=if(state.paused)"▶ ПРОДОЛЖИТЬ" else "⏸ ПАУЗА"
                fullscreenPotion?.text="✚ ЗЕЛЬЕ ×"+state.potions
                fullscreenPotion?.alpha=if(state.potions>0&&state.hp<state.maxHp)
                    1f else 0.45f
            }else{
                // One persistent live dungeon viewport across every tab.
                scene.setImageDrawable(BitmapDrawable(resources,
                    DungeonScene.render(state,frame++,true,
                        if(clearGraphics)1.20f else 1.40f,age,true,
                        dungeonMotion,previousRoomFrame,this@MainActivity,
                        gameArt=GameArtLibrary.enabled(this@MainActivity),
                        highQuality=clearGraphics)).apply{isFilterBitmap=clearGraphics})
            }
            if(now-lastWidgetRefresh>=12000L){
                DungeonWidgetProvider.refreshAll(this@MainActivity)
                lastWidgetRefresh=now
            }
            handler.postDelayed(this,if(state.eco)240L else 50L)
        }
    }
    override fun onCreate(savedInstanceState:Bundle?){
        super.onCreate(savedInstanceState)
        state=DungeonGame.advance(this)
        roomEnteredAt=System.currentTimeMillis()
        window.statusBarColor=base;window.navigationBarColor=base
        window.decorView.systemUiVisibility=0
        root=LinearLayout(this).apply{
            orientation=LinearLayout.VERTICAL
            setPadding(dp(13),dp(8),dp(13),dp(10))
            background=GothicTheme.backdrop(this@MainActivity,base)
        }
        appliedTheme=state.theme
        root.setOnApplyWindowInsetsListener{_,insets->
            val sb=insets.getInsets(WindowInsets.Type.statusBars())
            val nb=insets.getInsets(WindowInsets.Type.navigationBars())
            root.setPadding(dp(13),dp(8)+sb.top,dp(13),dp(10)+nb.bottom)
            insets
        }
        header=ImageView(this).apply{
            setImageBitmap(GothicTheme.logo(this@MainActivity))
            scaleType=ImageView.ScaleType.FIT_CENTER
            contentDescription="DungeonWidget"
            setPadding(dp(9),dp(1),dp(9),dp(1))
        }
        root.addView(header,LinearLayout.LayoutParams(-1,dp(58)))
        headline=text("",15f,gold,true).apply{
            gravity=Gravity.CENTER;letterSpacing=0.045f
            setPadding(dp(3),dp(3),dp(3),dp(6))
        }
        root.addView(headline)
        scene=ImageView(this).apply{
            scaleType=ImageView.ScaleType.FIT_XY
            setBackgroundColor(GothicTheme.ink)
            setPadding(dp(5),dp(5),dp(5),dp(5))
            setOnClickListener{showFullscreen()}
            // An always-focused large ImageView could paint amber over
            // the entire dungeon. Keep feedback off the live game image.
            isFocusable=false
            foreground=GothicTheme.sceneBorder(this@MainActivity)
        }
        root.addView(scene,LinearLayout.LayoutParams(-1,dp(265)))
        narration=text("",13f,muted).apply{gravity=Gravity.CENTER;maxLines=2;minLines=2}
        root.addView(narration)
        gap(root,7)
        tabs=LinearLayout(this).apply{orientation=LinearLayout.HORIZONTAL}
        root.addView(tabs,LinearLayout.LayoutParams(-1,dp(60)))
        details=ScrollView(this).apply{isFillViewport=false;overScrollMode=View.OVER_SCROLL_IF_CONTENT_SCROLLS}
        body=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;setPadding(0,dp(12),0,dp(12))}
        details.addView(body)
        root.addView(details,LinearLayout.LayoutParams(-1,0,1f))
        setContentView(root)
        updateNumbers();buildTabs();refreshPage()
        UpdateChecker.schedule(this)
        UpdateChecker.check(this)
    }
    override fun onResume(){
        super.onResume();running=true;state=DungeonGame.advance(this)
        UpdateChecker.onResume(this)
        dungeonMotion.reset()
        previousRoomFrame=null
        lastUpdate=0L;lastNumbers=0L
        handler.removeCallbacks(animator);handler.post(animator)
    }
    override fun onPause(){
        running=false;handler.removeCallbacks(animator)
        UpdateChecker.onPause(this)
        super.onPause()
    }
    override fun onDestroy(){
        fullscreenDialog?.dismiss()
        super.onDestroy()
    }
    private fun showFullscreen(){
        if(fullscreenDialog?.isShowing==true)return
        // The game world is 320×208. Stretching it to a tall portrait frame
        // would deform characters and props; FIT_CENTER caused huge black
        // stripes in the old portrait dialog. Show the big view in landscape.
        val oldOrientation=requestedOrientation
        fullscreenPreviousOrientation=oldOrientation
        val dialog=Dialog(this,android.R.style.Theme_Black_NoTitleBar_Fullscreen)
        val container=LinearLayout(this).apply{
            orientation=LinearLayout.HORIZONTAL
            background=GothicTheme.backdrop(this@MainActivity,base)
            setPadding(dp(6),dp(6),dp(6),dp(6))
        }
        val big=ImageView(this).apply{
            scaleType=ImageView.ScaleType.FIT_CENTER
            setBackgroundColor(GothicTheme.ink)
            foreground=GothicTheme.sceneBorder(this@MainActivity)
            setPadding(dp(5),dp(5),dp(5),dp(5))
            adjustViewBounds=false
        }
        container.addView(big,LinearLayout.LayoutParams(0,-1,1f).apply{
            marginEnd=dp(6)
        })

        // The controls live BESIDE the aspect-correct game, never above
        // and below its image. This leaves nearly all of the height for play
        // and prevents the minimap or hero from being stretched or clipped.
        val sidebar=ScrollView(this).apply{
            isFillViewport=false
            overScrollMode=View.OVER_SCROLL_IF_CONTENT_SCROLLS
            background=background(panel,GothicTheme.bronze,9)
        }
        val controls=LinearLayout(this).apply{
            orientation=LinearLayout.VERTICAL
            setPadding(dp(8),dp(8),dp(8),dp(8))
        }
        sidebar.addView(controls,android.widget.FrameLayout.LayoutParams(-1,-2))
        container.addView(sidebar,LinearLayout.LayoutParams(dp(160),-1))
        val hint=text("⚔ ПОДЗЕМЕЛЬЕ",15f,gold,true).apply{
            gravity=Gravity.CENTER
        }
        controls.addView(hint)
        val label=text("",13f,ivory,true).apply{
            gravity=Gravity.START
            setPadding(0,dp(9),0,dp(10))
        }
        controls.addView(label,LinearLayout.LayoutParams(-1,-2))
        val pause=action(controls,if(state.paused)"▶ ПРОДОЛЖИТЬ" else "⏸ ПАУЗА"){
            change{DungeonGame.toggle(this@MainActivity)}
        }
        val potion=action(controls,"✚ ЗЕЛЬЕ ×"+state.potions){
            change{DungeonGame.usePotion(this@MainActivity)}
        }
        action(controls,"✕ ЗАКРЫТЬ СЦЕНУ"){dialog.dismiss()}
        dialog.setContentView(container)
        dialog.setOnDismissListener{
            fullscreenDialog=null
            fullscreenView=null
            fullscreenLabel=null
            fullscreenPause=null
            fullscreenPotion=null
            val restore=fullscreenPreviousOrientation
            fullscreenPreviousOrientation=null
            if(restore!=null)requestedOrientation=restore
        }
        fullscreenDialog=dialog
        fullscreenView=big
        fullscreenLabel=label
        fullscreenPause=pause
        fullscreenPotion=potion
        dialog.show()
        dialog.window?.setLayout(-1,-1)
        requestedOrientation=ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
    }
    // One source of truth for the expedition stats: avoid stale progress
    // while the scene and narration keep changing every few hundred ms.
    private fun expeditionStatsText():String{
        val map=DungeonMap.get(state.floor,state.room)
        return "Разведано "+DungeonExploration.exploredPercent(state,map)+"% карты"+
            " · Обнаружено "+DungeonExploration.seenEvents(state,map)+" событий"+
            "\nПройдено комнат: "+state.roomsCleared+
            "   ·   Лучшая глубина: "+state.bestFloor+
            "\nУбито врагов: "+state.kills+"   ·   Боссов: "+state.bosses+
            "   ·   Элитных: "+state.elitesDefeated+
            "\nСундуков: "+state.chests+"   ·   Реликвий: "+state.relics+
            "\nКритические удары: "+state.crit+"%   ·   Уклонение: "+state.dodge+"%"
    }
    private fun updateNumbers(){
        window.statusBarColor=base;window.navigationBarColor=base
        if(appliedTheme!=state.theme){
            root.background=GothicTheme.backdrop(this,base)
            appliedTheme=state.theme
        }
        headline.text=if(state.inCamp)"ЭТАЖ 0   ·   УБЕЖИЩЕ" else "ЭТАЖ "+state.floor+"   ·   "+state.biome
        val battle=if(state.enemyHp>0){
            "  ·  ⚔ "+state.enemy+" "+state.enemyHp+"/"+state.enemyMaxHp+" HP"
        }else ""
        val map=DungeonMap.get(state.floor,state.room)
        val explored=DungeonExploration.exploredPercent(state,map)
        val summary=if(state.log.startsWith("Разведка:"))
            "Герой осматривает проходы" else state.log
        narration.text=if(state.inCamp)"Безопасный этаж · костёр, кузница, лечебница и разведчики\nПоход сохранён: этаж "+state.floor+", комната "+state.room else summary+"\nКОМНАТА "+state.room+"/8  ·  Разведано "+explored+"%"+
            (if(state.paused)"  ·  ПАУЗА" else "")+battle
        if(page==0){
            expeditionStatsView?.text=expeditionStatsText()
            pauseControl?.text=if(state.paused)"▶ ПРОДОЛЖИТЬ" else "⏸ ПАУЗА"
            potionControl?.let{
                it.text="🧪 ЗЕЛЬЕ ×"+state.potions
                it.alpha=if(state.potions>0&&state.hp<state.maxHp)1f else 0.55f
            }
        }
    }
    private fun buildTabs(){
        tabs.removeAllViews()
        val labels=listOf("ПОХОД","ЛУТ","ЛАГЕРЬ","ГЕРОЙ","ОПЦИИ")
        val icons=listOf(0,1,2,3,4)
        labels.forEachIndexed{idx,label->
            val active=page==idx
            val tile=LinearLayout(this).apply{
                orientation=LinearLayout.VERTICAL
                gravity=Gravity.CENTER
                setPadding(dp(2),dp(3),dp(2),dp(3))
                background=background(if(active)GothicTheme.selected else GothicTheme.button,
                    if(active)gold else GothicTheme.bronze,10)
                contentDescription=label
                setOnClickListener{switchPage(idx)}
                PressFeedback.attach(this,10)
            }
            tile.addView(ImageView(this).apply{
                setImageBitmap(GothicTheme.icon(this@MainActivity,icons[idx]))
                scaleType=ImageView.ScaleType.FIT_CENTER
                background=null
            },LinearLayout.LayoutParams(dp(29),dp(29)))
            tile.addView(text(label,10f,if(active)gold else ivory,true).apply{
                gravity=Gravity.CENTER;maxLines=1
                setPadding(0,0,0,0)
            },LinearLayout.LayoutParams(-1,-2))
            tabs.addView(tile,LinearLayout.LayoutParams(0,-1,1f).apply{marginEnd=dp(3)})
        }
    }
    private fun switchPage(idx:Int){
        // Keep the same live scene mounted while switching tabs.
        if(idx==2 && !state.inCamp){
            DungeonGame.enterCamp(this)
            state=DungeonGame.advance(this)
            dungeonMotion.reset();previousRoomFrame=null
        }
        if(page!=idx){page=idx;buildTabs();details.scrollTo(0,0)}
        updateNumbers();refreshPage()
    }
    private fun change(fn:()->Boolean){
        if(!fn())Toast.makeText(this,"Недостаточно ресурсов или действие недоступно",Toast.LENGTH_SHORT).show()
        state=DungeonGame.advance(this)
        updateNumbers();refreshPage();DungeonWidgetProvider.refreshAll(this)
    }
    private fun refreshPage(){
        if(!::body.isInitialized)return
        lastPageRefresh=System.currentTimeMillis()
        body.removeAllViews()
        updateProgress=null
        expeditionStatsView=null
        pauseControl=null
        potionControl=null
        when(page){
            0->expedition()
            1->inventory()
            2->camp()
            3->hero()
            else->settings()
        }
    }
    private fun expedition(){
        // Both primary controls fit on one row, freeing room for the scene.
        val controls=LinearLayout(this).apply{
            orientation=LinearLayout.HORIZONTAL
            gravity=Gravity.CENTER_VERTICAL
        }
        body.addView(controls,LinearLayout.LayoutParams(-1,-2).apply{
            bottomMargin=dp(9)
        })
        val pause=text(if(state.paused)"▶ ПРОДОЛЖИТЬ" else "⏸ ПАУЗА",
            15f,ivory,true).apply{
            gravity=Gravity.CENTER
            setPadding(dp(10),dp(12),dp(10),dp(12))
            background=background(GothicTheme.selected,gold,12)
            setOnClickListener{change{DungeonGame.toggle(this@MainActivity)}}
            PressFeedback.attach(this,12)
        }
        pauseControl=pause
        controls.addView(pause,LinearLayout.LayoutParams(0,-2,1f).apply{
            marginEnd=dp(5)
        })
        val enabled=state.potions>0&&state.hp<state.maxHp
        val potion=text("🧪 ЗЕЛЬЕ ×"+state.potions,15f,
            if(enabled)ivory else muted,true).apply{
            gravity=Gravity.CENTER
            setPadding(dp(10),dp(12),dp(10),dp(12))
            background=background(GothicTheme.button,GothicTheme.bronze,12)
            alpha=if(enabled)1f else 0.55f
            setOnClickListener{
                if(state.potions>0&&state.hp<state.maxHp){
                    change{DungeonGame.usePotion(this@MainActivity)}
                }
            }
            PressFeedback.attach(this,12)
        }
        potionControl=potion
        controls.addView(potion,LinearLayout.LayoutParams(0,-2,1f).apply{
            marginStart=dp(5)
        })
        if(state.enemyHp>0){
            val label=if(state.roomKind=="boss")"☠ БОСС" else if(state.elite)"✦ ЭЛИТНЫЙ ВРАГ" else "⚔ СРАЖЕНИЕ"
            card(body,label+" · "+state.enemy,
                "HP врага: "+state.enemyHp+"/"+state.enemyMaxHp+
                " · Раунд "+state.battleRound+
                (if(state.bossPhase>0)" · ФАЗА II" else "")+
                "\nЗаряд умения: "+state.abilityMeter+"/4"+
                " · "+(if(state.enemyWarning)"⚠ Сильная атака!" else "Автобой")) 
        }
        val summaryCard=card(body,"🗺 ПУТЬ ПО ПОДЗЕМЕЛЬЮ",
            expeditionStatsText())
        expeditionStatsView=summaryCard.getChildAt(1) as? TextView
        card(body,"◈ ЕЖЕДНЕВНАЯ ЦЕЛЬ",
            "Победить 10 врагов · "+state.questCount.coerceAtMost(10)+"/10\nНаграда: 100 золота и 2 кристалла"){
            action(this,if(state.questClaimed)"✓ НАГРАДА ПОЛУЧЕНА" else "ЗАБРАТЬ НАГРАДУ",
                state.questCount>=10&&!state.questClaimed){
                change{DungeonGame.claimQuest(this@MainActivity)}
            }
        }
        if(state.offlineReport.isNotBlank())card(body,"☾ ПОКА ТЕБЯ НЕ БЫЛО",state.offlineReport)
        card(body,"✧ БОЕВОЕ СНАРЯЖЕНИЕ",
            "Атака "+state.attack+"   ·   Защита "+state.defense+
                "   ·   Уровень "+state.level+"   ·   Опыт "+state.xp+"/"+(state.level*22)+
                "\nОружие: "+(state.weaponItem?.name?:state.weaponName)+
                "\nБроня: "+(state.armorItem?.name?:state.armorName))
    }
    private fun equipmentOverview(){
        card(body,"⛨ СНАРЯЖЕНИЕ · "+state.className.uppercase(),
            "⚔ "+state.attack+"   ⛨ "+state.defense+"   ♥ "+state.maxHp+
            "   ✦ "+state.crit+"%   ◇ "+state.dodge+"%"){
            addLine(this,"Бонус комплекта: +"+state.setBonus+
                " · Восстановление: +"+state.equipmentStats.regeneration,
                12f,muted)
            val equipAction=row(this)
            mini(equipAction,"✦ ПОДОБРАТЬ ЛУЧШЕЕ"){
                change{DungeonGame.equipBest(this@MainActivity,state.heroClass)}
            }
        }
        // Compact two-column equipment layout. Tapping a slot jumps to
        // the matching items in the same scrollable tab, not a new activity.
        card(body,"ЭКИПИРОВАНО · "+
            state.equipment.values.count{id->state.gear.any{it.id==id}}+
            "/"+EquipmentLogic.slots.size){
            val layout=row(this).apply{gravity=Gravity.TOP}
            fun column(weight:Float)=LinearLayout(this@MainActivity).apply{
                orientation=LinearLayout.VERTICAL
                layout.addView(this,LinearLayout.LayoutParams(0,-2,weight))
            }
            val left=column(1f)
            val center=column(1.65f)
            val right=column(1f)
            fun slotTile(parent:LinearLayout,slot:String){
                val gear=state.gear.firstOrNull{it.id==state.equipment[slot]}
                val tile=LinearLayout(this@MainActivity).apply{
                    orientation=LinearLayout.VERTICAL;gravity=Gravity.CENTER
                    setPadding(dp(2),dp(4),dp(2),dp(4))
                    background=background(GothicTheme.button,
                        gear?.let{PixelGearIcon.rarityColor(it.rarity)}?:GothicTheme.bronze,8)
                    setOnClickListener{
                        if(gear!=null)showGearInfo(slot,gear) else{
                            equipmentFilter=if(slot=="ring2")"ring" else slot
                            refreshPage()
                        }
                    }
                    PressFeedback.attach(this,8)
                }
                parent.addView(tile,LinearLayout.LayoutParams(-1,dp(72)).apply{
                    marginStart=dp(2);marginEnd=dp(2);bottomMargin=dp(4)
                })
                addLine(tile,EquipmentLogic.label(slot),10f,gold,true).apply{
                    gravity=Gravity.CENTER;maxLines=1
                }
                if(gear!=null){
                    tile.addView(ImageView(this@MainActivity).apply{
                        setImageBitmap(PixelGearIcon.create(gear,40))
                    },LinearLayout.LayoutParams(dp(35),dp(35)))
                    addLine(tile,"+"+gear.power,10f,ivory,true).gravity=Gravity.CENTER
                }else addLine(tile,"＋",22f,muted).gravity=Gravity.CENTER
            }
            listOf("helmet","armor","gloves","boots").forEach{slotTile(left,it)}
            listOf("weapon","offhand","ring","ring2","amulet").forEach{slotTile(right,it)}
            center.addView(ImageView(this@MainActivity).apply{
                setImageBitmap(GothicTheme.portrait(this@MainActivity,state))
                scaleType=ImageView.ScaleType.FIT_CENTER
                background=background(GothicTheme.ink,GothicTheme.bronze,9)
                setPadding(dp(3),dp(3),dp(3),dp(3))
                contentDescription="Герой в текущей экипировке"
            },LinearLayout.LayoutParams(-1,dp(235)).apply{marginStart=dp(3);marginEnd=dp(3)})
            addLine(center,state.className,14f,gold,true).gravity=Gravity.CENTER
            addLine(center,"Уровень "+state.level,11f,ivory).gravity=Gravity.CENTER
            addLine(center,"⚔ "+state.attack+"  ⛨ "+state.defense,11f,ivory,true).gravity=Gravity.CENTER
        }
    }
    private fun showGearInfo(slot:String,gear:Gear){
        val alternatives=state.gear.filter{it.slot==gear.slot && it.id!=gear.id}
        val better=alternatives.maxByOrNull{EquipmentLogic.improvement(state,it,slot)}
        val gain=better?.let{EquipmentLogic.improvement(state,it,slot)}?:0
        val message="Сила: "+gear.power+" · "+DungeonGame.rarityName(gear.rarity)+
            "\nСвойство: "+gear.trait+
            (if(gear.set>0)" · Комплект "+gear.set else "")+
            "\n"+(if(gain>0)"↑ Можно усилить: "+better?.name
                else "✓ Улучшений для этого слота не найдено")
        AlertDialog.Builder(this).setTitle(gear.name).setMessage(message)
            .setPositiveButton("ВЫБРАТЬ ПРЕДМЕТ"){_,_->
                equipmentFilter=gear.slot;refreshPage()
            }.setNegativeButton("ЗАКРЫТЬ",null).show()
    }
    private var equipmentFilter="all"
    private fun inventory(){
        equipmentOverview()
        card(body,"▤ ПРЕДМЕТЫ · "+state.gear.size){
            val filterRow=row(this)
            mini(filterRow,if(equipmentFilter=="all")"✓ ВСЕ" else "ВСЕ"){
                equipmentFilter="all";refreshPage()
            }
            if(equipmentFilter!="all")mini(filterRow,
                "✓ "+EquipmentLogic.label(equipmentFilter)){
                equipmentFilter="all";refreshPage()
            }
        }
        card(body,"▤ РЮКЗАК · "+state.gear.size+"/"+state.inventoryLimit,
            "Добыча подбирается автоматически. Нажми «Надеть» или «Разобрать». Два предмета одного комплекта дают бонус +4 к атаке и защите.")
        if(state.gear.isEmpty()){
            card(body,"ПОКА ПУСТО","Продолжай исследовать подземелье: предметы выпадают из врагов и сундуков.")
        }
        card(body,"⚒ ОЧИСТКА РЮКЗАКА",
            "Надетые предметы никогда не разбираются. Если рюкзак заполнен, новая слабая добыча автоматически превращается в материалы."){
            val quick=row(this)
            mini(quick,"1–2 ★"){confirmSalvage(1)}
            mini(quick,"1–3 ★"){confirmSalvage(2)}
        }
        val sorts=row(body)
        mini(sorts,if(sortMode==0)"✓ РЕДКОСТЬ" else "РЕДКОСТЬ"){sortMode=0;refreshPage()}
        mini(sorts,if(sortMode==1)"✓ СИЛА" else "СИЛА"){sortMode=1;refreshPage()}
        mini(sorts,if(sortMode==2)"✓ ТИП" else "ТИП"){sortMode=2;refreshPage()}
        gap(body,9)
        val gearSorted=when(sortMode){
            1->state.gear.sortedByDescending{it.power}
            2->state.gear.sortedWith(compareBy<Gear>{it.slot}.thenByDescending{it.rarity})
            else->state.gear.sortedWith(compareByDescending<Gear>{it.rarity}.thenByDescending{it.power})
        }
        gearSorted.filter{equipmentFilter=="all" || it.slot==equipmentFilter}.forEach{item->
            val equipped=item.id in state.equipment.values
            val improvement=EquipmentLogic.recommendation(state,item)
            val star="★".repeat(item.rarity+1)
            val slot=EquipmentLogic.icon(item.slot)+" "+EquipmentLogic.label(item.slot)
            val ringTarget=if(item.slot=="ring" &&
                EquipmentLogic.improvement(state,item,"ring2")>
                EquipmentLogic.improvement(state,item,"ring"))"ring2" else item.slot
            val delta=EquipmentLogic.preview(state,item,ringTarget=="ring2")
            fun signed(n:Int):String=if(n>0)"+"+n else ""+n
            val differences=listOf(
                "⚔"+signed(delta.attack),
                "⛨"+signed(delta.defense),
                "♥"+signed(delta.health),
                "✦"+signed(delta.crit),
                "◇"+signed(delta.dodge),
                "☘"+signed(delta.regeneration))
            val hasDifference=listOf(delta.attack,delta.defense,delta.health,
                delta.crit,delta.dodge,delta.regeneration).any{it!=0}
            card(body,(if(equipped)"✓ " else if(improvement>0)"↑ " else if(improvement<0)"↓ " else "• ")+star+"  "+item.name,
                slot+" · "+DungeonGame.rarityName(item.rarity)+
                    " · сила "+item.power+" · "+item.trait+
                    (if(item.set>0)" · комплект "+item.set else "")+
                    (if(equipped)" · НАДЕТО" else if(improvement>4)" · УЛУЧШЕНИЕ" else " · сравни с надетым")){
                if(equipped){
                    addLine(this,"✓ НАДЕТО",12f,0xFF9CD6AB.toInt(),true)
                }else{
                    addLine(this,
                        "Изменение характеристик: "+
                        (if(hasDifference)differences.joinToString("   ") else "без изменения"),
                        12f,if(improvement>0)0xFF9CD6AB.toInt()
                            else if(improvement<0)0xFFF0A3A3.toInt() else muted)
                    val buttons=row(this)
                    if(item.slot=="ring"){
                        mini(buttons,"НАДЕТЬ I"){change{
                            DungeonGame.equip(this@MainActivity,item.id,false)
                        }}
                        mini(buttons,"НАДЕТЬ II"){change{
                            DungeonGame.equip(this@MainActivity,item.id,true)
                        }}
                    }else{
                        mini(buttons,"НАДЕТЬ"){change{
                            DungeonGame.equip(this@MainActivity,item.id)
                        }}
                        if(EquipmentLogic.canSalvage(state,item)){
                            mini(buttons,"РАЗОБРАТЬ"){change{
                                DungeonGame.salvage(this@MainActivity,item.id)
                            }}
                        }
                    }
                    if(item.slot=="ring" && EquipmentLogic.canSalvage(state,item)){
                        val misc=row(this)
                        mini(misc,"РАЗОБРАТЬ"){change{
                            DungeonGame.salvage(this@MainActivity,item.id)
                        }}
                    }
                }
            }
        }
    }
    private fun confirmSalvage(maxRarity:Int){
        val items=state.gear.filter{
            it.rarity<=maxRarity && EquipmentLogic.canSalvage(state,it)
        }
        if(items.isEmpty()){
            Toast.makeText(this,"Подходящих предметов нет",Toast.LENGTH_SHORT).show()
            return
        }
        AlertDialog.Builder(this)
            .setTitle("Разобрать "+items.size+" предметов?")
            .setMessage("Будут разобраны только незащищённые, ненадетые "+
                "предметы до "+(maxRarity+1)+" звёзд включительно. "+
                "Избранные, комплектные и новые находки сохранятся. "+
                "Отменить действие нельзя.")
            .setPositiveButton("РАЗОБРАТЬ"){_,_->
                change{DungeonGame.salvageWeak(this@MainActivity,maxRarity)}
            }
            .setNegativeButton("Отмена",null).show()
    }
    private fun camp(){
        card(body,"⌂ ЭТАЖ 0 · УБЕЖИЩЕ",
            "Безопасная часть подземелья. Здесь не идут бои. Возвращение продолжит поход с той же комнаты."){
            action(this,"⚔ ВЕРНУТЬСЯ НА ЭТАЖ "+state.floor,true){
                CampFloorScene.beginExit()
                handler.postDelayed({
                    if(!isFinishing && state.inCamp){
                        change{DungeonGame.leaveCamp(this@MainActivity)}
                        switchPage(0)
                    }
                    CampFloorScene.cancelExit()
                },1000L)
            }
        }
        // Materials and resource explanations now live only in the camp.
        card(body,"☼ ЖИВОЙ ЛАГЕРЬ",
            "Герой осматривает мастерские. Кузнец работает у наковальни, лекарь и разведчики заняты делом. При возвращении герой направляется к порталу.")
        card(body,"◉ ЖИТЕЛИ И ПОРУЧЕНИЯ",
            "Новые услуги лагеря. Ежедневные награды выдаются только один раз, а для задания нужно вернуться из похода."){
            val active=DungeonGame.contractAvailable(state)
            addLine(this,if(!active)"Разведчик: доступно новое поручение"
                else if(state.contractClaimed)"Разведчик: поручение выполнено сегодня"
                else "Победите 8 врагов · прогресс "+DungeonGame.contractProgress(state)+"/8",
                13f,ivory,true)
            if(!active){
                action(this,"ВЗЯТЬ ПОРУЧЕНИЕ · 8 ВРАГОВ",state.inCamp){
                    change{DungeonGame.acceptCampContract(this@MainActivity)}
                }
            }else if(!state.contractClaimed){
                action(this,"ЗАБРАТЬ НАГРАДУ · ЗОЛОТО И МАТЕРИАЛЫ",
                    state.inCamp&&DungeonGame.contractProgress(state)>=8){
                    change{DungeonGame.claimCampContract(this@MainActivity)}
                }
            }
            gap(this,7)
            addLine(this,"◉ Разведчики · уровень "+state.scouts,13f,ivory,true)
            action(this,"СОБРАТЬ НАХОДКИ РАЗВЕДЧИКОВ · РАЗ В ДЕНЬ",
                state.inCamp&&state.scouts>0&&
                    state.scoutCacheDay!=java.time.LocalDate.now().toString()){
                change{DungeonGame.collectScoutCache(this@MainActivity)}
            }
            gap(this,7)
            addLine(this,"✚ Лекарь · уровень "+state.healer,13f,ivory,true)
            action(this,"БЕСПЛАТНАЯ ПОМОЩЬ · РАЗ В ДЕНЬ",
                state.inCamp&&state.healer>0&&
                    state.healerAidDay!=java.time.LocalDate.now().toString()&&
                    (state.hp<state.maxHp||state.effectTicks>0)){
                change{DungeonGame.healerAid(this@MainActivity)}
            }
        }
        card(body,"◈ РЕСУРСЫ И МАТЕРИАЛЫ"){
            addLine(this,"◉ Золото: "+state.gold+
                "     ◈ Кристаллы: "+state.gems,15f,ivory,true)
            addLine(this,"⚒ Материалы: "+state.shards+"     ◇ Припасы: "+state.supplies,15f,gold,true)
            addLine(this,"Материалы — разбор снаряжения и найденные ящики."+
                "\nКристаллы — боссы, реликвии и ежедневные цели.",12f,muted)
        }
        card(body,"🔥 КОСТЁР И ПОДГОТОВКА",
            "Лагерь помогает пережить опасные этажи. Припасы дают -15% входящего урона и бонус к монетам за победы."){
            addLine(this,"♥ Здоровье "+state.hp+"/"+state.maxHp+
                "   ◇ Запас на "+state.supplies+" боёв",14f,ivory,true)
            action(this,"ОТДОХНУТЬ · "+DungeonGame.restCost(state)+" ЗОЛОТА",
                state.inCamp&&state.gold>=DungeonGame.restCost(state)&&
                (state.hp<state.maxHp||state.effectTicks>0)){
                change{DungeonGame.restAtCamp(this@MainActivity)}
            }
            action(this,"СОБРАТЬ ПРИПАСЫ · "+DungeonGame.supplyCost(state)+" ЗОЛОТА",
                state.inCamp&&state.gold>=DungeonGame.supplyCost(state)&&state.supplies==0){
                change{DungeonGame.prepareExpedition(this@MainActivity)}
            }
        }
        card(body,"⌂ ПОСТРОЙКИ ЛАГЕРЯ",
            "Постоянные улучшения сохраняются после гибели героя.")
        val improvements=listOf(
            Triple("camp","⛺ Укрепить лагерь · +6 HP, больше припасов",state.camp),
            Triple("forge","⚒ Улучшить кузницу · +2 атаки",state.forge),
            Triple("healer","✚ Лечебница · +10 HP, сильнее отдых",state.healer),
            Triple("scouts","◉ Разведчики · добыча и бонус припасов",state.scouts)
        )
        for((key,title,level)in improvements){
            card(body,title,"Уровень "+level+" · Цена "+DungeonGame.upgradeCost(level)+" золота"){
                action(this,"УЛУЧШИТЬ",state.inCamp&&state.gold>=DungeonGame.upgradeCost(level)&&level<12){
                    change{DungeonGame.upgrade(this@MainActivity,key)}
                }
            }
        }
        card(body,"⚒ КУЗНИЦА",
            "Материалы: "+state.shards+" · Цена: "+(5+state.forge*2)+" материалов и "+(30+state.forge*12)+" золота"){
            action(this,"ВЫКОВАТЬ СЛУЧАЙНОЕ СНАРЯЖЕНИЕ",
                state.shards>=5+state.forge*2&&state.gold>=30+state.forge*12){
                change{DungeonGame.forgeItem(this@MainActivity)}
            }
            action(this,"УСИЛИТЬ НАДЕТОЕ ОРУЖИЕ · "+(20+state.level*3)+" ЗОЛОТА · "+(4+state.forge)+" МАТЕРИАЛОВ",
                state.weaponItem!=null&&state.gold>=20+state.level*3&&state.shards>=4+state.forge){
                change{DungeonGame.improveWeapon(this@MainActivity)}
            }
        }
        card(body,"✥ СТРАНСТВУЮЩИЙ ТОРГОВЕЦ",
            "Предложения обновляются каждый день. Доступно три товара и лечебные зелья."){
            action(this,"КУПИТЬ ЗЕЛЬЕ · "+(25+state.floor*2)+" МОНЕТ",
                state.gold>=25+state.floor*2){change{DungeonGame.buyPotion(this@MainActivity)}}
            for(idx in 0..2){
                val item=DungeonGame.merchantOffer(state,idx)
                val price=70+state.floor*3+idx*25
                action(this,item.name+" · +"+item.power+" · "+price+" ЗОЛОТА",
                    state.gold>=price){change{DungeonGame.buyOffer(this@MainActivity,idx)}}
            }
        }
        card(body,"▤ ПОСЛЕДНИЕ НАХОДКИ"){
            if(state.lootHistory.isEmpty())
                addLine(this,"Пока находок нет.",12f,muted)
            else state.lootHistory.take(7).forEach{
                addLine(this,it,12f,muted)
            }
        }
    }
    private fun hero(){
        card(body,"✦ ПЕРСОНАЖ · "+state.className,
            "Уровень "+state.level+"  ·  Опыт "+state.xp+"/"+(state.level*22)+
                "\nСила "+state.attack+"  ·  Защита "+state.defense+"  ·  Здоровье "+state.maxHp)
        card(body,"ВЫБЕРИ КЛАСС",
            "Воин: здоровье и броня. Следопыт: крит и уклонение. Маг: повышенная атака."){
            val group=row(this)
            listOf("ВОИН","СЛЕДОПЫТ","МАГ").forEachIndexed{idx,title->
                mini(group,(if(idx==state.heroClass)"✓ " else "")+title){
                    change{DungeonGame.chooseClass(this@MainActivity,idx)}
                }
            }
        }
        card(body,"⚔ ТАКТИКА АВТОБОЯ",
            "Герой использует способности самостоятельно. Изменение тактики влияет на наносимый и получаемый урон.") {
            val tactics=row(this)
            listOf("БАЛАНС","ОСТОРОЖНО","НАПОР").forEachIndexed{idx,name->
                mini(tactics,(if(idx==state.tactic)"✓ " else "")+name){
                    change{DungeonGame.setTactic(this@MainActivity,idx)}
                }
            }
            gap(this,6)
            addLine(this,when(state.heroClass){
                0->"Воин: «Щитовой удар» — мощная атака и снижение входящего урона"
                1->"Следопыт: «Тройной выстрел» — усиленный залп"
                else->"Маг: «Магический всплеск» — урон и восстановление HP"
            },13f,muted)
            addLine(this,"Заряд навыка: "+state.abilityMeter+"/4. Срабатывает автоматически.",12f,muted)
        }
        card(body,"ДЕРЕВО НАВЫКОВ",
            "Очки навыков: "+DungeonGame.skillPoints(state).coerceAtLeast(0)+
                " · Получай одно каждые два уровня"){
            listOf(
                "⚔ Мастерство боя · ур. "+state.skillAttack+" · атака +3",
                "⛨ Стойкость · ур. "+state.skillDefense+" · защита +2",
                "◈ Удача · ур. "+state.skillLuck+" · крит и уворот"
            ).forEachIndexed{idx,title->
                action(this,title,DungeonGame.skillPoints(state)>0){
                    change{DungeonGame.train(this@MainActivity,idx)}
                }
            }
        }
        card(body,"🏆 ДОСТИЖЕНИЯ · "+state.achievements.size+"/8",
            if(state.achievements.isEmpty())"Первое достижение появится после первой победы."
                else state.achievements.sorted().joinToString("   •   "))
        card(body,"☠ БЕСТИАРИЙ · "+state.discovered.size+"/20",
            if(state.discovered.isEmpty())"Здесь появятся встреченные монстры."
                else state.discovered.sorted().joinToString("   •   "))
        card(body,"ИСТОРИЯ",
            "Комнат: "+state.roomsCleared+" · Падений: "+state.deaths+
                " · Боссов: "+state.bosses+" · Реликвий: "+state.relics+
                "\nРекордная глубина: "+state.bestFloor+" · Кристаллов: "+state.gems)
    }
    private fun settings(){
        card(body,"🖼 КАЧЕСТВО ГРАФИКИ",
            "Чёткая графика: внутренняя отрисовка 640×416, "+
            "мягкое масштабирование и более широкий обзор. "+
            "Пиксельный режим: прежний масштаб 320×208. "+
            "Настройка действует только в игре, не в виджете."){
            action(this,
                if(GameArtLibrary.smoothGraphics(this@MainActivity))
                    "КАЧЕСТВО: ЧЁТКАЯ ГРАФИКА · ПЕРЕКЛЮЧИТЬ"
                else "КАЧЕСТВО: ПИКСЕЛЬНАЯ · ПЕРЕКЛЮЧИТЬ"){
                GameArtLibrary.setSmoothGraphics(this@MainActivity,
                    !GameArtLibrary.smoothGraphics(this@MainActivity))
                dungeonMotion.reset()
                previousRoomFrame=null
                refreshPage()
            }
        }
        card(body,"🎨 НОВЫЙ ГЕРОЙ · ПРОВЕРКА",
            "Настоящие кадры из GLB: 8 направлений, ходьба, ожидание, бег. "+
            "Во время боя герой больше не подменяется старой фигурой. "+
            "Мечи, броня, шлемы, сапоги, перчатки и щиты "+
            "видны на герое. Добавлен замах, удар и возврат оружия "+
            "в стойку. Это процедурная анимация поверх GLB, "+
            "не новый клип в исходной модели. "+
            "Настройка не меняет сохранения и домашний виджет."){
            action(this,
                if(GameArtLibrary.enabled(this@MainActivity))
                    "НОВЫЙ ГЕРОЙ: ВКЛЮЧЁН · ВЫКЛЮЧИТЬ"
                else "НОВЫЙ ГЕРОЙ: ВЫКЛЮЧЕН · ВКЛЮЧИТЬ"){
                GameArtLibrary.setEnabled(this@MainActivity,
                    !GameArtLibrary.enabled(this@MainActivity))
                refreshPage()
            }
            action(this,
                if(GameArtLibrary.runPreview(this@MainActivity))
                    "ПРОВЕРКА БЕГА: ВКЛ · ВЕРНУТЬ ХОДЬБУ"
                else "ПРОВЕРКА БЕГА: ВЫКЛ · ПОКАЗАТЬ БЕГ"){
                GameArtLibrary.setRunPreview(this@MainActivity,
                    !GameArtLibrary.runPreview(this@MainActivity))
                refreshPage()
            }
        }
        card(body,"⚙ АВТОМАТИЧЕСКАЯ ИГРА",
            "Виджет не расходует батарею непрерывной анимацией. Игра учитывает время между запусками."){
            addLine(this,"Автоматически пить зелье при HP "+state.autoPotion+"%",13f,muted)
            val thresholdRow=row(this)
            listOf(25,45,65).forEach{n->mini(thresholdRow,""+n+"%"){
                change{DungeonGame.changeSettings(this@MainActivity,potion=n)}
            }}
            action(this,"Авторазбор обычных предметов: "+if(state.autoSalvage)"ВКЛ" else "ВЫКЛ"){
                change{DungeonGame.changeSettings(this@MainActivity,auto=!state.autoSalvage)}
            }
            action(this,"Режим экономии батареи: "+if(state.eco)"ВКЛ" else "ВЫКЛ"){
                change{DungeonGame.changeSettings(this@MainActivity,eco=!state.eco)}
            }
        }
        card(body,"🎨 ОФОРМЛЕНИЕ"){
            addLine(this,"Тема приложения:",13f,muted)
            val themeButtons=row(this)
            listOf("СУМРАК","НОЧЬ","ЛЕС").forEachIndexed{idx,t->
                mini(themeButtons,t){change{DungeonGame.changeSettings(this@MainActivity,theme=idx)}}
            }
            gap(this,8)
            addLine(this,"Непрозрачность фона виджета: "+state.opacity+"%",13f,muted)
            val alphaButtons=row(this)
            listOf(40,70,100).forEach{pct->mini(alphaButtons,""+pct+"%"){
                change{DungeonGame.changeSettings(this@MainActivity,opacity=pct)}
            }}
        }
        card(body,"▣ СОХРАНЕНИЯ","Создай резервную копию в памяти телефона или восстанови ранее сохранённый файл."){
            action(this,"↥ ЭКСПОРТ СОХРАНЕНИЯ"){
                val i=Intent(Intent.ACTION_CREATE_DOCUMENT).apply{
                    addCategory(Intent.CATEGORY_OPENABLE);type="application/json"
                    putExtra(Intent.EXTRA_TITLE,"DungeonWidget-save.json")
                }
                startActivityForResult(i,101)
            }
            action(this,"↧ ВОССТАНОВИТЬ ИЗ ФАЙЛА"){
                val i=Intent(Intent.ACTION_OPEN_DOCUMENT).apply{
                    addCategory(Intent.CATEGORY_OPENABLE);type="*/*"
                }
                startActivityForResult(i,102)
            }
        }
        card(body,"⬇ АВТООБНОВЛЕНИЯ",
            "Новые версии скачиваются прямо из GitHub автоматически. "+
            "Работает через Wi-Fi И через мобильный интернет. "+
            "Android может попросить один раз разрешить установку APK "+
            "или подтвердить обновление.") {
            addLine(this,"Версия "+(
                packageManager.getPackageInfo(packageName,0).versionName
                ?: "неизвестна"),13f,muted)
            addLine(this,"Состояние: "+UpdateChecker.status(this@MainActivity),
                12f,muted)
            if(UpdateChecker.hasPending(this@MainActivity)){
                action(this,"ПОВТОРИТЬ УСТАНОВКУ С ПОДТВЕРЖДЕНИЕМ"){
                    UpdateChecker.retryPending(this@MainActivity)
                }
            }
            action(this,
                "Автоматическая загрузка: "+
                if(UpdateChecker.enabled(this@MainActivity))"ВКЛ" else "ВЫКЛ"){
                UpdateChecker.setEnabled(this@MainActivity,
                    !UpdateChecker.enabled(this@MainActivity))
                refreshPage()
            }
            action(this,"ПРОВЕРИТЬ И ОБНОВИТЬ СЕЙЧАС"){
                UpdateChecker.check(this@MainActivity,true)
                updateProgress?.render(UpdateChecker.progress(this@MainActivity))
            }
            // Show transfer/installation information exactly where the
            // update buttons are; nothing is overlaid on the game viewport.
            val progress=UpdateProgressPanel(this@MainActivity)
            updateProgress=progress
            addView(progress,LinearLayout.LayoutParams(-1,-2).apply{
                topMargin=dp(8)
                bottomMargin=dp(5)
            })
            progress.render(UpdateChecker.progress(this@MainActivity))
            addLine(this,
                "Если первая установка прервётся, сохранённый APK можно "+
                "запустить повторно без скачивания. "+
                "Проверка при открытии игры и периодически в фоне. "+
                "Ограничений по типу сети нет. "+
                "APK проходит проверку подписи перед установкой.",12f,muted)
        }
    }
    @Deprecated("Legacy file picker result")
    override fun onActivityResult(requestCode:Int,resultCode:Int,data:Intent?){
        super.onActivityResult(requestCode,resultCode,data)
        if(resultCode!=RESULT_OK)return
        val uri=data?.data?:return
        try{
            when(requestCode){
                101->{
                    contentResolver.openOutputStream(uri)?.use{
                        it.write(DungeonGame.exportSave(this).toByteArray(Charsets.UTF_8))
                    }
                    Toast.makeText(this,"Сохранение экспортировано",Toast.LENGTH_SHORT).show()
                }
                102->{
                    val raw=contentResolver.openInputStream(uri)?.bufferedReader()?.use{it.readText()}?:return
                    AlertDialog.Builder(this).setTitle("Восстановить прогресс?")
                        .setMessage("Текущий прогресс будет заменён выбранным сохранением.")
                        .setPositiveButton("ВОССТАНОВИТЬ"){_,_->
                            if(DungeonGame.importSave(this,raw)){
                                state=DungeonGame.advance(this);updateNumbers()
                                refreshPage();DungeonWidgetProvider.refreshAll(this)
                            }else Toast.makeText(this,"Неверный файл сохранения",Toast.LENGTH_LONG).show()
                        }.setNegativeButton("Отмена",null).show()
                }
            }
        }catch(_:Exception){Toast.makeText(this,"Ошибка чтения или записи файла",Toast.LENGTH_LONG).show()}
    }
}
