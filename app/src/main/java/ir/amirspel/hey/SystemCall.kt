package ir.amirspel.hey

import android.content.Context
import android.net.Uri
import android.telecom.DisconnectCause
import android.util.Log
import android.widget.Toast
import androidx.core.telecom.*
import kotlinx.coroutines.*

/** One instance per private room. No room ID or invitation is exposed to Telecom. */
class SystemCall(
    private val context:Context,
    private val hangup:()->Unit,
    private val hold:(Boolean)->Unit,
    private val muted:(Boolean)->Unit,
    private val refresh:()->Unit,
    private val fallback:()->Unit
){
    private val scope=CoroutineScope(SupervisorJob()+Dispatchers.Main.immediate)
    private var control:CallControlScope?=null
    private var endpoints=emptyList<CallEndpointCompat>()
    private var closed=false
    private var ready=false
    private var activated=false
    var loud:Boolean?=null
        private set
    fun start(){
        scope.launch {
            try{
                val manager=CallsManager(context)
                manager.registerAppWithTelecom(CallsManager.CAPABILITY_BASELINE or CallsManager.CAPABILITY_SUPPORTS_VIDEO_CALLING)
                val attributes=CallAttributesCompat("Hey friend",Uri.fromParts("hey","friend",null),
                    CallAttributesCompat.DIRECTION_OUTGOING,CallAttributesCompat.CALL_TYPE_AUDIO_CALL,
                    CallAttributesCompat.SUPPORTS_SET_INACTIVE)
                manager.addCall(attributes,{},{
                    withContext(Dispatchers.Main.immediate){
                        if(!closed){closed=true;hangup()}
                    }
                },{
                    withContext(Dispatchers.Main.immediate){if(!closed)hold(false)}
                },{
                    withContext(Dispatchers.Main.immediate){if(!closed)hold(true)}
                }) {
                    val call=this
                    control=call
                    if(closed){
                        scope.launch {call.disconnect(DisconnectCause(DisconnectCause.LOCAL))}
                    }else{
                        scope.launch {call.currentCallEndpoint.collect {
                            loud=it.type==CallEndpointCompat.TYPE_SPEAKER
                            if(!closed)refresh()
                        }}
                        scope.launch {call.availableEndpoints.collect{endpoints=it}}
                        scope.launch {call.isMuted.collect{if(!closed)muted(it)}}
                        activate()
                    }
                }
            }catch(e:CancellationException){throw e}
            catch(e:Exception){Log.w("HeyCall","Telecom unavailable",e)}
            finally{
                control=null
                if(!closed){
                    closed=true
                    if(activated)hangup() else fallback()
                }
                scope.cancel()
            }
        }
    }
    fun connected(){ready=true;activate()}
    private fun activate(){
        val call=control?:return
        if(activated||closed||!ready)return
        activated=true
        scope.launch {
            val result=runCatching{call.setActive()}.getOrNull()
            if(closed)return@launch
            if(result is CallControlResult.Success)Log.i("HeyCall","System call active")
            else {
                Log.w("HeyCall","System activation unavailable")
                close()
                fallback()
            }
        }
    }
    fun switchRoute(){
        val target=if(loud==true)CallEndpointCompat.TYPE_EARPIECE else CallEndpointCompat.TYPE_SPEAKER
        val endpoint=endpoints.firstOrNull{it.type==target}
        scope.launch {
            val result=runCatching{endpoint?.let{control?.requestEndpointChange(it)}}.getOrNull()
            if(result !is CallControlResult.Success&&!closed)
                Toast.makeText(context,"Audio output unavailable",Toast.LENGTH_SHORT).show()
        }
    }
    fun close(){
        if(closed)return
        closed=true
        val call=control?:return
        scope.launch{runCatching{call.disconnect(DisconnectCause(DisconnectCause.LOCAL))}}
    }
}
