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
import com.caverock.androidsvg.SVG
import java.util.Locale
import kotlin.math.*

class MainActivity: Activity() {
    private val app get()=application as Hey
    private var pendingCode:String?=null
    private var requestingPermission=false
    private val density get()=resources.displayMetrics.density
    private fun dp(value:Int)=(value*density).roundToInt()
    private lateinit var root:LinearLayout
    private lateinit var art:FrameLayout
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
    private val cream=0xfffaf8ff.toInt()
    private val dim=0xff696779.toInt()
    private val ink=0xff211f30.toInt()
    private val paper=Color.WHITE
    private val lilac=0xffd8cdff.toInt()
    private val yellow=0xffffdd82.toInt()
    private val red=0xffff594b.toInt()
    private fun shape(fill:Int,r:Int=60,border:Int=0)=GradientDrawable().apply {
        setColor(fill);cornerRadius=dp(r).toFloat()
        if(border!=0)setStroke(dp(2),border)
    }
    private fun button(icon:Int,label:String,fill:Int=paper,header:Boolean=false,wide:Boolean=false,action:()->Unit):View {
        val b=box(true)
        val fg=if(fill==ink||fill==red)Color.WHITE else ink
        b.contentDescription=label
        b.background=RippleDrawable(android.content.res.ColorStateList.valueOf(0x291e153b),shape(fill),null)
        val size=if(header)21 else 24
        b.put(ImageView(this).apply{setImageResource(icon);setColorFilter(fg)},size,size)
        if(wide)b.put(text(label,18,true,fg),-2,-2,0f,10)
        b.setOnClickListener{action()}
        b.isFocusable=true
        b.elevation=if(wide)dp(5).toFloat() else 0f
        return b
    }
    private fun askTest(){
        if(app.state.room.isNotEmpty()||test!=null)return
        AlertDialog.Builder(this).setTitle("Test call").setMessage("Check your camera and hear your voice in 3-second clips. Nothing leaves this phone. Headphones recommended.")
            .setNegativeButton("Cancel",null).setPositiveButton("Start test"){_,_->
                requestingTest=true
                val missing=listOf(RECORD_AUDIO,CAMERA).filterNot{permission(it)}
                if(missing.isEmpty())beginTest() else requestPermissions(missing.toTypedArray(),5)
            }.show()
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
                    background=shape(paper,20);clipToOutline=true;elevation=dp(4).toFloat()
                }
                tile.background=null
                val clip=FrameLayout(this).apply{background=shape(ink,18);clipToOutline=true}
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
        val shade=View(this).apply{background=GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,intArrayOf(0,0x990e0b1c.toInt()))}
        screens.addView(shade,FrameLayout.LayoutParams(-1,dp(88),Gravity.BOTTOM))
        val caption=if(test!=null)"Local preview" else if(theirs)"Friend" else "You"
        screens.addView(text(caption,16,true,paper),FrameLayout.LayoutParams(-2,-2,Gravity.START or Gravity.BOTTOM).apply{marginStart=dp(20);bottomMargin=dp(20)})
        if(mine)screens.addView(button(R.drawable.ic_flip,"Switch camera",paper,true){camera?.flip()},
            FrameLayout.LayoutParams(dp(44),dp(44),Gravity.END or Gravity.BOTTOM).apply{marginEnd=dp(14);bottomMargin=dp(12)})
        screens.alpha=0f;screens.animate().alpha(1f).setDuration(200).start()
    }
    private fun permission(p:String)=checkSelfPermission(p)==PackageManager.PERMISSION_GRANTED
    override fun onCreate(savedInstanceState:Bundle?){
        super.onCreate(savedInstanceState)
        window.statusBarColor=cream;window.navigationBarColor=cream
        window.decorView.systemUiVisibility=View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
        val scroll=ScrollView(this).apply{
            isFillViewport=true
            background=GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,intArrayOf(cream,0xffeeeaff.toInt(),cream))
            setOnApplyWindowInsetsListener { v,insets ->
                v.setPadding(0,insets.systemWindowInsetTop,0,insets.systemWindowInsetBottom)
                insets
            }
        }
        root=box()
        val margin=dp(max(16,(resources.configuration.screenWidthDp-460)/2))
        root.setPadding(margin,dp(14),margin,dp(20))
        scroll.addView(root,FrameLayout.LayoutParams(-1,-2))
        setContentView(scroll)
        val head=box(true)
        head.put(ImageView(this).apply{
            setImageResource(R.drawable.logo)
            contentDescription="Hey"
            setOnLongClickListener { askTest();true }
        },44,44)
        brand=text("Hey",27,true).apply{gravity=Gravity.START or Gravity.CENTER_VERTICAL;letterSpacing=-.045f}
        head.put(brand,0,-2,1f,8)
        statsButton=button(R.drawable.ic_stats,"Call quality",paper,true){showStats()}
        head.put(statsButton,44,44)
        head.put(button(R.drawable.ic_help,"Help",paper,true){
            AlertDialog.Builder(this).setTitle("Quick guide").setMessage("Create a call and give the four-digit code to one friend. The code works once and expires in 10 minutes. To join, tap Join call and enter the code. Both microphones start muted. Tap the microphone to speak. Tap the speaker to change output. Your camera starts off. Tap the camera to send video. Drag your preview to move it. Tap the signal bars to see call quality. Leaving the app turns your camera off. Use the call notification to mute or hang up.").setPositiveButton("Got it",null).show()
        },44,44,0f,7)
        root.put(head)
        topSpace=Space(this);root.put(topSpace,-1,12,1f)
        art=FrameLayout(this)
        listOf(R.raw.leftbolt,R.raw.mobile,R.raw.sparks).forEachIndexed { index,id ->
            val image=object:View(this){
                val svg=SVG.getFromResource(resources,id)
                override fun onDraw(canvas:Canvas){
                    svg.renderToCanvas(canvas,RectF(0f,0f,width.toFloat(),height.toFloat()))
                }
            }
            art.addView(image)
            if(index<2) image.startAnimation(android.view.animation.TranslateAnimation(0f,0f,0f,-8*density).apply{
                duration=if(index==0)2000L else 1500L
                repeatMode=android.view.animation.Animation.REVERSE
                repeatCount=android.view.animation.Animation.INFINITE
            })
        }
        stage=FrameLayout(this)
        stage.addView(art)
        accents=CallArt(this)
        stage.addView(accents)
        root.put(stage)
        screens=FrameLayout(this).apply{visibility=View.GONE;background=shape(ink,30);clipToOutline=true}
        root.put(screens,-1,(resources.configuration.screenHeightDp*0.32f).toInt().coerceIn(150,320))

        title=text("",46,true).apply{letterSpacing=-.055f;typeface=Typeface.create("sans-serif-black",Typeface.NORMAL)}
        root.put(title)
        info=text("",17,false,dim).apply{setLineSpacing(0f,1.15f)}
        root.put(info)
        bottomSpace=Space(this);root.put(bottomSpace,-1,24,1f)
        nav=box(true);root.put(nav)
        foot=box(true)
        foot.setPadding(0,dp(18),0,0)
        foot.put(ImageView(this).apply{setImageResource(R.drawable.ic_lock)},15,15)
        footer=text("End-to-end encrypted",13,false,dim);foot.put(footer,-2,-2,0f,6)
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
    private fun joinDialog(){
        val dialog=Dialog(this)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        val content=box().apply{
            setPadding(dp(20),dp(26),dp(20),dp(18))
            background=shape(cream,28)
        }
        content.put(text("Join call",26,true))
        content.put(text("Enter the four-digit call code",15,false,dim),-1,42)
        val input=EditText(this).apply{
            inputType=android.text.InputType.TYPE_CLASS_NUMBER
            imeOptions=android.view.inputmethod.EditorInfo.IME_ACTION_DONE
            filters=arrayOf(android.text.InputFilter.LengthFilter(4))
            gravity=Gravity.CENTER
            textSize=34f
            typeface=Typeface.MONOSPACE
            letterSpacing=.24f
            hint="0000"
            setTextColor(ink)
            setHintTextColor(0x44342f47)
            background=shape(paper,18)
            contentDescription="Call code"
            layoutDirection=View.LAYOUT_DIRECTION_LTR
            setSingleLine()
        }
        content.put(input,-1,76)
        content.put(Space(this),-1,16)
        fun submit(){
            val code=input.text.mapNotNull{it.digitToIntOrNull()}.joinToString("")
            if(code.length!=4){input.error="Enter four digits";return}
            dialog.dismiss()
            pendingCode=code
            startCall()
        }
        input.setOnEditorActionListener { _,action,event->
            if(action==android.view.inputmethod.EditorInfo.IME_ACTION_DONE ||
                (event?.keyCode==KeyEvent.KEYCODE_ENTER && event.action==KeyEvent.ACTION_DOWN)){
                submit();true
            }else false
        }
        content.put(button(R.drawable.ic_phone,"Join call",ink,wide=true){submit()},-1,58)
        content.put(text("Cancel",15,true,dim).apply{setOnClickListener{dialog.dismiss()}},-1,48)
        dialog.setContentView(content)
        dialog.window?.apply{
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE or WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        }
        dialog.show()
        dialog.window?.setLayout(min(resources.displayMetrics.widthPixels-dp(32),dp(420)),-2)
        input.requestFocus()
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
                s.muted -> "Muted · Tap the mic to speak"
                s.other.optInt("mic",1)==0 -> "Friend muted"
                else -> "Connected"
            }
            "ended" -> (if(s.issue.isEmpty())"Call ended" else "Call failed") to ""
            else -> "Just us two." to "Create a code or enter one to talk."

        }
        title.text=if(testing)"Test call" else label.first
        info.text=if(self!=null){if(muted)"Microphone muted" else self.status} else s.issue.ifEmpty{label.second}
        if(!live||testing)panel?.dismiss() else refreshPanel?.invoke(s)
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
        brand.textSize=if(testing)21f else 27f
        footer.text=if(testing)"Private · On this device" else "End-to-end encrypted"
        val showing=mine||theirs
        val height=cfg.screenHeightDp
        val width=if(live)min(205,height*29/100) else minOf(385,cfg.screenWidthDp-52,height*47/100)
        art.layoutParams=FrameLayout.LayoutParams(dp(width),dp(width*254/360),Gravity.CENTER)
        stage.layoutParams=LinearLayout.LayoutParams(-1,dp(if(live)width*254/360+32 else width*254/360+14))
        stage.visibility=if(showing)View.GONE else View.VISIBLE
        accents.visibility=if(live)View.VISIBLE else View.GONE
        accents.quiet=muted
        topSpace.layoutParams=LinearLayout.LayoutParams(-1,dp(12),if(showing)0f else 1f)
        bottomSpace.layoutParams=LinearLayout.LayoutParams(-1,dp(18),if(showing)0f else 1f)
        screens.layoutParams=LinearLayout.LayoutParams(-1,dp(155),1f)
        video(mine,theirs)
        title.letterSpacing=if(s.phase=="waiting"&&!testing).14f else -.055f
        title.textSize=if(showing)26f else if(live)40f else min(48f,cfg.screenWidthDp*.12f)
        title.setPadding(0,dp(if(showing)10 else 20),0,dp(if(showing)1 else 7))
        info.textSize=if(live)15f else 17f
        val active=s.room.isNotEmpty()||testing
        nav.background=if(active)shape(ink,44) else null
        val pad=if(active)dp(8) else 0
        nav.setPadding(pad,pad,pad,pad)
        nav.removeAllViews()
        nav.orientation=if(active)LinearLayout.HORIZONTAL else LinearLayout.VERTICAL
        if(!active){
            nav.put(button(R.drawable.ic_phone,"Create call",ink,wide=true){pendingCode=null;startCall()},-1,58)
            nav.put(Space(this),-1,10)
            nav.put(button(R.drawable.ic_keypad,"Join call",lilac,wide=true){joinDialog()},-1,58)
        }else{
            val gap=((min(cfg.screenWidthDp-32,460)-16-4*54)/5).coerceIn(5,24)
            val size=if(cfg.screenWidthDp<320)46 else 54
            if(s.phase=="waiting"){
                val code=s.code
                nav.put(button(R.drawable.ic_copy,"Copy code"){
                    getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("Hey call code",code))
                    Toast.makeText(this,"Code copied",Toast.LENGTH_SHORT).show()
                },size,size)
                nav.put(button(R.drawable.ic_share,"Share code",lilac){
                    startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT,code),"Share code"))
                },size,size,0f,gap)
            }
            if(live)nav.put(button(R.drawable.ic_speaker,if(enabled)"Use earpiece" else "Use speaker",if(enabled)yellow else paper){
                VoiceService.current?.route()?:changeRoute();handler.postDelayed({render()},300)
            },size,size)
            nav.put(button(if(muted)R.drawable.ic_muted else R.drawable.ic_mic,if(muted)"Unmute" else "Mute",if(muted)yellow else paper){
                if(self!=null){self.muted=!self.muted;render()} else VoiceService.current?.command("toggle")
            },size,size,0f,if(nav.childCount>0)gap else 0)
            if(live)nav.put(button(R.drawable.ic_video,if(mine)"Stop video" else "Start video",if(mine)lilac else paper){
                toggleCamera()
            },size,size,0f,gap)
            nav.put(button(R.drawable.ic_end,"End call",red){if(testing)endTest() else VoiceService.current?.command("end")},size,size,0f,gap)
        }
    }
    private fun showStats(){
        val dialog=Dialog(this)
        panel=dialog
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        val content=box().apply{
            setPadding(dp(20),dp(14),dp(20),dp(30))
            background=shape(cream,28)
        }
        content.put(View(this).apply{background=shape(0xffcfccdb.toInt())},36,4)
        val heading=box(true)
        heading.put(text("Call quality",23,true).apply{gravity=Gravity.START or Gravity.CENTER_VERTICAL},0,60,1f)
        heading.put(text("Done",15,true,0xff5d43be.toInt()).apply{setOnClickListener{dialog.dismiss()}},56,48)
        content.put(heading)
        val cards=box(true)
        val labels=mutableListOf<TextView>()
        val pings=mutableListOf<TextView>()
        for(i in 0..1){
            val card=box().apply{background=shape(if(i==0)lilac else yellow,20);setPadding(dp(6),dp(12),dp(6),dp(12))}
            card.put(text(if(i==0)"You" else "Friend",14,true))
            val ping=text("",23,true)
            pings.add(ping);card.put(ping,-1,36)
            val label=text("",13,false)
            labels.add(label);card.put(label)
            cards.put(card,0,-2,1f,if(i==0)0 else 10)
        }
        content.put(cards)
        content.put(Space(this),-1,12)
        val fields=listOf(Triple("Host ping","ping","ms"),Triple("Sending","up","kbps"),Triple("Receiving","down","kbps"),Triple("Packet loss","loss","%"))
        val cells=fields.map{ (name,_,_)->
            val row=box(true)
            row.put(text(name,13,false,dim).apply{gravity=Gravity.START or Gravity.CENTER_VERTICAL},0,42,1.3f)
            val values=List(2){text("—",13,true).also{row.put(it,0,42,1f)}}
            content.put(row)
            content.put(View(this).apply{setBackgroundColor(0x14171037)},-1,1)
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
            hint.text="Live call ping and audio traffic"
        }
        refreshPanel?.invoke(app.state)
        dialog.setContentView(ScrollView(this).apply{addView(content)})
        dialog.setOnDismissListener{panel=null;refreshPanel=null}
        dialog.window?.apply{
            setGravity(Gravity.BOTTOM)
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            setDimAmount(.42f)
        }
        dialog.show()
        dialog.window?.setLayout(min(resources.displayMetrics.widthPixels-dp(16),dp(460)),-2)
    }
}
