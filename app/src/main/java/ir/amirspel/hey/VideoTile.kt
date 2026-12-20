package ir.amirspel.hey

import android.graphics.SurfaceTexture
import android.view.TextureView
import org.webrtc.*

/** Texture layers allow rounded clipping, overlays and moving the local preview. */
class VideoTile(app:Hey):TextureView(app),TextureView.SurfaceTextureListener,VideoSink {
    private val renderer=EglRenderer("HeyTile")
    private var released=false
    init {
        renderer.init(app.egl.eglBaseContext,EglBase.CONFIG_PLAIN,GlRectDrawer())
        surfaceTextureListener=this
    }
    fun mirror(on:Boolean)=renderer.setMirror(on)
    override fun onFrame(frame:VideoFrame)=renderer.onFrame(frame)
    override fun onSurfaceTextureAvailable(surface:SurfaceTexture,w:Int,h:Int){
        renderer.setLayoutAspectRatio(w.toFloat()/h)
        renderer.createEglSurface(surface)
    }
    override fun onSurfaceTextureSizeChanged(surface:SurfaceTexture,w:Int,h:Int){
        renderer.setLayoutAspectRatio(w.toFloat()/h)
    }
    override fun onSurfaceTextureUpdated(surface:SurfaceTexture){}
    override fun onSurfaceTextureDestroyed(surface:SurfaceTexture):Boolean {
        if(released)return true
        renderer.releaseEglSurface { surface.release() }
        return false
    }
    fun release(){
        if(!released){released=true;renderer.release()}
    }
}
