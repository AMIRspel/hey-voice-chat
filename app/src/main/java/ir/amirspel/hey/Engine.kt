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
    private val http=Executors.newSingleThreadExecutor()
    private var batched=false
    private var accepted=0L
    private var busy=false
    private var nextPoll:ScheduledFuture<*>?=null
    private var audioSender:RtpSender?=null
    @Volatile private var captureAt=0L
    @Volatile private var playbackAt=0L
    private var lastPlaybackReset=0L
    private var lastReceive=0L
    private var lastRecovery=0L
    private var lastCaptureReset=0L
    private var micEnabledAt=0L
    private var peerAt=0L
    private var stableTicks=0
    private var onHold=false
    private val stable=app.getSharedPreferences("audio",0).getBoolean("stable",false)
    private val connectivity=app.getSystemService(android.net.ConnectivityManager::class.java)
    private val network=object:android.net.ConnectivityManager.NetworkCallback(){
        private var previous:android.net.Network?=null
        override fun onAvailable(current:android.net.Network){
            val changed=previous!=null && previous!=current
            previous=current
            if(changed)queue{
                if(s.phase=="live"||s.phase=="connecting"){
                    if(s.phase=="connecting")retryAt=now()-14000
                    schedule(0)
                }
            }
        }
    }
    private val worker=Executors.newSingleThreadScheduledExecutor()
    private val user=token()
    private val endpoint=BASE+"index.php"
    val camera=Camera(app){on->
        queue { pending.add(JSONObject().put("camera",on));schedule(50) }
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
    @Volatile private var startAt=0L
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
    private fun request(op:String)=JSONObject().put("id",user).put("op",op).put("ack",ack)
        .put("stats",JSONObject(stats.toString())).apply{
            if(op=="join")put("code",s.code)
            if(op!="create"&&op!="join")put("room",s.room)
        }
    private fun api(data:JSONObject):JSONObject {
        val op=data.getString("op")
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
            response.put("elapsed",now()-time)
            return response
        } finally { c.disconnect() }
    }
    private fun emit(next:State){s=next;update(next)}
    private fun fail(detail:String)=emit(s.copy(phase="ended",issue=detail))
    fun start()=queue {
        try {
            val r=api(request(if(s.guest)"join" else "create"))
            batched=r.optInt("version")>=3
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
                .setSamplesReadyCallback { samples -> if(!muted){captureAt=now();app.meter.pcm(samples.data)} }
                .setPlaybackSamplesReadyCallback { playbackAt=now() }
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
            audioSender=audio
            val audioParams=audio.parameters
            audioParams.encodings.forEach { it.bitratePriority=4.0;it.maxBitrateBps=if(stable)24000 else 40000 }
            if(audio.setParameters(audioParams))stats.put("target",if(stable)24 else 40)
            videoSender=camera.prepare(f,p)
            stats.put("mic",if(muted)0 else 1)
            emit(s.copy(phase=if(s.guest)"connecting" else "waiting"))
            runCatching {connectivity.registerDefaultNetworkCallback(network)}
            worker.scheduleWithFixedDelay({
                if(!closed&&s.phase=="live")pc?.getStats(RTCStatsCollectorCallback { report -> queue { sample(report.statsMap) } })
            },1,1,TimeUnit.SECONDS)
            poll()
        }catch(e:Exception){fail((e as? Failure)?.detail?:"Cannot start call. Check internet and the HTTPS server.")}
    }
    fun hold(value:Boolean)=queue {
        onHold=value
        lastReceive=now()
        lastPlaybackReset=now()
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
        queue { stats.put("mic",if(value)0 else 1);micEnabledAt=now();schedule(150) }
    }
    private fun describe(offer:Boolean){
        val p=pc!!
        val maker=SDP()
        if(offer)p.createOffer(maker,MediaConstraints()) else p.createAnswer(maker,MediaConstraints())
        val desc=maker.waitFor()!!
        SDP().also { p.setLocalDescription(it,desc) }.waitFor()
        // Advertise the native codec capabilities without rewriting WebRTC SDP.
        stats.put("fec",desc.description.contains("useinbandfec=1"))
        pending.add(JSONObject().put("sdp",desc.description))
    }
    private fun schedule(delay:Long){
        if(closed||busy)return
        nextPoll?.cancel(false)
        nextPoll=worker.schedule({poll()},delay,TimeUnit.MILLISECONDS)
    }
    // Snapshot one outbound batch. HTTP never blocks the media worker during a call.
    private fun poll(){
        if(closed||busy)return
        busy=true
        val out=pending.take(12)
        val data=request("poll")
        val legacy=if(batched)emptyList() else out.map{request("send").put("msg",it)}
        if(batched){
            val batch=org.json.JSONArray()
            out.forEachIndexed{i,m->batch.put(JSONObject().put("seq",accepted+i+1).put("msg",m))}
            data.put("batch",batch)
        }
        http.execute {
            val result=runCatching {
                legacy.forEach {api(it)}
                api(data)
            }
            queue{receive(result,out.size)}
        }
    }
    private fun receive(result:Result<JSONObject>,count:Int){
        busy=false
        try{
            val r=result.getOrThrow()
            if(batched && r.optLong("accepted",-1)!=accepted+count)throw java.io.IOException("Batch not acknowledged")
            repeat(count){pending.removeFirst()}
            accepted+=count
            stats.put("ping",r.getLong("elapsed"))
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
            failures=0
            val peer=r.optJSONObject("peer")?.takeIf{it.optInt("age")<14}?:JSONObject()
            if(peer.has("mic"))peerAt=now()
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
            }
            // Only the creator offers. Coalesce simultaneous reports from both ends.
            if(!s.guest && (retry||restartRequested) && p.signalingState()==PeerConnection.SignalingState.STABLE){
                restartRequested=false
                if(lastRestart==0L || now()-lastRestart>=9000){
                    lastRestart=now()
                    retryAt=lastRestart
                    p.restartIce()
                    describe(true)
                }
            }
            if(s.phase=="live"){
                adaptVideo(peer)
                adaptVoice(peer)
            }
            emit(s.copy(mine=JSONObject(stats.toString()),other=peer,issue=problem))
        }catch(e:Exception){
            if(e is Failure && (e.detail.isEmpty()||e.detail=="Call access denied."||s.since==0L))return fail(e.detail)
            if(++failures>5&&s.phase!="live"&&(s.since==0L||now()-startAt>90000))return fail("Call server unreachable. Check your internet.")
            emit(s.copy(issue="Signaling unavailable. Retrying…",other=JSONObject()))
        }
        schedule(when{
            failures>0 -> minOf(5000L,700L*failures)
            pending.isNotEmpty() -> 50L
            s.phase=="live" -> 2500L
            s.phase=="waiting" -> 1100L
            else -> 450L
        })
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
    // WebRTC controls actual bitrate and NetEq playout. Constrain only the ceiling.
    private fun adaptVoice(peer:JSONObject){
        val sender=audioSender?:return
        if(!peer.has("mic")||peer.optInt("age")>6)return
        val loss=peer.optDouble("loss",0.0)
        val hidden=peer.optDouble("concealed",0.0)
        val jitter=peer.optInt("jitter")
        val strained=loss>=4 || hidden>=5 || jitter>=65 || stats.optInt("rtt")>380
        stableTicks=if(loss<2 && hidden<2 && jitter<40 && !strained)stableTicks+1 else 0
        val cap=when{
            strained -> if(stable)18 else 22
            stableTicks>=5 -> if(stable)24 else 40
            else -> return
        }
        if(stats.optInt("target")==cap)return
        runCatching{
            val params=sender.parameters
            params.encodings.forEach{it.maxBitrateBps=cap*1000}
            if(sender.setParameters(params))stats.put("target",cap)
        }
    }
    private fun monitor(){
        val t=now()
        if(onHold||s.phase!="live")return
        val capturing=!muted && t-captureAt<1800
        stats.put("capture",if(capturing)1 else 0)
        if(!muted && !capturing && t-maxOf(micEnabledAt,captureAt,s.since)>4000 && (lastCaptureReset==0L||t-lastCaptureReset>20000)){
            pc?.setAudioRecording(false)
            pc?.setAudioRecording(true)
            lastCaptureReset=t
        }
        // Device output stopped while fresh RTP is still arriving. Leave ICE alone.
        val outputGap=t-maxOf(playbackAt,s.since)>3500 && t-lastReceive<1500
        stats.put("outputGap",if(outputGap)1 else 0)
        if(outputGap && (lastPlaybackReset==0L || t-lastPlaybackReset>20000)){
            lastPlaybackReset=t
            pc?.setAudioPlayout(false)
            pc?.setAudioPlayout(true)
        }
        // Never treat silence, a muted microphone or stale peer stats as a dead route.
        val expected=t-peerAt<6500 && s.other.optInt("age",99)<6 &&
            s.other.optInt("mic")==1 && s.other.optInt("up")>0
        if(!expected)lastReceive=t
        val stalled=expected && t-maxOf(lastReceive,s.since)>3500
        stats.put("stalled",if(stalled)1 else 0)
        if(stalled && (lastRecovery==0L || t-lastRecovery>18000)){
            lastRecovery=t
            if(s.guest)pending.add(JSONObject().put("restart",true)) else restartRequested=true
            schedule(0)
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
                if(delta("packetsReceived")>0)lastReceive=now()
                val samples=delta("totalSamplesReceived")
                if(samples>0 && v.members.containsKey("concealedSamples"))
                    stats.put("concealed",Math.round(1000*delta("concealedSamples")/samples).coerceIn(0L,1000L)/10.0)
                else stats.remove("concealed")
                val emitted=delta("jitterBufferEmittedCount")
                if(emitted>0)stats.put("buffer",Math.round(1000*delta("jitterBufferDelay")/emitted))
                else stats.remove("buffer")
                stats.put("jitter",Math.round(n("jitter")*1000))
                val lost=delta("packetsLost").coerceAtLeast(0.0)
                val total=delta("packetsReceived")+lost
                if(total>0)stats.put("loss",Math.round(1000*lost/total)/10.0) else stats.remove("loss")
            }
        }
        prev=map
        monitor()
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
        if(failures==0)schedule(90)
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
            runCatching {connectivity.unregisterNetworkCallback(network)}
            val leave=request("leave")
            http.execute { runCatching {api(leave)} }
            http.shutdown()
        }
        worker.shutdown()
    }
}
