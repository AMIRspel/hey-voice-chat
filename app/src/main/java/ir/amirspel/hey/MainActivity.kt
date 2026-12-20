package ir.amirspel.hey

import android.Manifest.permission.*
import android.app.*
import android.content.*
import android.content.pm.PackageManager
import android.graphics.*
import android.graphics.drawable.*
import android.net.Uri
import android.os.*
import android.provider.Settings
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
    private lateinit var bell:View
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
    private fun notifications()=getSystemService(NotificationManager::class.java).areNotificationsEnabled()
    private fun permission(p:String)=checkSelfPermission(p)==PackageManager.PERMISSION_GRANTED
    private fun toggleNotifications(){
        if(Build.VERSION.SDK_INT>=33&&!permission(POST_NOTIFICATIONS))requestPermissions(arrayOf(POST_NOTIFICATIONS),2)
        else startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE,packageName))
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
        bell=button(R.drawable.ic_off,"Call notifications",cream,true){toggleNotifications()}
        head.put(bell,44,44)
        head.put(button(R.drawable.ic_help,"Help",cream,true){
            AlertDialog.Builder(this).setTitle("Quick guide").setMessage("Start a call and allow microphone access. Share the link privately. Only the first friend to join can enter.\n\nOpen an invite in Hey or share the link to Hey from your messaging app. Use the call notification to mute or hang up.").setPositiveButton("Got it",null).show()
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
        root.put(art)
        table=box();root.put(table)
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
        app.update={render()}
        clock.run()
    }
    override fun onPause(){handler.removeCallbacks(clock);app.update=null;super.onPause()}
    private fun startCall(){
        if(!permission(RECORD_AUDIO)){
            requestPermissions(arrayOf(RECORD_AUDIO),1)
            return
        }
        if(Build.VERSION.SDK_INT>=33&&!permission(POST_NOTIFICATIONS)&&!getPreferences(0).getBoolean("asked",false)){
            getPreferences(0).edit().putBoolean("asked",true).apply()
            requestPermissions(arrayOf(POST_NOTIFICATIONS),3)
            return
        }
        startForegroundService(Intent(this,VoiceService::class.java).setAction("start").putExtra("invite",invite))
        invite=null
    }
    override fun onRequestPermissionsResult(code:Int,permissions:Array<out String>,results:IntArray){
        super.onRequestPermissionsResult(code,permissions,results)
        if(code==1||code==3){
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
        val enabled=notifications()
        val key="${s.phase}:$enabled:${s.muted}:$invite"
        if(layoutKey==key)return
        layoutKey=key
        val cfg=resources.configuration
        val width=if(live)min(190,cfg.screenHeightDp*21/100) else minOf(432,cfg.screenWidthDp-48,cfg.screenHeightDp/2)
        art.layoutParams=LinearLayout.LayoutParams(dp(width),dp(width*254/360))
        art.visibility=if(live&&cfg.screenHeightDp<=680)View.GONE else View.VISIBLE
        table.visibility=if(live)View.VISIBLE else View.GONE
        title.textSize=if(live)36f else min(56f,cfg.screenWidthDp*.12f)
        title.setPadding(0,dp(if(live)15 else 24),0,dp(if(live)4 else 10))
        bell.background=shape(if(enabled)lilac else cream)
        ((bell as LinearLayout).getChildAt(0) as ImageView).setImageResource(if(enabled)R.drawable.ic_bell else R.drawable.ic_off)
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
            nav.put(button(if(s.muted)R.drawable.ic_muted else R.drawable.ic_mic,if(s.muted)"Unmute" else "Mute",if(s.muted)yellow else paper){
                VoiceService.current?.command("toggle")
            },58,62,0f,if(nav.childCount>0)gap else 0)
            nav.put(button(R.drawable.ic_end,"End call",red){VoiceService.current?.command("end")},78,62,0f,gap)
        }
    }
    private fun metrics(s:State){
        table.removeAllViews()
        table.background=shape(paper,20);table.clipToOutline=true
        table.setPadding(dp(2),dp(2),dp(2),dp(2))
        fun row(values:List<String>,head:Boolean=false){
            val line=box(true)
            if(head)line.setBackgroundColor(yellow)
            values.forEachIndexed{i,v->
                line.put(text(v,14,true,if(!head&&i==0)dim else ink).apply{
                    if(i==0){gravity=Gravity.START or Gravity.CENTER_VERTICAL;setPadding(dp(11),0,0,0)}
                },0,33,1f)
            }
            table.put(line)
            table.put(View(this).apply{setBackgroundColor(0x1c1b1917)},-1,1)
        }
        row(listOf("Call stats","You","Friend"),true)
        val sides=listOf(s.mine,s.other)
        for((name,k,u) in listOf(Triple("Call ping","rtt","ms"),Triple("Host ping","ping","ms"),Triple("Audio ↑","up","kbps"),Triple("Audio ↓","down","kbps"),Triple("Loss ↓","loss","%"))){
            row(listOf(name)+sides.map{if(it.has(k))it.optString(k)+" "+u else "—"})
        }
        val hint=when{
            s.other.length()==0 -> "Waiting for friend’s stats…"
            sides.all{it.optDouble("loss")>=3} -> "Packet loss in both directions"
            s.mine.optDouble("loss")>=3 -> "Audio loss from friend to you"
            s.other.optDouble("loss")>=3 -> "Audio loss from you to friend"
            sides.any{it.optInt("rtt")>=300} -> "High delay on the call path"
            else -> "Round-trip delay · Live audio rates"
        }
        table.put(text(hint,13,false,dim),-1,38)
    }
}
