package ir.amirspel.hey

import android.content.Context
import android.graphics.*
import android.view.View
import kotlin.math.*

class CallArt(context:Context):View(context){
    var quiet=false
    var live=false
    var waiting=false
    private val paint=Paint(Paint.ANTI_ALIAS_FLAG).apply{strokeCap=Paint.Cap.ROUND}
    private val path=Path()
    private val glow=RadialGradient(0f,0f,123f,intArrayOf(0xff102756.toInt(),0xff0a2156.toInt(),0x50103897,0x0007163a),floatArrayOf(0f,.45f,.68f,1f),Shader.TileMode.CLAMP)
    private val pulse=LinearGradient(-94f,-90f,85f,96f,intArrayOf(0xff1552ff.toInt(),0xff54d9ff.toInt(),0xff267aff.toInt(),0xff2444fc.toInt(),0xff68dfff.toInt()),null,Shader.TileMode.CLAMP)
    private val angles=DoubleArray(161){2*PI*it/160}
    private val x=angles.map{cos(it).toFloat()}
    private val y=angles.map{sin(it).toFloat()}
    private val bars=intArrayOf(5,15,28,12,35,22,10,18,5)
    override fun onDraw(c:Canvas){
        val motion=android.animation.ValueAnimator.areAnimatorsEnabled()
        val t=if(motion)(android.os.SystemClock.uptimeMillis()%120000)*PI/60000 else 0.0
        val level=if(live&&!quiet)(context.applicationContext as Hey).meter.level() else 0f
        val scale=min(width/312f,height/248f)
        c.save()
        c.translate(width/2f,height/2f)
        c.scale(scale,scale)
        if(level>0f){
            paint.style=Paint.Style.STROKE
            paint.color=0xff41ebca.toInt()
            paint.strokeWidth=1f+level*3f
            c.drawCircle(0f,0f,110f+8f*level,paint)
        }
        paint.style=Paint.Style.FILL
        paint.shader=glow
        c.drawCircle(0f,0f,123f,paint)
        paint.shader=null
        paint.color=0x6774baff
        for(i in 0 until 96){
            val a=i*2.39996+t*.9
            val radius=105+((i*37)%57)
            val h=radius*sin(a)
            if(abs(h)<115)c.drawCircle((radius*cos(a)).toFloat(),h.toFloat(),if(i%6==0)1.1f else .55f,paint)
        }
        paint.style=Paint.Style.STROKE
        paint.shader=pulse
        val spin=t*if(waiting)6 else 3
        val strands=if(live)18 else 35
        for(k in 0..strands){
            val u=k/strands.toDouble()
            path.rewind()
            for(i in angles.indices){
                val a=angles[i]
                val r=(82+14*sin(3*a+spin+u*3)+8*cos(5*a-spin*2+u*2)+11*(u-.5)+4*sin(2*a+spin)).toFloat()
                if(i==0)path.moveTo(r,0f) else path.lineTo(x[i]*r,y[i]*r)
            }
            path.close()
            paint.strokeWidth=if(k%7==0)1.45f else .8f
            paint.alpha=if(k==0||k==strands)235 else 102
            c.drawPath(path,paint)
        }
        paint.alpha=255
        paint.shader=null
        paint.color=if(level>0f)0xff54ffdc.toInt() else 0xffe6f6ff.toInt()
        paint.strokeWidth=5.5f
        for(i in bars.indices){
            val h=if(live)1f+bars[i]*level*(.8f+.2f*sin(t*130+i*1.6).toFloat()) else (bars[i]*(.73+.26*sin(t*39+i*1.6))).toFloat()
            val dx=(i-4)*10f
            c.drawLine(dx,-h,dx,h,paint)
        }
        c.restore()
        if(motion&&isShown)postInvalidateDelayed(if(live && level==0f)90L else 45L)
    }
}
