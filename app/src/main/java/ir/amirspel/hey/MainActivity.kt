package ir.amirspel.hey

import android.Manifest.permission.*
import android.app.*
import android.content.*
import android.content.pm.PackageManager
import android.graphics.*
import android.graphics.drawable.*
import android.net.Uri
import android.os.*
import org.webrtc.SurfaceViewRenderer
import android.view.*
import android.widget.*
import com.caverock.androidsvg.SVG
import java.util.Locale
import kotlin.math.*

class MainActivity: Activity() {
    private val app get()=application as Hey
    private var invite:String?=null
    private val density get()=resources.displayMetrics.density
    private fun dp(value:Int)=(value*density).roundToInt()
    private val ink=0xff1b1917.toInt()
    private val cream=0xfffff9ed.toInt()
    private val paper=0xfffffdf7.toInt()
    private val red=0xffff643e.toInt()
    private val lilac=0xffbba4ff.toInt()
    private val yellow=0xffffdf65.toInt()
    private val dim=0xff605950.toInt()
    private lateinit var root:LinearLayout
    private lateinit var art:FrameLayout
    private lateinit var title:TextView
    private lateinit var info:TextView
    private lateinit var nav:LinearLayout
    private lateinit var table:LinearLayout
    private lateinit var accents:CallArt
    private lateinit var stage:FrameLayout
    private lateinit var screens:FrameLayout
    private var local:SurfaceViewRenderer?=null
    private var remote:SurfaceViewRenderer?=null
    private var permissionRoom:String?=null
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
    private fun shape(fill:Int,r:Int=60)=GradientDrawable().apply {
        setColor(fill);setStroke(dp(2),ink);cornerRadius=dp(r).toFloat()
    }
    private fun button(icon:Int,label:String,fill:Int=paper,header:Boolean=false,wide:Boolean=false,action:()->Unit):View {
        val b=box(true)
        b.contentDescription=label
        b.background=shape(fill)
        b.put(ImageView(this).apply{setImageResource(icon)},if(header)21 else 25,if(header)21 else 25)
        if(wide)b.put(text(label,19,true),-2,-2,0f,12)
        b.setOnClickListener{action()}
        b.isFocusable=true
        if(header)return b
        return FrameLayout(this).apply{
            background=shape(ink)
            addView(b,FrameLayout.LayoutParams(-1,-1).apply{bottomMargin=dp(4)})
        }
    }
    private fun permission(p:String)=checkSelfPermission(p)==PackageManager.PERMISSION_GRANTED
    private fun toggleCamera(){
        val cam=VoiceService.current?.camera?:return
        if(cam.enabled)cam.stop()
        else if(permission(CAMERA))cam.start()
        else {
            permissionRoom=app.state.room
            requestPermissions(arrayOf(CAMERA),4)
        }
    }
    private fun clearScreens(){
        app.local.attach(null);app.remote.attach(null)
        local?.release();remote?.release()
        local=null;remote=null
        screens.removeAllViews()
    }
    private fun video(mine:Boolean,theirs:Boolean){
        screens.visibility=if(mine||theirs)View.VISIBLE else View.GONE
        if(!mine&&!theirs){clearScreens();return}
        fun surface()=SurfaceViewRenderer(this).apply{
            init(app.egl.eglBaseContext,null)
            setScalingType(org.webrtc.RendererCommon.ScalingType.SCALE_ASPECT_FIT)
        }
        if(remote==null){
            remote=surface()
            screens.addView(remote,FrameLayout.LayoutParams(-1,-1))
            local=surface().apply{setZOrderMediaOverlay(true)}
            screens.addView(local)
            val flip=button(R.drawable.ic_flip,"Switch camera",paper,true){VoiceService.current?.camera?.flip()}
            screens.addView(flip,FrameLayout.LayoutParams(dp(42),dp(42),Gravity.START or Gravity.BOTTOM))
        }
        remote?.visibility=if(theirs)View.VISIBLE else View.GONE
        local?.visibility=if(mine)View.VISIBLE else View.GONE
        local?.layoutParams=if(theirs)FrameLayout.LayoutParams(dp(80),dp(108),Gravity.END or Gravity.TOP) else FrameLayout.LayoutParams(-1,-1)
        local?.setMirror(VoiceService.current?.camera?.front==true)
        screens.getChildAt(2).visibility=if(mine)View.VISIBLE else View.GONE
        app.local.attach(if(mine)local else null)
        app.remote.attach(if(theirs)remote else null)
    }
    override fun onCreate(savedInstanceState:Bundle?){
        super.onCreate(savedInstanceState)
        window.statusBarColor=cream;window.navigationBarColor=cream
        window.decorView.systemUiVisibility=View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
        val tile=Bitmap.createBitmap(dp(18),dp(18),Bitmap.Config.ARGB_8888)
        tile.eraseColor(cream)
        Canvas(tile).drawCircle(dp(9).toFloat(),dp(9).toFloat(),density*.8f,Paint(1).apply{color=0x19523c1e})
        val scroll=ScrollView(this).apply{
            isFillViewport=true
            background=BitmapDrawable(resources,tile).apply{setTileModeXY(Shader.TileMode.REPEAT,Shader.TileMode.REPEAT)}
            setOnApplyWindowInsetsListener { v,insets ->
                v.setPadding(0,insets.systemWindowInsetTop,0,insets.systemWindowInsetBottom)
                insets
            }
        }
        root=box()
        val margin=dp(max(24,(resources.configuration.screenWidthDp-432)/2))
        root.setPadding(margin,dp(24),margin,dp(26))
        scroll.addView(root,FrameLayout.LayoutParams(-1,-2))
        setContentView(scroll)
        val head=box(true)
        head.put(ImageView(this).apply{setImageResource(R.drawable.logo)},38,38)
        head.put(text("Hey",26,true).apply{gravity=Gravity.START or Gravity.CENTER_VERTICAL;letterSpacing=-.055f},0,-2,1f,7)

        head.put(button(R.drawable.ic_help,"Help",cream,true){
            AlertDialog.Builder(this).setTitle("Quick guide").setMessage("Start a call and allow microphone access. Share the link privately. Only the first friend to join can enter.\n\nOpen an invite in Hey or share the link to Hey from your messaging app. Tap the speaker to change output. Tap the camera to send video. Leaving the app turns your camera off. Use the call notification to mute or hang up.").setPositiveButton("Got it",null).show()
        },44,44,0f,7)
        root.put(head)
        root.put(Space(this),-1,12,1f)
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
        screens=FrameLayout(this).apply{visibility=View.GONE;setBackgroundColor(ink)}
        root.put(screens,-1,(resources.configuration.screenHeightDp*0.32f).toInt().coerceIn(150,320))
        table=box(true);root.put(table);setupMetrics()
        title=text("",46,true).apply{letterSpacing=-.055f;typeface=Typeface.create("sans-serif-black",Typeface.NORMAL)}
        root.put(title)
        info=text("",17,false,dim).apply{setLineSpacing(0f,1.15f)}
        root.put(info)
        root.put(Space(this),-1,24,1f)
        nav=box(true);root.put(nav)
        val foot=box(true)
        foot.setPadding(0,dp(24),0,0)
        foot.put(ImageView(this).apply{setImageResource(R.drawable.ic_lock)},15,15)
        foot.put(text("End-to-end encrypted",13,false,dim),-2,-2,0f,6)
        root.put(foot)
        receive(intent)
        if(Build.VERSION.SDK_INT>=33&&!permission(POST_NOTIFICATIONS)&&!getPreferences(0).getBoolean("askedAtLaunch",false)){
            getPreferences(0).edit().putBoolean("askedAtLaunch",true).apply()
            requestPermissions(arrayOf(POST_NOTIFICATIONS),2)
        }
    }
    private fun receive(i:Intent){
        if(app.state.room.isNotEmpty())return
        val value=if(i.action==Intent.ACTION_SEND)i.getStringExtra(Intent.EXTRA_TEXT) else i.dataString
        val link=Regex(Regex.escape(BASE)+"#([a-f0-9]{48})(?![a-f0-9])").find(value.orEmpty())
        invite=link?.groupValues?.get(1)
        if(invite!=null)app.state=State()
        intent=Intent(this,MainActivity::class.java)
        render()
    }
    override fun onNewIntent(i:Intent){super.onNewIntent(i);receive(i)}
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
        VoiceService.current?.camera?.stop()
        clearScreens()
        super.onStop()
    }
    private fun startCall(){
        if(!permission(RECORD_AUDIO)){
            requestPermissions(arrayOf(RECORD_AUDIO),1)
            return
        }
        startForegroundService(Intent(this,VoiceService::class.java).setAction("start").putExtra("invite",invite))
        invite=null
    }
    override fun onRequestPermissionsResult(code:Int,permissions:Array<out String>,results:IntArray){
        super.onRequestPermissionsResult(code,permissions,results)
        if(code==4&&permissionRoom==app.state.room){
            if(permission(CAMERA))VoiceService.current?.camera?.start()
            else Toast.makeText(this,"Camera permission denied. Voice is still on.",Toast.LENGTH_SHORT).show()
            permissionRoom=null
        }
        if(code==1){
            if(permission(RECORD_AUDIO))startCall()
            else Toast.makeText(this,"Allow microphone access in Settings to call.",Toast.LENGTH_LONG).show()
        }
    }
    private fun render(){
        val s=app.state
        val live=s.phase=="connecting"||s.phase=="live"
        val elapsed=(SystemClock.elapsedRealtime()-s.since)/1000
        val label=when(s.phase){
            "waiting" -> "You’re ready." to "Share your link with a friend."
            "starting" -> "Mic check" to "Starting your call…"
            "connecting" -> (if(s.since>0)"Reconnecting…" else "Connecting…") to "Checking the audio route…"
            "live" -> String.format(Locale.US,"%02d:%02d",elapsed/60,elapsed%60) to when{
                s.muted -> "You’re muted"
                s.other.optInt("mic",1)==0 -> "Friend muted"
                else -> "Connected"
            }
            "ended" -> (if(s.issue.isEmpty())"Call ended" else "Call failed") to ""
            else -> if(invite!=null)"You’re invited." to "Join a private voice call." else "Just us two." to "Start a private voice call and share\nthe link with a friend."
        }
        title.text=label.first;info.text=s.issue.ifEmpty{label.second}
        if(live)metrics(s)
        val svc=VoiceService.current
        val enabled=svc?.speaker==true
        val mine=live&&svc?.camera?.enabled==true
        val theirs=live&&s.remoteVideo
        val front=svc?.camera?.front
        val key="${s.phase}:$enabled:${s.muted}:$invite:$mine:$theirs:$front"
        if(layoutKey==key)return
        layoutKey=key
        val cfg=resources.configuration
        video(mine,theirs)
        val width=if(live)min(184,cfg.screenHeightDp*24/100) else minOf(432,cfg.screenWidthDp-48,cfg.screenHeightDp/2)
        art.layoutParams=FrameLayout.LayoutParams(dp(width),dp(width*254/360),Gravity.CENTER)
        stage.layoutParams=LinearLayout.LayoutParams(-1,dp(if(live)width*254/360+16 else width*254/360))
        stage.visibility=if(mine||theirs)View.GONE else View.VISIBLE
        accents.visibility=if(live)View.VISIBLE else View.GONE
        accents.quiet=s.muted
        table.visibility=if(live)View.VISIBLE else View.GONE
        title.textSize=if(live)36f else min(56f,cfg.screenWidthDp*.12f)
        title.setPadding(0,dp(if(live)15 else 24),0,dp(if(live)4 else 10))
        nav.removeAllViews()
        if(s.room.isEmpty()){
            val action=if(invite!=null)"Join call" else if(s.phase=="ended")"New call" else "Start a call"
            nav.put(button(R.drawable.ic_phone,action,red,wide=true){startCall()},-1,68)
        }else{
            val gap=if(cfg.screenWidthDp<350)6 else 12
            if(s.phase=="waiting"){
                val url=BASE+"#"+s.room
                nav.put(button(R.drawable.ic_copy,"Copy link"){
                    getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("Hey",url))
                    Toast.makeText(this,"Link copied",Toast.LENGTH_SHORT).show()
                },58,62)
                nav.put(button(R.drawable.ic_share,"Share link",lilac){
                    startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT,url),"Share link"))
                },58,62,0f,gap)
            }
            if(live)nav.put(button(R.drawable.ic_speaker,if(enabled)"Use earpiece" else "Use speaker",if(enabled)yellow else paper){
                VoiceService.current?.route()
            },58,62)
            nav.put(button(if(s.muted)R.drawable.ic_muted else R.drawable.ic_mic,if(s.muted)"Unmute" else "Mute",if(s.muted)yellow else paper){
                VoiceService.current?.command("toggle")
            },58,62,0f,if(nav.childCount>0)gap else 0)
            if(live)nav.put(button(R.drawable.ic_video,if(mine)"Stop video" else "Start video",if(mine)lilac else paper){
                toggleCamera()
            },58,62,0f,gap)
            nav.put(button(R.drawable.ic_end,"End call",red){VoiceService.current?.command("end")},78,62,0f,gap)
        }
    }
    private var expanded=false
    private inner class Meter(val name:String, tint:Int) {
        val card=box().apply{
            background=shape(tint,18)
            setPadding(dp(6),dp(8),dp(6),dp(8))
            isFocusable=true
            setOnClickListener {
                expanded=!expanded
                metrics(app.state)
            }
        }
        val ping=text("—",21,true)
        val rate=text("",12,false,dim)
        val details=text("",12,false,dim)
        val bars=List(3){View(this@MainActivity)}
        init {
            val head=box(true)
            val signal=box(true).apply { gravity=Gravity.BOTTOM }
            bars.forEachIndexed{i,v->signal.put(v,3,5+i*4,0f,2)}
            head.put(signal,-2,-2)
            head.put(text(name,13,true),-2,-2,0f,6)
            card.put(head)
            card.put(ping)
            card.put(rate)
            card.put(details)
        }
        fun refresh(data:org.json.JSONObject){
            val ms=data.optInt("rtt",-1)
            val loss=data.optDouble("loss")
            val level=when{
                ms<0 -> 0
                ms>=300||loss>=3 -> 1
                ms>=150||loss>=1 -> 2
                else -> 3
            }
            bars.forEachIndexed { index,bar ->
                bar.setBackgroundColor(when{
                    index>=level -> 0x301b1917
                    level==1 -> 0xffb32412.toInt()
                    else -> ink
                })
            }
            ping.text=if(ms<0)"—" else "$ms ms"
            ping.setTextColor(if(level==1)0xffa02111.toInt() else ink)
            fun value(k:String)=data.optString(k,"—")
            rate.text="↑ ${value("up")}   ↓ ${value("down")} kbps"
            details.visibility=if(expanded)View.VISIBLE else View.GONE
            details.text="Host ${value("ping")} ms\nLoss ${value("loss")}%"
            card.contentDescription="$name, call ping ${ping.text}, send ${value("up")}, receive ${value("down")} kbps. "+
                if(expanded)"${details.text}. Hide details" else "Show details"
        }
    }
    private lateinit var you:Meter
    private lateinit var friend:Meter
    private fun setupMetrics(){
        you=Meter("You",0xffffedac.toInt())
        friend=Meter("Friend",0xffe6dcff.toInt())
        table.put(you.card,0,-2,1f)
        table.put(friend.card,0,-2,1f,10)
    }
    private fun metrics(s:State){
        you.refresh(s.mine)
        friend.refresh(s.other)
    }
}
