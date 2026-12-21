package ir.amirspel.hey

import android.media.*
import android.os.Handler
import android.os.Looper
import org.webrtc.PeerConnectionFactory
import kotlin.concurrent.thread

/** Offline check. No peer, signaling, files or persistent recordings. */
class SelfTest(private val app:Hey, private val changed:()->Unit) {
    private val factory=PeerConnectionFactory.builder().createPeerConnectionFactory()
    val camera=Camera(app){changed()}.also{it.prepare(factory,null)}
    private val main=Handler(Looper.getMainLooper())
    private val manager=app.getSystemService(AudioManager::class.java)
    private val oldMode=manager.mode
    private val oldSpeaker=manager.isSpeakerphoneOn
    @Volatile private var closed=false
    @Volatile var muted=false
    var status="Preparing microphone…"
        private set
    private fun report(value:String){
        main.post{if(!closed){status=value;changed()}}
    }
    fun begin(){
        manager.mode=AudioManager.MODE_IN_COMMUNICATION
        thread(name="Hey self test"){
            val hz=16000
            val format=AudioFormat.ENCODING_PCM_16BIT
            val input=AudioFormat.CHANNEL_IN_MONO
            val output=AudioFormat.CHANNEL_OUT_MONO
            val samples=ShortArray(hz*3)
            var recorder:AudioRecord?=null
            var player:AudioTrack?=null
            try {
                val mic=AudioRecord(MediaRecorder.AudioSource.VOICE_COMMUNICATION,hz,input,format,
                    maxOf(hz,AudioRecord.getMinBufferSize(hz,input,format)))
                recorder=mic
                val out=AudioTrack.Builder().setAudioAttributes(AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
                    .setAudioFormat(AudioFormat.Builder().setEncoding(format).setSampleRate(hz).setChannelMask(output).build())
                    .setBufferSizeInBytes(maxOf(4096,AudioTrack.getMinBufferSize(hz,output,format))).build()
                player=out
                while(!closed){
                    if(muted){Thread.sleep(80);continue}
                    mic.startRecording()
                    check(mic.recordingState==AudioRecord.RECORDSTATE_RECORDING)
                    var pos=0
                    var remaining=0
                    while(pos<samples.size&&!closed&&!muted){
                        val seconds=3-pos/hz
                        if(seconds!=remaining){remaining=seconds;report("Speak now · "+seconds+"s")}
                        val n=mic.read(samples,pos,minOf(800,samples.size-pos))
                        check(n>0)
                        app.meter.shorts(samples,pos,n)
                        pos+=n
                    }
                    mic.stop()
                    if(pos==samples.size&&!closed&&!muted){
                        report("Playing your voice…")
                        out.play()
                        var sent=0
                        while(sent<pos&&!closed&&!muted){
                            val n=out.write(samples,sent,minOf(800,pos-sent))
                            check(n>0)
                            sent+=n
                        }
                        if(!closed&&!muted)Thread.sleep(160)
                        out.pause()
                        out.flush()
                    }
                    samples.fill(0)
                }
            }catch(_:Exception){report("Mic unavailable. Check your audio settings.")}
            finally{recorder?.release();player?.release();samples.fill(0)}
        }
    }
    fun close(){
        closed=true
        camera.stop();camera.dispose();factory.dispose()
        if(android.os.Build.VERSION.SDK_INT>=31)manager.clearCommunicationDevice()
        else manager.isSpeakerphoneOn=oldSpeaker
        manager.mode=oldMode
    }
}
