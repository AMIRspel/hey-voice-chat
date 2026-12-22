package ir.amirspel.hey

import org.json.JSONObject
import org.webrtc.*
import java.net.URL
import java.net.HttpURLConnection
import java.util.concurrent.*
import android.os.SystemClock.elapsedRealtime as now

private class Failure(val detail:String): Exception(detail)
private class SDP: SdpObserver {
    val result=CompletableFuture<SessionDescription?>()
    override fun onCreateSuccess(d:SessionDescription){result.complete(d)}
    override fun onSetSuccess(){result.complete(null)}
    override fun onCreateFailure(e:String){result.completeExceptionally(Failure(e))}
    override fun onSetFailure(e:String)=onCreateFailure(e)
    fun waitFor()=result.get(8,TimeUnit.SECONDS)
}
class Engine(private val app:Hey,private var s:State, val update:(State)->Unit): PeerConnection.Observer {
    private val worker=Executors.newSingleThreadScheduledExecutor()
    private val user=token()
    private val endpoint=BASE+"index.php"
    val camera=Camera(app){on->
        queue { pending.add(JSONObject().put("camera",on)) }
        app.update?.invoke()
    }
    private var ack=0L
    private var factory:PeerConnectionFactory?=null
    private var pc:PeerConnection?=null
    private var source:AudioSource?=null
    private val micLock=Any()
    @Volatile private var muted=s.muted
    private var track:AudioTrack?=null
    private val pending=ArrayDeque<JSONObject>()
    private val stats=JSONObject()
    private var startAt=0L
    private var retryAt=0L
    private var lastRemoteSdp=""
    private var remoteSinkAttached=false
    private var restartRequested=false
    private var lastRestart=0L
    private var videoSender:RtpSender?=null
    private var limited=false
    private var healthy=0
    private var failures=0
    private var prev=mapOf<String,RTCStats>()
    @Volatile private var closed=false
    private fun queue(block:()->Unit){
        if(!closed) try { worker.execute { if(!closed) block() } } catch(_:RejectedExecutionException){}
    }
    private fun api(op:String,msg:JSONObject?=null): JSONObject {
        val data=JSONObject().put("id",user).put("op",op).put("ack",ack)
            .put("msg",msg).put("stats",stats)
        if(op=="join")data.put("code",s.code)
        if(op!="create"&&op!="join")data.put("room",s.room)
        val c=URL(endpoint).openConnection() as HttpURLConnection
        val time=now()
        try {
            c.connectTimeout=6000;c.readTimeout=7000;c.instanceFollowRedirects=false
            c.requestMethod="POST";c.doOutput=true
            c.setRequestProperty("Content-Type","application/json")
            c.outputStream.use { it.write(data.toString().toByteArray()) }
            when(val code=c.responseCode){
                200 -> {}
                410 -> throw Failure(when {
                    op=="join" -> "Invalid, used or expired code. Ask for a new one."
                    startAt==0L -> "Code expired. Create a new call."
                    else -> ""
                })
                429 -> throw Failure("Too many attempts. Try again in a minute.")
                403 -> throw Failure("Call access denied.")
                404 -> throw Failure("Call server missing at /hey/index.php.")
                else -> throw java.io.IOException("HTTP $code")
            }
            val response=JSONObject(c.inputStream.bufferedReader().use {it.readText()})
            stats.put("ping",now()-time)
            return response
        } finally { c.disconnect() }
    }
    private fun emit(next:State){s=next;update(next)}
    private fun fail(detail:String)=emit(s.copy(phase="ended",issue=detail))
    fun start()=queue {
        try {
            val r=api(if(s.guest)"join" else "create")
            val room=r.optString("room")
            val code=if(s.guest)"" else r.optString("code")
            if(!room.matches(Regex("[a-f0-9]{48}"))||(!s.guest&&!code.matches(Regex("[0-9]{4}"))))
                throw Failure("Update the call server.")
            s=s.copy(room=room,code=code,deadline=now()+r.getLong("ttl")*1000)
            val servers=mutableListOf("stun:stun.l.google.com:19302","stun:stun.cloudflare.com:3478").map {
                PeerConnection.IceServer.builder(it).createIceServer()
            }.toMutableList()
            r.optJSONObject("turn")?.let { t ->
                val urls=t.getJSONArray("urls")
                for(i in 0 until urls.length())servers.add(PeerConnection.IceServer.builder(urls.getString(i))
                    .setUsername(t.getString("username")).setPassword(t.getString("credential")).createIceServer())
            }
            val adm=org.webrtc.audio.JavaAudioDeviceModule.builder(app)
                .setAudioSource(android.media.MediaRecorder.AudioSource.VOICE_COMMUNICATION)
                .setSamplesReadyCallback { samples -> if(!muted)app.meter.pcm(samples.data) }
                .setUseLowLatency(false).createAudioDeviceModule()
            val f=try {
                PeerConnectionFactory.builder().setAudioDeviceModule(adm)
                    .setVideoEncoderFactory(DefaultVideoEncoderFactory(app.egl.eglBaseContext,true,true))
                    .setVideoDecoderFactory(DefaultVideoDecoderFactory(app.egl.eglBaseContext))
                    .createPeerConnectionFactory()
            } finally { adm.release() }
            factory=f
            val config=PeerConnection.RTCConfiguration(servers).apply { sdpSemantics=PeerConnection.SdpSemantics.UNIFIED_PLAN
                continualGatheringPolicy=PeerConnection.ContinualGatheringPolicy.GATHER_CONTINUALLY }
            val p=f.createPeerConnection(config,this) ?: throw Failure("Could not initialize WebRTC.")
            pc=p
            source=f.createAudioSource(MediaConstraints().apply {
                for(key in listOf("googEchoCancellation","googNoiseSuppression","googAutoGainControl","googHighpassFilter"))
                    optional.add(MediaConstraints.KeyValuePair(key,"true"))
            })
            synchronized(micLock){
                if(closed)return@queue
                track=f.createAudioTrack("voice",source)
                track?.setEnabled(!muted)
            }
            val audio=p.addTrack(track,listOf("hey"))
            val audioParams=audio.parameters
            audioParams.encodings.forEach { it.bitratePriority=4.0 }
            audio.setParameters(audioParams)
            videoSender=camera.prepare(f,p)
            stats.put("mic",if(muted)0 else 1)
            emit(s.copy(phase=if(s.guest)"connecting" else "waiting"))
            poll()
        }catch(e:Exception){fail((e as? Failure)?.detail?:"Cannot start call. Check internet and the HTTPS server.")}
    }
    fun hold(value:Boolean)=queue {
        pc?.setAudioPlayout(!value)
        pc?.setAudioRecording(!value)
    }
    fun mute(value:Boolean){
        // Silencing capture must never wait for an HTTP poll.
        synchronized(micLock){
            if(closed)return
            muted=value
            track?.setEnabled(!value)
        }
        queue { stats.put("mic",if(value)0 else 1) }
    }
    private fun describe(offer:Boolean){
        val p=pc!!
        val maker=SDP()
        if(offer)p.createOffer(maker,MediaConstraints()) else p.createAnswer(maker,MediaConstraints())
        val desc=maker.waitFor()!!
        SDP().also { p.setLocalDescription(it,desc) }.waitFor()
        pending.add(JSONObject().put("sdp",desc.description))
    }
    private fun flush(){
        while(pending.isNotEmpty()&&!closed){
            api("send",pending.first())
            pending.removeFirst()
        }
    }
    private fun poll(){
        if(closed)return
        try{
            flush()
            val r=api("poll")
            val p=pc!!
            if(r.getBoolean("ready")&&startAt==0L){
                startAt=now();retryAt=startAt
                emit(s.copy(phase="connecting",code=""))
                if(!s.guest)describe(true)
            }
            val messages=r.getJSONArray("messages")
            for(i in 0 until messages.length()){
                val pair=messages.getJSONArray(i)
                val msg=pair.getJSONObject(1)
                if(msg.optBoolean("restart")&&!s.guest){
                    restartRequested=true
                }else if(msg.has("camera")){
                    emit(s.copy(remoteVideo=msg.optBoolean("camera")))
                }else if(msg.has("sdp")){
                    val type=if(s.guest)SessionDescription.Type.OFFER else SessionDescription.Type.ANSWER
                    val d=SessionDescription(type,msg.getString("sdp"))
                    if(lastRemoteSdp!=d.description){
                        SDP().also{p.setRemoteDescription(it,d)}.waitFor()
                        if(s.guest)describe(false)
                        lastRemoteSdp=d.description
                        // Keep the receiver owned by the connection, beyond the transient onTrack callback.
                        if(!remoteSinkAttached)p.receivers.mapNotNull { it.track() as? VideoTrack }.firstOrNull()?.let {
                            it.addSink(app.remote)
                            remoteSinkAttached=true
                        }
                    }
                }else if(msg.has("ice")){
                    p.addIceCandidate(IceCandidate(msg.optString("mid"),msg.getInt("index"),msg.getString("ice")))
                }
                ack=pair.getLong(0)
            }
            flush()
            failures=0
            val peer=r.optJSONObject("peer")?.takeIf{it.optInt("age")<14}?:JSONObject()
            val duration=now()-startAt
            val problem=when{
                s.phase!="connecting" -> ""
                s.since!=0L && duration<7000 -> "Restoring your audio connection…"
                duration<7000 -> ""
                !peer.has("mic") -> "Your friend stopped updating. Check their connection."
                p.remoteDescription==null -> "Still waiting for your friend’s connection details."
                else -> "No working audio route yet. Try another network or configure TURN."
            }
            if(startAt!=0L&&s.phase=="connecting"&&duration>90000)return fail(problem)
            val retry=s.phase=="connecting" && startAt!=0L && now()-retryAt>14000
            if(s.guest && retry){
                pending.add(JSONObject().put("restart",true))
                retryAt=now()
                flush()
            }
            // Only the creator offers. Coalesce simultaneous reports from both ends.
            if(!s.guest && (retry||restartRequested) && p.signalingState()==PeerConnection.SignalingState.STABLE){
                restartRequested=false
                if(lastRestart==0L || now()-lastRestart>=9000){
                    lastRestart=now()
                    retryAt=lastRestart
                    p.restartIce()
                    describe(true)
                    flush()
                }
            }
            if(s.phase=="live")adaptVideo(peer)
            emit(s.copy(mine=JSONObject(stats.toString()),other=peer,issue=problem))
            if(s.phase=="live")p.getStats(RTCStatsCollectorCallback { report -> queue { sample(report.statsMap) } })
        }catch(e:Failure){return fail(e.detail)}
        catch(e:java.io.IOException){
            if(++failures>5&&s.phase!="live"&&(s.since==0L||now()-startAt>90000))return fail("Call server unreachable. Check your internet.")
            emit(s.copy(issue="Call server unreachable. Retrying…",other=JSONObject()))
        }catch(e:Exception){return fail("Could not exchange call details. Check the server and try again.")}
        if(!closed)worker.schedule({poll()},if(s.phase=="live")2000L else 700L,TimeUnit.MILLISECONDS)
    }
    // Lower outgoing video when the peer loses audio. Require sustained recovery.
    private fun adaptVideo(peer:JSONObject){
        val sender=videoSender?:return
        val loss=peer.optDouble("loss",0.0)
        val rtt=stats.optInt("rtt")
        val jitter=stats.optInt("jitter")
        val poor=loss>=3 || rtt>=350 || jitter>=65
        healthy=if(loss<1 && rtt in 1..220 && jitter<35 && peer.has("mic"))healthy+1 else 0
        if((limited && healthy<5)||(!limited && !poor))return
        runCatching {
            val params=sender.parameters
            params.encodings.forEach{
                it.maxBitrateBps=if(poor)320000 else 2500000
                it.maxFramerate=if(poor)15 else 30
                it.scaleResolutionDownBy=if(poor)2.0 else 1.0
            }
            if(sender.setParameters(params)){
                limited=poor
                stats.put("limited",limited)
            }
        }
    }
    private fun sample(map:Map<String,RTCStats>){
        for((id,v) in map){
            fun n(k:String)=(v.members[k] as? Number)?.toDouble()?:0.0
            if(v.type=="candidate-pair"&&v.members["nominated"]==true&&v.members.containsKey("currentRoundTripTime"))
                stats.put("rtt",(1000*n("currentRoundTripTime")).toInt())
            if(v.type!="inbound-rtp"&&v.type!="outbound-rtp")continue
            if(v.members["kind"]=="video"||v.members["mediaType"]=="video")continue
            val old=prev[id]?:continue
            fun delta(k:String)=n(k)-((old.members[k] as? Number)?.toDouble()?:0.0)
            val dt=v.timestampUs-old.timestampUs
            if(dt<=0)continue
            val incoming=v.type=="inbound-rtp"
            stats.put(if(incoming)"down" else "up",(8000*delta(if(incoming)"bytesReceived" else "bytesSent")/dt).toInt())
            if(incoming){
                stats.put("jitter",Math.round(n("jitter")*1000))
                val lost=delta("packetsLost").coerceAtLeast(0.0)
                val total=delta("packetsReceived")+lost
                if(total>0)stats.put("loss",Math.round(1000*lost/total)/10.0) else stats.remove("loss")
            }
        }
        prev=map
    }
    override fun onConnectionChange(state:PeerConnection.PeerConnectionState)=queue {
        when(state){
            PeerConnection.PeerConnectionState.CONNECTED -> emit(s.copy(phase="live",since=if(s.since==0L)now() else s.since,issue=""))
            PeerConnection.PeerConnectionState.FAILED,PeerConnection.PeerConnectionState.DISCONNECTED -> if(s.phase=="live"){
                startAt=now();retryAt=startAt-11000;emit(s.copy(phase="connecting",code=""))
            }
            else -> {}
        }
    }
    override fun onIceCandidate(c:IceCandidate)=queue {
        pending.add(JSONObject().put("ice",c.sdp).put("mid",c.sdpMid).put("index",c.sdpMLineIndex))
    }
    override fun onSignalingChange(x:PeerConnection.SignalingState){}
    override fun onIceConnectionChange(x:PeerConnection.IceConnectionState){}
    override fun onIceConnectionReceivingChange(x:Boolean){}
    override fun onIceGatheringChange(x:PeerConnection.IceGatheringState){}
    override fun onIceCandidatesRemoved(x:Array<out IceCandidate>){}
    override fun onAddStream(x:MediaStream){}
    override fun onRemoveStream(x:MediaStream){}
    override fun onDataChannel(x:DataChannel){}
    override fun onRenegotiationNeeded(){}
    fun close(){
        synchronized(micLock){
            closed=true
            track?.setEnabled(false)
        }
        camera.stop()
        worker.execute {
            pc?.dispose();camera.dispose();track?.dispose();source?.dispose();factory?.dispose()
            runCatching {api("leave")}
        }
        worker.shutdown()
    }
}
