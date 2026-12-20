package ir.amirspel.hey

import android.app.*
import android.content.*
import android.media.AudioManager
import android.os.*
import org.webrtc.PeerConnectionFactory
import org.json.JSONObject
import java.security.SecureRandom

const val BASE = "https://amirspel.ir/hey/"
fun token() = ByteArray(24).also { SecureRandom().nextBytes(it) }.joinToString("") { "%02x".format(it) }

data class State(val room:String="", val phase:String="idle", val guest:Boolean=false,
    val remoteVideo:Boolean=false, val muted:Boolean=false, val since:Long=0, val issue:String="",
    val mine:JSONObject=JSONObject(), val other:JSONObject=JSONObject())

class Hey: Application() {
    val egl by lazy { org.webrtc.EglBase.create() }
    val local=DisplaySink()
    val remote=DisplaySink()
    var state = State()
    var update: (() -> Unit)? = null
    override fun onCreate() {
        super.onCreate()
        PeerConnectionFactory.initialize(PeerConnectionFactory.InitializationOptions.builder(this).createInitializationOptions())
    }
}

class VoiceService: Service() {
    private val app get() = application as Hey
    private val main = Handler(Looper.getMainLooper())
    private var engine: Engine? = null
    private var wake: PowerManager.WakeLock? = null
    private val sound by lazy { getSystemService(AudioManager::class.java) }
    private val nm by lazy { getSystemService(NotificationManager::class.java) }
    private var session = ""
    val camera get()=engine?.camera
    private val focus by lazy {
        android.media.AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
            .setAudioAttributes(android.media.AudioAttributes.Builder()
                .setUsage(android.media.AudioAttributes.USAGE_VOICE_COMMUNICATION)
                .setContentType(android.media.AudioAttributes.CONTENT_TYPE_SPEECH).build())
            .setOnAudioFocusChangeListener { }.build()
    }
    override fun onBind(i: Intent?) = null
    override fun onStartCommand(i: Intent?, flags:Int, id:Int):Int {
        when(i?.action) {
            "start" -> if(engine==null) {
                val guest = i.getStringExtra("invite")
                session = token()
                val s = State(guest ?: token(),"starting",guest!=null)
                app.state=s
                nm.createNotificationChannel(NotificationChannel("voice","Voice calls",NotificationManager.IMPORTANCE_LOW))
                try {
                    startForeground(9, notification())
                    wake=getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK,"Hey:voice").apply { acquire(86400000L) }
                    sound.requestAudioFocus(focus)
                    sound.mode=AudioManager.MODE_IN_COMMUNICATION
                    val key=session
                    engine=Engine(app,s) { next -> main.post {
                        if(key==session && engine!=null) {
                            if(next.phase=="ended") end(next.issue)
                            else publish(next.copy(muted=app.state.muted))
                        }
                    } }.also { it.start() }
                } catch(e:Exception) { end("Could not start microphone service. Check permissions.") }
            }
            "end","toggle" -> if(engine!=null && i.getStringExtra("key")==session) {
                if(i.action=="end") end("") else {
                    val s=app.state.copy(muted=!app.state.muted)
                    engine?.mute(s.muted)
                    publish(s)
                }
            }
            else -> if(engine==null) stopSelf()
        }
        return START_NOT_STICKY
    }
    private fun publish(s:State) {
        app.state=s
        nm.notify(9,notification())
        app.update?.invoke()
    }
    private fun notification():Notification {
        val s=app.state
        val flags=PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        fun control(a:String)=PendingIntent.getService(this,0,Intent(this,VoiceService::class.java).setAction(a).putExtra("key",session),flags)
        return Notification.Builder(this,"voice").setSmallIcon(R.drawable.bolt).setContentTitle("Hey")
            .setContentText((if(camera?.enabled==true||s.remoteVideo) "Video call" else if(s.phase=="live") "Voice call" else if(s.phase=="waiting") "Waiting for a friend" else "Connecting…") + if(s.muted)" · Mic off" else " · Mic on")
            .setContentIntent(PendingIntent.getActivity(this,0,Intent(this,MainActivity::class.java),flags))
            .setOngoing(true).setOnlyAlertOnce(true).setCategory(Notification.CATEGORY_CALL)
            .addAction(R.drawable.bolt,if(s.muted)"Unmute" else "Mute",control("toggle"))
            .addAction(R.drawable.bolt,"End call",control("end")).build()
    }
    private fun end(message:String) {
        release()
        app.state=State(phase="ended",issue=message)
        app.update?.invoke()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }
    private fun release(){
        session=""
        engine?.close()
        engine=null
        wake?.let { if(it.isHeld) it.release() }
        wake=null
        if(Build.VERSION.SDK_INT>=31)sound.clearCommunicationDevice() else sound.isSpeakerphoneOn=false
        sound.abandonAudioFocusRequest(focus)
        sound.mode=AudioManager.MODE_NORMAL
    }
    override fun onDestroy(){ current=null; release(); super.onDestroy() }
    companion object {
        var current: VoiceService?=null
    }
    override fun onCreate(){super.onCreate();current=this}
    fun command(name:String){ startService(Intent(this,VoiceService::class.java).setAction(name).putExtra("key",session)) }
}

    fun AudioManager.loud():Boolean=if(Build.VERSION.SDK_INT>=31)
        communicationDevice?.type==android.media.AudioDeviceInfo.TYPE_BUILTIN_SPEAKER
        else isSpeakerphoneOn
fun android.content.Context.changeRoute(){
        val sound=getSystemService(AudioManager::class.java)
        val loud=!sound.loud()
        val ok=runCatching {
            if(Build.VERSION.SDK_INT>=31){
                val target=if(loud)android.media.AudioDeviceInfo.TYPE_BUILTIN_SPEAKER else android.media.AudioDeviceInfo.TYPE_BUILTIN_EARPIECE
                val device=sound.availableCommunicationDevices.firstOrNull{it.type==target}
                device!=null && sound.setCommunicationDevice(device)
            }else{
                sound.isSpeakerphoneOn=loud
                true
            }
        }.getOrDefault(false)
        if(!ok)android.widget.Toast.makeText(this,"Audio output unavailable",android.widget.Toast.LENGTH_SHORT).show()

    }
