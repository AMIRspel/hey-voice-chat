package ir.amirspel.hey

import android.os.Handler
import android.os.Looper
import android.widget.Toast
import org.webrtc.*

// WebRTC owns the tracks. Activities can detach their surfaces without ending the call.
class DisplaySink: VideoSink {
    private var target:VideoSink?=null
    @Synchronized fun attach(sink:VideoSink?){ target=sink }
    @Synchronized override fun onFrame(frame:VideoFrame){target?.onFrame(frame)}
}

class Camera(private val app:Hey, private val changed:(Boolean)->Unit) {
    private val main=Handler(Looper.getMainLooper())
    private var device:CameraVideoCapturer?=null
    private var helper:SurfaceTextureHelper?=null
    private var source:VideoSource?=null
    private var track:VideoTrack?=null
    var front=true
        private set
    val enabled get()=device!=null
    private var serial=0
    fun prepare(f:PeerConnectionFactory,p:PeerConnection?):RtpSender?{
        val src=f.createVideoSource(false)
        source=src
        val video=f.createVideoTrack("camera",src)
        track=video
        video.setEnabled(false)
        video.addSink(app.local)
        val sender=p?.addTrack(video,listOf("hey")) ?: return null
        val params=sender.parameters
        params.encodings.forEach{it.maxBitrateBps=2500000;it.maxFramerate=30}
        sender.setParameters(params)
        return sender
    }
    fun start(){
        if(enabled||track==null)return
        val attempt=++serial
        fun failed(){main.post {
            if(serial==attempt){
                stop()
                Toast.makeText(app,"Camera unavailable. Voice is still on.",Toast.LENGTH_LONG).show()
            }
        }}
        try {
            val cameras:CameraEnumerator=if(Camera2Enumerator.isSupported(app))Camera2Enumerator(app) else Camera1Enumerator(true)
            val name=cameras.deviceNames.firstOrNull{cameras.isFrontFacing(it)} ?: error("No front camera")
            front=true
            val camera=cameras.createCapturer(name,object:CameraVideoCapturer.CameraEventsHandler{
                override fun onCameraError(e:String){failed()}
                override fun onCameraDisconnected(){failed()}
                override fun onCameraFreezed(e:String){failed()}
                override fun onCameraOpening(n:String){}
                override fun onFirstFrameAvailable(){}
                override fun onCameraClosed(){}
            }) ?: error("Camera unavailable")
            device=camera
            helper=SurfaceTextureHelper.create("HeyCamera",app.egl.eglBaseContext)
            camera.initialize(helper,app,source!!.capturerObserver)
            camera.startCapture(1280,720,30)
            track?.setEnabled(true)
            changed(true)
        }catch(e:Exception){failed()}
    }
    fun flip(){
        val attempt=serial
        device?.switchCamera(object:CameraVideoCapturer.CameraSwitchHandler{
            override fun onCameraSwitchDone(isFront:Boolean){main.post {
                if(serial==attempt){front=isFront;app.update?.invoke()}
            }}
            override fun onCameraSwitchError(e:String){main.post {Toast.makeText(app,"Cannot switch camera",Toast.LENGTH_SHORT).show()}}
        })
    }
    fun stop(){
        serial++
        val camera=device?:return
        device=null
        track?.setEnabled(false)
        runCatching {camera.stopCapture()}
        camera.dispose()
        helper?.dispose()
        helper=null
        changed(false)
    }
    fun dispose(){track?.dispose();source?.dispose()}
}
