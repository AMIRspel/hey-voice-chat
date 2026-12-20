package ir.amirspel.hey

import android.content.Context
import android.graphics.*
import android.view.View
import kotlin.math.*

// Small hand-drawn accents orbit the two original headset characters.
class CallArt(context:Context):View(context){
    private val brush=Paint(Paint.ANTI_ALIAS_FLAG).apply{strokeJoin=Paint.Join.ROUND;strokeCap=Paint.Cap.ROUND}
    private val heart=Path().apply{
        moveTo(0f,9f);cubicTo(-22f,-4f,-7f,-16f,0f,-6f)
        cubicTo(7f,-16f,22f,-4f,0f,9f)
    }
    private val star=Path().apply{
        moveTo(0f,-12f);quadTo(1f,-1f,10f,0f);quadTo(1f,1f,0f,12f)
        quadTo(-1f,1f,-10f,0f);quadTo(-1f,-1f,0f,-12f)
    }
    private val ink=0xff1b1917.toInt()
    private val colors=intArrayOf(0xffff7590.toInt(),0xffffda40.toInt(),0xffbba4ff.toInt(),0xff69d6bb.toInt())
    var quiet=false
    override fun onDraw(c:Canvas){
        val animated=android.animation.ValueAnimator.areAnimatorsEnabled()
        val t=if(animated)(android.os.SystemClock.uptimeMillis()%120000)/1000f else 0f
        c.save()
        c.scale(width/360f,height/150f)
        for(i in 0..11){
            val side=if(i<6)1 else -1
            val k=i%6
            val x=if(side==1)23f else 337f
            c.save()
            c.translate(x+side*(k%2*34+4*sin(2*t+i)),23f+k*20+5*cos(2*t+i))
            c.rotate(14*sin(2*t+i))
            val scale=.75f+.16f*sin(t*3+i)
            c.scale(scale,scale)
            val path=if(i%3==0)heart else star
            brush.style=Paint.Style.FILL;brush.color=colors[i%4];c.drawPath(path,brush)
            brush.style=Paint.Style.STROKE;brush.strokeWidth=2.2f;brush.color=ink;c.drawPath(path,brush)
            c.restore()
        }
        brush.strokeWidth=3.5f
        for(i in -4..4){
            val h=if(quiet)1f else 2f+abs(sin(t*5+i))*(8-abs(i))
            brush.color=colors[abs(i)%4]
            c.drawLine(180f+6*i,137-h,180f+6*i,137+h,brush)
        }
        c.restore()
        if(animated&&isShown)postInvalidateDelayed(50)
    }
}
