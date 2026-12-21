package ir.amirspel.hey

import android.os.SystemClock
import kotlin.math.*

// WebRTC supplies little-endian PCM16. Keep only a decaying amplitude.
class MicMeter {
    @Volatile private var peak=0f
    @Volatile private var stamp=0L
    fun level():Float {
        val age=(SystemClock.elapsedRealtime()-stamp).coerceIn(0L,240L)
        return peak*(1f-age/240f)
    }
    private fun update(power:Double,n:Int){
        if(n==0)return
        val rms=sqrt(power/n)/32768
        peak=max(level(),sqrt(((rms-.006)/.12).coerceIn(0.0,1.0)).toFloat())
        stamp=SystemClock.elapsedRealtime()
    }
    fun pcm(bytes:ByteArray){
        var power=0.0
        for(i in 1 until bytes.size step 2){
            val v=(bytes[i].toInt() shl 8) or (bytes[i-1].toInt() and 255)
            power+=v*v
        }
        update(power,bytes.size/2)
    }
    fun shorts(data:ShortArray,start:Int,count:Int){
        var power=0.0
        for(i in start until start+count)power+=data[i]*data[i]
        update(power,count)
    }
}
