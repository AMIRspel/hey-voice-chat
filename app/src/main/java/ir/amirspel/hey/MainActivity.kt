package ir.amirspel.hey

import android.Manifest.permission.*
import android.app.*
import android.content.*
import android.content.pm.PackageManager
import android.graphics.*
import android.graphics.drawable.*

import android.os.*

import android.view.*
import android.widget.*

import java.util.Locale
import kotlin.math.*

class MainActivity: Activity() {
    private val app get()=application as Hey
    private var pendingCode:String?=null
    private var requestingPermission=false
    private val density get()=resources.displayMetrics.density
    private fun dp(value:Int)=(value*density).roundToInt()
    private lateinit var root:LinearLayout
    private lateinit var digits:LinearLayout
    private lateinit var eyebrow:TextView
    private lateinit var title:TextView
    private lateinit var info:TextView
    private lateinit var nav:LinearLayout
    private lateinit var accents:CallArt
    private lateinit var stage:FrameLayout
    private lateinit var screens:FrameLayout
    private var local:VideoTile?=null
    private var remote:VideoTile?=null
    private val handler=Handler(Looper.getMainLooper())
    private var layoutKey=""
    private fun box(horizontal:Boolean=false)=LinearLayout(this).apply{
        orientation=if(horizontal)LinearLayout.HORIZONTAL else LinearLayout.VERTICAL
        gravity=Gravity.CENTER
    }
    private fun LinearLayout.put(v:View,w:Int=-1,h:Int=-2,weight:Float=0f,gap:Int=0){
        addView(v,LinearLayout.LayoutParams(if(w>0)dp(w) else w,if(h>0)dp(h) else h,weight).apply{ leftMargin=dp(gap) })
    }
    private fun text(label:String,size:Int,bold:Boolean=false,color:Int=ink)=TextView(this).apply {
        text=label;textSize=size.toFloat();setTextColor(color);gravity=Gravity.CENTER
        if(bold)typeface=Typeface.create("sans-serif",Typeface.BOLD)
    }
    private var test:SelfTest?=null
    private var requestingTest=false
    private var pendingCamera:Camera?=null
    private val camera get()=test?.camera?:VoiceService.current?.camera
    private lateinit var statsButton:View
    private lateinit var brand:TextView
    private lateinit var footer:TextView
    private lateinit var foot:LinearLayout
    private lateinit var topSpace:View
    private lateinit var bottomSpace:View
    private var panel:Dialog?=null
    private var refreshPanel:((State)->Unit)?=null
    private var videoKey=""
    private val night=0xff040710.toInt()
    private val navy=0xff0d182d.toInt()
    private val surface=0xff132440.toInt()
    private val edge=0xff233a5d.toInt()
    private val accent=0xff6cc8ff.toInt()
    private val blue=0xff195afa.toInt()
    private val ink=0xfff3f8ff.toInt()
    private val dim=0xffa0b2ce.toInt()
    private val steel=0xff7892b6.toInt()
    private fun shape(fill:Int,r:Int=18,border:Int=0)=GradientDrawable().apply {
        setColor(fill);cornerRadius=dp(r).toFloat()
        if(border!=0)setStroke(dp(1),border)
    }
    private fun blend(a:Int,b:Int,r:Int,stroke:Int=0)=GradientDrawable(
        GradientDrawable.Orientation.TL_BR,intArrayOf(a,b)).apply{
            cornerRadius=dp(r).toFloat()
            if(stroke!=0)setStroke(dp(1),stroke)
        }
    private fun glyph(id:Int,color:Int=ink)=ImageView(this).apply{
        setImageResource(id);setColorFilter(color)
    }
    private fun button(icon:Int,label:String,fill:Int=surface,header:Boolean=false,wide:Boolean=false,action:()->Unit):View {
        val b=box(true)
        val primary=fill==blue
        val fg=if(primary||fill==navy)ink else 0xffc7e2ff.toInt()
        val radius=if(wide)17 else if(header)14 else 19
        val bg=when{
            primary -> blend(0xff267bff.toInt(),0xff1649ec.toInt(),radius,0xff448cff.toInt())
            icon==R.drawable.ic_end -> blend(0xffac294c.toInt(),0xff941f42.toInt(),radius,0xffea6681.toInt())
            else -> blend(fill,navy,radius,edge)
        }
        b.background=RippleDrawable(android.content.res.ColorStateList.valueOf(0x4467beff),bg,null)
        if(icon==R.drawable.ic_mic){
            val ring=GradientDrawable().apply{cornerRadius=dp(radius).toFloat()}
            b.foreground=ring
            b.post(object:Runnable{
                override fun run(){
                    if(!b.isAttachedToWindow)return
                    if(b.isShown && b.windowVisibility==View.VISIBLE){
                        val level=app.meter.level()
                        ring.setStroke(if(level>0f)dp(2)+(dp(4)*level).toInt() else 0,0xff41ebca.toInt())
                    }
                    b.postDelayed(this,50)
                }
            })
        }
        b.contentDescription=label
        val size=if(header)21 else 24
        if(wide)b.setPadding(dp(18),0,dp(16),0)
        b.put(glyph(icon,if(icon==R.drawable.ic_end)ink else fg),size,size)
        if(wide){
            b.put(text(label,17,true,fg).apply{gravity=Gravity.START or Gravity.CENTER_VERTICAL;letterSpacing=-.015f},0,-1,1f,14)
            b.put(glyph(R.drawable.ic_arrow,if(primary)ink else accent),20,20)
        }
        b.setOnClickListener{action()}
        b.isFocusable=true
        return b
    }
    private fun sheet(content:LinearLayout):Dialog{
        val dialog=Dialog(this)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        val scroll=ScrollView(this).apply{
            background=blend(0xff10203a.toInt(),0xff080f1f.toInt(),26,edge)
            clipToOutline=true
            addView(content)
        }
        content.setPadding(dp(20),dp(16),dp(20),dp(20))
        dialog.setContentView(scroll)
        dialog.window?.apply{
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            setGravity(Gravity.BOTTOM)
            setDimAmount(.75f)
            attributes=attributes.apply{y=dp(12)}
            setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        }
        dialog.setOnDismissListener{if(panel===dialog){panel=null;refreshPanel=null}}
        panel=dialog
        dialog.show()
        dialog.window?.setLayout(min(resources.displayMetrics.widthPixels-dp(20),dp(450)),-2)
        return dialog
    }
    private fun heading(parent:LinearLayout,label:String){
        val row=box(true)
        row.put(text(label,23,true).apply{gravity=Gravity.START or Gravity.CENTER_VERTICAL;letterSpacing=-.035f},0,50,1f)
        row.put(button(R.drawable.ic_close,"Close",navy,true){panel?.dismiss()},42,42)
        parent.put(row)
    }
    private fun guide(){
        val view=box()
        heading(view,"How to call")
        fun tip(icon:Int,name:String,detail:String){
            val row=box(true)
            row.put(glyph(icon,accent),24,24)
            val lines=box()
            lines.put(text(name,16,true).apply{gravity=Gravity.START})
            lines.put(text(detail,14,false,dim).apply{gravity=Gravity.START;setPadding(0,dp(4),0,0)})
            row.put(lines,0,-2,1f,16)
            row.setPadding(0,dp(14),0,dp(14))
            view.put(row)
        }
        val prefs=getSharedPreferences("audio",0)
        val mode=android.widget.Switch(this).apply{
            setTextColor(ink)
            textSize=16f
            isChecked=prefs.getBoolean("stable",false)
            fun label(){text=if(isChecked)"Audio · Stable" else "Audio · Smart"}
            label()
            setOnCheckedChangeListener{_,checked->
                prefs.edit().putBoolean("stable",checked).apply()
                label()
            }
        }
        view.put(mode,-1,50)
        view.put(text("Smart adapts automatically. Stable uses less data on weak connections. Applies to your next call.",14,false,dim).apply{gravity=Gravity.START})
        tip(R.drawable.ic_phone,"Create a call","Share the four digits privately. Only one person can join within 10 minutes.")
        tip(R.drawable.ic_keypad,"Join a call","Enter the code, including leading zeros. Tap the mic when you’re ready to talk.")
        tip(R.drawable.ic_video,"Your camera, your choice","Tap video to share your camera. Leaving Hey switches it off. Voice continues in the background.")
        tip(R.drawable.ic_stats,"Check your connection","Tap the signal bars during a call for ping, audio traffic and packet loss.")
        view.put(button(R.drawable.ic_check,"Got it",blue,wide=true){panel?.dismiss()},-1,54)
        sheet(view)
    }
    private fun askTest(){
        if(app.state.room.isNotEmpty()||test!=null)return
        val view=box()
        heading(view,"Device check")
        view.put(text("Preview your camera and hear your voice in 3-second clips. Everything stays on this phone. Headphones recommended.",15,false,dim).apply{
            gravity=Gravity.START;setPadding(0,dp(12),0,dp(24));setLineSpacing(0f,1.2f)
        })
        view.put(button(R.drawable.ic_mic,"Start test",blue,wide=true){
            panel?.dismiss()
            requestingTest=true
            val missing=listOf(RECORD_AUDIO,CAMERA).filterNot{permission(it)}
            if(missing.isEmpty())beginTest() else requestPermissions(missing.toTypedArray(),5)
        },-1,56)
        sheet(view)
    }
    private fun beginTest(){
        requestingTest=false
        if(!permission(RECORD_AUDIO)){
            Toast.makeText(this,"Allow microphone access to test your voice.",Toast.LENGTH_LONG).show()
            return
        }
        if(test!=null||app.state.room.isNotEmpty())return
        pendingCode=null
        val self=SelfTest(app){if(test!=null)render()}
        test=self
        self.begin()
        if(permission(CAMERA))self.camera.start()
        render()
    }
    private fun endTest(){
        val self=test?:return
        test=null
        clearScreens()
        self.close()
        layoutKey=""
        render()
    }
    override fun onBackPressed(){
        if(test!=null)endTest() else super.onBackPressed()
    }
    private fun toggleCamera(){
        if(app.state.held)return
        val cam=camera?:return
        if(cam.enabled)cam.stop()
        else if(permission(CAMERA))cam.start()
        else {pendingCamera=cam;requestPermissions(arrayOf(CAMERA),4)}
    }
    private fun clearScreens(){
        app.local.attach(null);app.remote.attach(null)
        local?.release();remote?.release()
        local=null;remote=null
        screens.removeAllViews()
        videoKey=""
    }
    private fun video(mine:Boolean,theirs:Boolean){
        screens.visibility=if(mine||theirs)View.VISIBLE else View.GONE
        if(!mine&&!theirs){if(videoKey.isNotEmpty())clearScreens();return}
        val key="$mine-$theirs"
        if(key==videoKey){local?.mirror(camera?.front==true);return}
        clearScreens()
        videoKey=key
        if(theirs){
            remote=VideoTile(app)
            screens.addView(remote,FrameLayout.LayoutParams(-1,-1))
            app.remote.attach(remote)
        }
        if(mine){
            val tile=VideoTile(app)
            local=tile
            tile.mirror(camera?.front==true)
            if(!theirs)screens.addView(tile,FrameLayout.LayoutParams(-1,-1))
            else {
                val pip=FrameLayout(this).apply{
                    background=shape(accent,17);clipToOutline=true;elevation=dp(4).toFloat()
                }
                tile.background=null
                val clip=FrameLayout(this).apply{background=shape(night,15);clipToOutline=true}
                clip.addView(tile)
                pip.addView(clip,FrameLayout.LayoutParams(-1,-1).apply{setMargins(dp(2),dp(2),dp(2),dp(2))})
                val w=(resources.configuration.screenWidthDp/4).coerceIn(72,112)
                screens.addView(pip,FrameLayout.LayoutParams(dp(w),dp(w*4/3),Gravity.END or Gravity.TOP).apply{
                    topMargin=dp(16);marginEnd=dp(16)
                })
                var dx=0f;var dy=0f
                pip.setOnTouchListener { v,e->
                    when(e.actionMasked){
                        MotionEvent.ACTION_DOWN->{v.parent.requestDisallowInterceptTouchEvent(true);dx=v.x-e.rawX;dy=v.y-e.rawY}
                        MotionEvent.ACTION_MOVE->{
                            v.x=(dx+e.rawX).coerceIn(dp(8).toFloat(),max(dp(8),screens.width-v.width-dp(8)).toFloat())
                            v.y=(dy+e.rawY).coerceIn(dp(8).toFloat(),max(dp(8),screens.height-v.height-dp(8)).toFloat())
                        }
                        else->v.parent.requestDisallowInterceptTouchEvent(false)
                    }
                    true
                }
            }
            app.local.attach(tile)
        }
        val shade=View(this).apply{background=GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,intArrayOf(0,0xd4040710.toInt()))}
        screens.addView(shade,FrameLayout.LayoutParams(-1,dp(88),Gravity.BOTTOM))
        val caption=if(test!=null)"Local preview" else if(theirs)"Friend" else "You"
        screens.addView(text("  "+caption+"  ",14,true,ink).apply{background=shape(0xc4142b50.toInt(),12,edge);setPadding(dp(6),dp(7),dp(6),dp(7))},FrameLayout.LayoutParams(-2,-2,Gravity.START or Gravity.BOTTOM).apply{marginStart=dp(20);bottomMargin=dp(20)})
        if(mine)screens.addView(button(R.drawable.ic_flip,"Switch camera",navy,true){camera?.flip()},
            FrameLayout.LayoutParams(dp(44),dp(44),Gravity.END or Gravity.BOTTOM).apply{marginEnd=dp(14);bottomMargin=dp(12)})
        screens.alpha=0f;screens.animate().alpha(1f).setDuration(200).start()
    }
    private fun permission(p:String)=checkSelfPermission(p)==PackageManager.PERMISSION_GRANTED
    private fun immersive(){
        if(Build.VERSION.SDK_INT>=30){
            window.insetsController?.apply{
                systemBarsBehavior=WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                hide(WindowInsets.Type.systemBars())
            }
        }else{
            window.decorView.systemUiVisibility=View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or
                View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
                View.SYSTEM_UI_FLAG_LAYOUT_STABLE or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
                View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
        }
    }
    override fun onWindowFocusChanged(focused:Boolean){
        super.onWindowFocusChanged(focused)
        if(focused)immersive()
    }
    override fun onCreate(savedInstanceState:Bundle?){
        super.onCreate(savedInstanceState)
        window.statusBarColor=night;window.navigationBarColor=night
        val scroll=ScrollView(this).apply{
            isFillViewport=true
            background=GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,intArrayOf(night,0xff08152b.toInt(),night))
            setOnApplyWindowInsetsListener { v,insets ->
                v.setPadding(0,insets.systemWindowInsetTop,0,insets.systemWindowInsetBottom)
                insets
            }
        }
        root=box().apply{layoutDirection=View.LAYOUT_DIRECTION_LTR}
        val margin=dp(max(18,(resources.configuration.screenWidthDp-456)/2))
        root.setPadding(margin,dp(14),margin,dp(20))
        scroll.addView(root,FrameLayout.LayoutParams(-1,-2))
        setContentView(scroll)
        immersive()
        val head=box(true)
        head.put(ImageView(this).apply{
            setImageResource(R.drawable.logo)
            contentDescription="Hey"
            setOnLongClickListener { askTest();true }
        },44,44)
        brand=text("Hey",25,true).apply{gravity=Gravity.START or Gravity.CENTER_VERTICAL;letterSpacing=-.045f}
        head.put(brand,0,-2,1f,8)
        statsButton=button(R.drawable.ic_stats,"Call quality",navy,true){showStats()}
        head.put(statsButton,44,44)
        head.put(button(R.drawable.ic_help,"Help",navy,true){guide()},44,44,0f,9)
        root.put(head)
        topSpace=Space(this);root.put(topSpace,-1,12,1f)
        stage=FrameLayout(this)
        accents=CallArt(this)
        stage.addView(accents)
        root.put(stage)
        screens=FrameLayout(this).apply{visibility=View.GONE;background=shape(navy,24,edge);clipToOutline=true}
        root.put(screens,-1,(resources.configuration.screenHeightDp*0.32f).toInt().coerceIn(150,320))

        eyebrow=text("",12,true,accent).apply{letterSpacing=.15f}
        root.put(eyebrow,-1,26)
        digits=digitRow()
        root.put(digits)
        title=text("",38,true).apply{letterSpacing=-.04f}
        root.put(title)
        info=text("",17,false,dim).apply{setLineSpacing(0f,1.15f)}
        root.put(info)
        bottomSpace=Space(this);root.put(bottomSpace,-1,24,1f)
        nav=box(true);root.put(nav)
        foot=box(true)
        foot.setPadding(0,dp(18),0,0)
        foot.put(glyph(R.drawable.ic_lock,steel),16,16)
        footer=text("End-to-end encrypted",12,false,dim);foot.put(footer,-2,-2,0f,6)
        root.put(foot)
        pendingCode=savedInstanceState?.getString("pendingCode")
        if(Build.VERSION.SDK_INT>=33&&!permission(POST_NOTIFICATIONS)&&!getPreferences(0).getBoolean("askedAtLaunch",false)){
            getPreferences(0).edit().putBoolean("askedAtLaunch",true).apply()
            requestingPermission=true
            requestPermissions(arrayOf(POST_NOTIFICATIONS),2)
        }
    }
    override fun onSaveInstanceState(out:Bundle){
        out.putString("pendingCode",pendingCode)
        super.onSaveInstanceState(out)
    }
    private fun digitRow():LinearLayout{
        val row=box(true)
        for(i in 0..3){
            val cell=text("",30,true).apply{
                typeface=Typeface.create("sans-serif-medium",Typeface.NORMAL)
                background=shape(navy,15,edge)
            }
            row.put(cell,0,66,1f,if(i==0)0 else 8)
        }
        return row
    }
    private fun joinDialog(){
        val content=box()
        heading(content,"Join call")
        val note=text("Enter the four-digit code",15,false,dim).apply{gravity=Gravity.START or Gravity.CENTER_VERTICAL}
        content.put(note,-1,42)
        val cells=digitRow()
        val stack=FrameLayout(this)
        stack.addView(cells)
        val input=EditText(this).apply{
            setSingleLine()
            inputType=android.text.InputType.TYPE_CLASS_NUMBER
            keyListener=android.text.method.DigitsKeyListener.getInstance("0123456789۰۱۲۳۴۵۶۷۸۹٠١٢٣٤٥٦٧٨٩")
            setRawInputType(android.text.InputType.TYPE_CLASS_NUMBER)
            imeOptions=android.view.inputmethod.EditorInfo.IME_ACTION_DONE
            filters=arrayOf(android.text.InputFilter.LengthFilter(4))
            gravity=Gravity.CENTER
            setTextColor(Color.TRANSPARENT)
            background=null
            isCursorVisible=false
            contentDescription="Call code"
            layoutDirection=View.LAYOUT_DIRECTION_LTR
        }
        fun display(){
            val digits=input.text.toString()
            for(i in 0..3){
                val cell=cells.getChildAt(i) as TextView
                val entered=i<digits.length
                cell.text=if(entered)digits[i].digitToInt().toString() else "·"
                cell.setTextColor(if(entered)ink else steel)
                cell.background=shape(if(entered)surface else night,15,if(i==digits.length)accent else edge)
            }
        }
        input.addTextChangedListener(object:android.text.TextWatcher{
            override fun afterTextChanged(v:android.text.Editable?){display()}
            override fun beforeTextChanged(v:CharSequence?,a:Int,b:Int,c:Int){}
            override fun onTextChanged(v:CharSequence?,a:Int,b:Int,c:Int){}
        })
        display()
        stack.addView(input,FrameLayout.LayoutParams(-1,-1))
        content.put(stack,-1,66)
        content.put(Space(this),-1,20)
        fun submit(){
            val code=input.text.mapNotNull{it.digitToIntOrNull()}.joinToString("")
            if(code.length!=4){note.text="All four digits are required";note.setTextColor(accent);return}
            panel?.dismiss()
            pendingCode=code
            startCall()
        }
        input.setOnEditorActionListener { _,action,event->
            if(action==android.view.inputmethod.EditorInfo.IME_ACTION_DONE ||
                (event?.keyCode==KeyEvent.KEYCODE_ENTER && event.action==KeyEvent.ACTION_DOWN)){
                submit();true
            }else false
        }
        content.put(button(R.drawable.ic_keypad,"Join call",blue,wide=true){submit()},-1,56)
        sheet(content).window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE or WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE)
        input.requestFocus()
        input.postDelayed({if(input.isAttachedToWindow)getSystemService(android.view.inputmethod.InputMethodManager::class.java).showSoftInput(input,0)},180)
    }
    private val clock=object:Runnable{
        override fun run(){render();handler.postDelayed(this,1000)}
    }
    override fun onResume(){
        super.onResume()
        layoutKey=""
        volumeControlStream=android.media.AudioManager.STREAM_VOICE_CALL
        app.update={render()}
        clock.run()
    }
    override fun onPause(){handler.removeCallbacks(clock);app.update=null;super.onPause()}
    override fun onStop(){
        endTest()
        panel?.dismiss()
        VoiceService.current?.camera?.stop()
        clearScreens()
        super.onStop()
    }
    private fun startCall(){
        if(requestingPermission||app.state.room.isNotEmpty()||test!=null)return
        if(!permission(RECORD_AUDIO)){
            requestingPermission=true
            requestPermissions(arrayOf(RECORD_AUDIO),1)
            return
        }
        startForegroundService(Intent(this,VoiceService::class.java).setAction("start").putExtra("code",pendingCode))
        pendingCode=null
    }
    override fun onRequestPermissionsResult(code:Int,permissions:Array<out String>,results:IntArray){
        super.onRequestPermissionsResult(code,permissions,results)
        if(code==1||code==2)requestingPermission=false
        if(code==5&&requestingTest)beginTest()
        if(code==4&&pendingCamera!=null&&pendingCamera===camera){
            if(permission(CAMERA))camera?.start()
            else Toast.makeText(this,"Camera permission denied. Voice is still on.",Toast.LENGTH_SHORT).show()
            pendingCamera=null
        }
        if(code==1){
            if(permission(RECORD_AUDIO))startCall()
            else Toast.makeText(this,"Allow microphone access in Settings to call.",Toast.LENGTH_LONG).show()
        }
    }
    private fun render(){
        val s=app.state
        val self=test
        val testing=self!=null
        val live=testing||s.phase=="connecting"||s.phase=="live"
        val muted=self?.muted?:s.muted
        val elapsed=(SystemClock.elapsedRealtime()-s.since)/1000
        val label=when(s.phase){
            "waiting" -> {
                val left=((s.deadline-SystemClock.elapsedRealtime()+999)/1000).coerceAtLeast(0)
                s.code to String.format(Locale.US,"Share this code with one friend.\nExpires in %02d:%02d",left/60,left%60)
            }
            "starting" -> "Mic check" to "Starting your call…"
            "connecting" -> (if(s.since>0)"Reconnecting…" else "Connecting…") to "Checking the audio route…"
            "live" -> String.format(Locale.US,"%02d:%02d",elapsed/60,elapsed%60) to when{
                s.held -> "On hold"
                s.mine.optInt("outputGap")==1 -> "Restoring audio output…"
                s.mine.optInt("stalled")==1 -> "Restoring incoming audio…"
                s.muted -> "Muted · Tap the mic to speak"
                s.other.optInt("mic",1)==0 -> "Friend muted"
                else -> "Connected"
            }
            "ended" -> (if(s.issue.isEmpty())"Call ended" else "Call failed") to ""
            else -> "Private calls" to "One friend. One four-digit code."

        }
        title.text=if(testing)"Test call" else label.first
        info.text=if(self!=null){if(muted)"Microphone muted" else self.status} else s.issue.ifEmpty{label.second}
        if(live&&!testing)refreshPanel?.invoke(s) else if(refreshPanel!=null)panel?.dismiss()
        val enabled=VoiceService.current?.loud?:getSystemService(android.media.AudioManager::class.java).loud()
        val mine=live&&camera?.enabled==true
        val theirs=live&&!testing&&s.remoteVideo
        val front=camera?.front
        val key="${s.phase}:$enabled:$muted:${s.code}:$mine:$theirs:$front:$testing"
        if(layoutKey==key)return
        layoutKey=key
        val cfg=resources.configuration
        statsButton.visibility=if(live&&!testing)View.VISIBLE else View.GONE
        brand.text=if(testing)"Hey · Test" else "Hey"
        brand.textSize=if(testing)21f else 25f
        footer.text=if(testing)"Private · On this device" else "End-to-end encrypted"
        val showing=mine||theirs
        val height=cfg.screenHeightDp
        val waiting=s.phase=="waiting"&&!testing
        val active=s.room.isNotEmpty()||testing
        val heightArt=min(if(active)260 else 324,(height*(if(active).30f else .345f)).toInt())
        stage.layoutParams=LinearLayout.LayoutParams(-1,dp(heightArt))
        stage.visibility=if(showing)View.GONE else View.VISIBLE
        accents.live=live
        accents.waiting=waiting||s.phase=="connecting"
        accents.quiet=muted
        accents.invalidate()
        eyebrow.text=when{
            waiting -> "YOUR CALL CODE"
            testing -> "DEVICE CHECK"
            s.phase=="live" -> if(showing)"VIDEO CALL" else "VOICE CALL"
            s.phase=="connecting" -> "CONNECTING"
            s.phase=="ended" -> "SESSION"
            else -> ""
        }
        eyebrow.visibility=if(eyebrow.text.isEmpty()||showing||s.phase=="connecting"||s.phase=="ended")View.GONE else View.VISIBLE
        digits.visibility=if(waiting)View.VISIBLE else View.GONE
        title.visibility=if(waiting)View.GONE else View.VISIBLE
        if(waiting)for(i in 0..3){
            (digits.getChildAt(i) as TextView).apply{
                text=s.code.getOrNull(i)?.toString()
                background=blend(0xff173566.toInt(),0xff0a1934.toInt(),16,0xff2b5388.toInt())
            }
        }
        topSpace.layoutParams=LinearLayout.LayoutParams(-1,dp(12),if(showing)0f else 1f)
        bottomSpace.layoutParams=LinearLayout.LayoutParams(-1,dp(18),if(showing)0f else 1f)
        screens.layoutParams=LinearLayout.LayoutParams(-1,dp(155),1f)
        video(mine,theirs)
        title.textSize=if(showing)25f else if(live)38f else min(39f,cfg.screenWidthDp*.106f)
        title.setPadding(0,dp(if(showing)10 else 4),0,dp(4))
        info.setPadding(0,dp(if(waiting)10 else 0),0,0)
        info.textSize=if(live||waiting)14f else 16f
        nav.background=null
        nav.setPadding(0,0,0,0)
        nav.removeAllViews()
        nav.orientation=if(active)LinearLayout.HORIZONTAL else LinearLayout.VERTICAL
        if(!active){
            nav.put(button(R.drawable.ic_phone,"Create call",blue,wide=true){pendingCode=null;startCall()},-1,58)
            nav.put(Space(this),-1,10)
            nav.put(button(R.drawable.ic_keypad,"Join call",surface,wide=true){joinDialog()},-1,58)
        }else{
            val size=min(62,(cfg.screenWidthDp-60)/4)
            val gap=((min(cfg.screenWidthDp-36,456)-4*size)/3).coerceIn(4,22)
            if(s.phase=="waiting"){
                val code=s.code
                nav.put(button(R.drawable.ic_copy,"Copy code"){
                    getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("Hey call code",code))
                    Toast.makeText(this,"Code copied",Toast.LENGTH_SHORT).show()
                },size,size)
                nav.put(button(R.drawable.ic_share,"Share code",blue){
                    startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT,code),"Share code"))
                },size,size,0f,gap)
            }
            if(live)nav.put(button(R.drawable.ic_speaker,if(enabled)"Use earpiece" else "Use speaker",if(enabled)blue else surface){
                VoiceService.current?.route()?:changeRoute();handler.postDelayed({render()},300)
            },size,size)
            nav.put(button(if(muted)R.drawable.ic_muted else R.drawable.ic_mic,if(muted)"Unmute" else "Mute",if(muted)blue else surface){
                if(self!=null){self.muted=!self.muted;render()} else VoiceService.current?.command("toggle")
            },size,size,0f,if(nav.childCount>0)gap else 0)
            if(live)nav.put(button(R.drawable.ic_video,if(mine)"Stop video" else "Start video",if(mine)blue else surface){
                toggleCamera()
            },size,size,0f,gap)
            nav.put(button(R.drawable.ic_end,"End call",navy){if(testing)endTest() else VoiceService.current?.command("end")},size,size,0f,gap)
        }
    }
    private fun showStats(){
        val content=box()
        heading(content,"Connection")
        content.put(text("ROUND-TRIP TIME",11,true,accent).apply{letterSpacing=.14f},-1,36)
        val cards=box(true)
        val labels=mutableListOf<TextView>()
        val pings=mutableListOf<TextView>()
        for(i in 0..1){
            val card=box().apply{background=blend(if(i==0)0xff174084.toInt() else surface,navy,16,edge);setPadding(dp(6),dp(12),dp(6),dp(12))}
            card.put(text(if(i==0)"You" else "Friend",14,true))
            val ping=text("",23,true)
            pings.add(ping);card.put(ping,-1,36)
            val label=text("",13,false,accent)
            labels.add(label);card.put(label)
            cards.put(card,0,-2,1f,if(i==0)0 else 10)
        }
        content.put(cards)
        content.put(Space(this),-1,12)
        val fields=listOf(Triple("Host ping","ping","ms"),Triple("Sending","up","kbps"),Triple("Receiving","down","kbps"),Triple("Packet loss","loss","%"),Triple("Jitter","jitter","ms"),
            Triple("Buffered","buffer","ms"),Triple("Concealed","concealed","%"))
        val cells=fields.map{ (name,_,_)->
            val row=box(true)
            row.put(text(name,13,false,dim).apply{gravity=Gravity.START or Gravity.CENTER_VERTICAL},0,42,1.3f)
            val values=List(2){text("—",13,true).also{row.put(it,0,42,1f)}}
            content.put(row)
            content.put(View(this).apply{setBackgroundColor(edge)},-1,1)
            values
        }
        val hint=text("",13,false,dim).apply{setPadding(0,dp(14),0,0)}
        content.put(hint)
        refreshPanel={ s->
            listOf(s.mine,s.other).forEachIndexed{i,d->
                val ms=d.optInt("rtt",-1)
                pings[i].text=if(ms<0)"—" else "$ms ms"
                labels[i].text=when{
                    ms<0 -> "Waiting…"
                    d.optDouble("loss")>=3 -> "Audio loss"
                    ms>=300 -> "High delay"
                    ms>=150 -> "Fair"
                    else -> "Good"
                }
                fields.forEachIndexed{j,(_,key,unit)->
                    cells[j][i].text=if(d.has(key))d.optString(key)+" "+unit else "—"
                }
            }
            fun mic(d:org.json.JSONObject)=when{
                d.optInt("mic",-1)==0 -> "Muted"
                !d.has("capture") -> "—"
                d.optInt("capture")==1 -> "Active"
                else -> "Paused"
            }
            hint.text=when{
                s.mine.optInt("outputGap")==1 -> "Restoring audio output…"
                s.mine.optBoolean("limited") && camera?.enabled==true -> "Video reduced to protect audio"
                s.mine.optInt("stalled")==1 -> "Restoring incoming audio…"
                s.other.optInt("stalled")==1 -> "Friend is missing audio"
                else -> "Mic · You: ${mic(s.mine)} / Friend: ${mic(s.other)}"

            }
        }
        refreshPanel?.invoke(app.state)
        sheet(content)
    }
}
