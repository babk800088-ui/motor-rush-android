package ir.motorush.game

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import android.view.MotionEvent
import android.view.View
import android.os.SystemClock
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

class MotorRushView(context: Context) : View(context) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private var last = SystemClock.uptimeMillis()
    private var running = false
    private var gameOver = false
    private var lane = 1
    private var score = 0f
    private var speed = 0.55f
    private var distance = 0f
    private var boost = 1f
    private var wheelie = false
    private var spawn = 0f
    private val traffic = mutableListOf<Car>()
    private val colors = listOf(0xFFFFC857.toInt(), 0xFF42A5F5.toInt(), 0xFFEF5350.toInt(), 0xFFECEFF1.toInt())
    private data class Car(var lane: Int, var depth: Float, val color: Int)

    private fun color(c: Int) { p.color = c; p.style = Paint.Style.FILL }
    private fun rect(c: Canvas, l: Float, t: Float, r: Float, b: Float, col: Int) { color(col); c.drawRect(l,t,r,b,p) }
    private fun text(c: Canvas, s: String, x: Float, y: Float, size: Float, col: Int = 0xFFFFFFFF.toInt()) {
        color(col); p.textSize=size; p.typeface=Typeface.create("sans-serif-bold",Typeface.BOLD); c.drawText(s,x,y,p)
    }
    private fun roadX(w: Float, lane: Int, depth: Float): Float {
        val roadW = w * (0.18f + depth * 0.52f)
        val center = w/2f
        return center - roadW/2f + roadW*(lane+0.5f)/3f
    }

    override fun onDraw(c: Canvas) {
        super.onDraw(c)
        val w=width.toFloat(); val h=height.toFloat()
        if (w<=0 || h<=0) return
        val now=SystemClock.uptimeMillis()
        val dt=min(0.05f,(now-last)/1000f); last=now
        if (running && !gameOver) update(dt)
        drawScene(c,w,h)
        if (!running && !gameOver) drawIntro(c,w,h)
        if (gameOver) drawGameOver(c,w,h)
        postInvalidateOnAnimation()
    }

    private fun update(dt: Float) {
        val multiplier=if (boost>0f) 1.65f else 1f
        boost=max(0f,boost-dt*0.13f)
        distance += dt*speed*multiplier*100f
        score += dt*speed*multiplier*12f
        spawn -= dt
        if (spawn<=0f) {
            val l=Random.nextInt(0,3)
            traffic.add(Car(l,0.02f,colors.random()))
            spawn=max(0.48f,1.35f-speed*0.55f)
        }
        val iterator=traffic.iterator()
        while(iterator.hasNext()) {
            val car=iterator.next()
            car.depth += dt*(0.30f+speed*0.25f)*multiplier
            if (car.depth>0.88f && car.depth<0.98f && car.lane==lane) {
                gameOver=true; running=false
            }
            if(car.depth>1.1f) iterator.remove()
        }
        speed=min(1.6f,speed+dt*0.008f)
    }

    private fun drawScene(c: Canvas,w:Float,h:Float) {
        rect(c,0f,0f,w,h,0xFF79C7E8.toInt())
        rect(c,0f,h*0.36f,w,h,0xFF397A39.toInt())
        // distant hills
        color(0xFF2D633B.toInt())
        val hills=Path().apply { moveTo(0f,h*.43f); lineTo(w*.18f,h*.25f); lineTo(w*.38f,h*.43f); lineTo(w*.62f,h*.22f); lineTo(w*.83f,h*.43f); lineTo(w,h*.29f); lineTo(w,h*.5f); lineTo(0f,h*.5f); close() }
        c.drawPath(hills,p)
        // road trapezoid
        color(0xFF34383D.toInt())
        val road=Path().apply { moveTo(w*.42f,h*.34f); lineTo(w*.58f,h*.34f); lineTo(w*.94f,h); lineTo(w*.06f,h); close() }
        c.drawPath(road,p)
        // shoulders and lane markers
        val phase=(distance%34f)/34f
        for(i in 0..9) {
            val z=(i/10f+phase/10f)%1f
            val y=h*(.36f+z*.64f)
            val rw=w*(.16f+z*.72f)
            val x=w/2f
            val dashH=h*(.008f+z*.025f)
            rect(c,x-rw/2f,y,x-rw/2f+rw*.012f,y+dashH,0xFFFFD54F.toInt())
            rect(c,x+rw/2f-rw*.012f,y,x+rw/2f,y+dashH,0xFFFFD54F.toInt())
            for(div in 1..2) {
                val dx=x-rw/2f+rw*div/3f
                rect(c,dx-rw*.003f,y,dx+rw*.003f,y+dashH,0xFFDDDDDD.toInt())
            }
        }
        // roadside poles
        for(i in 0..5) {
            val z=((i/6f)+(distance%65f)/390f)%1f
            val y=h*(.37f+z*.63f); val x=w*.5f-w*(.23f+z*.42f)
            rect(c,x,y-h*(.07f+z*.06f),x+w*.008f*(.5f+z),y,0xFF4A3425.toInt())
            rect(c,w-x-w*.008f*(.5f+z),y-h*(.07f+z*.06f),w-x,y,0xFF4A3425.toInt())
        }
        // traffic
        traffic.sortedBy { it.depth }.forEach { car ->
            val z=car.depth; val x=roadX(w,car.lane,z); val y=h*(.36f+z*.64f)
            val cw=w*(.025f+z*.065f); val ch=h*(.035f+z*.09f)
            rect(c,x-cw/2,y-ch,x+cw/2,y,car.color)
            rect(c,x-cw*.34f,y-ch*.55f,x+cw*.34f,y-ch*.18f,0xFF263238.toInt())
            rect(c,x-cw*.48f,y-ch*.22f,x-cw*.34f,y,0xFFFF5252.toInt())
            rect(c,x+cw*.34f,y-ch*.22f,x+cw*.48f,y,0xFFFF5252.toInt())
        }
        drawBike(c,roadX(w,lane,.91f),h*.91f,w,h)
        // HUD
        rect(c,0f,0f,w,h*.13f,0x990B1724.toInt())
        text(c,"MOTOR RUSH",w*.035f,h*.075f,h*.045f,0xFFFFD54F.toInt())
        text(c,"امتیاز  ${score.toInt()}",w*.40f,h*.075f,h*.043f)
        text(c,"سرعت  ${(speed*160).toInt()}",w*.72f,h*.075f,h*.043f)
        // touch controls
        drawButton(c,w*.04f,h*.77f,w*.18f,h*.95f,"◀")
        drawButton(c,w*.82f,h*.77f,w*.96f,h*.95f,"▶")
        drawButton(c,w*.42f,h*.78f,w*.58f,h*.95f,"BOOST")
        if(wheelie) text(c,"WHEELIE!",w*.43f,h*.22f,h*.05f,0xFFFFD54F.toInt())
    }

    private fun drawBike(c:Canvas,x:Float,y:Float,w:Float,h:Float) {
        val bw=w*.105f; val bh=h*.19f
        color(0xFF111820.toInt()); c.drawOval(x-bw*.23f,y-bh*.10f,x+bw*.23f,y+bh*.10f,p)
        color(0xFFDA3038.toInt())
        val body=Path().apply { moveTo(x-bw*.48f,y-bh*.25f); lineTo(x-bw*.2f,y-bh*.8f); lineTo(x+bw*.22f,y-bh*.72f); lineTo(x+bw*.48f,y-bh*.2f); lineTo(x+bw*.15f,y); lineTo(x-bw*.35f,y); close() }
        c.drawPath(body,p)
        color(0xFF20252B.toInt()); c.drawCircle(x,y-bh*.72f,bw*.18f,p)
        rect(c,x-bw*.52f,y-bh*.22f,x-bw*.32f,y-bh*.12f,0xFFBFC8D0.toInt())
        rect(c,x+bw*.32f,y-bh*.22f,x+bw*.52f,y-bh*.12f,0xFFBFC8D0.toInt())
    }

    private fun drawButton(c:Canvas,l:Float,t:Float,r:Float,b:Float,label:String) {
        color(0xAA101820.toInt()); c.drawRoundRect(l,t,r,b,18f,18f,p)
        text(c,label,(l+r)/2f-label.length*12f,(t+b)/2f+12f,min(height*.055f,44f),0xFFFFFFFF.toInt())
    }
    private fun drawIntro(c:Canvas,w:Float,h:Float) {
        rect(c,w*.23f,h*.28f,w*.77f,h*.72f,0xDD101820.toInt())
        text(c,"موتورباز",w*.42f,h*.40f,h*.09f,0xFFFFD54F.toInt())
        text(c,"سبقت بگیر، ویلی برو و رکورد بزن!",w*.31f,h*.50f,h*.045f)
        text(c,"برای شروع صفحه را لمس کن",w*.37f,h*.62f,h*.04f,0xFFB0BEC5.toInt())
    }
    private fun drawGameOver(c:Canvas,w:Float,h:Float) {
        rect(c,w*.25f,h*.25f,w*.75f,h*.76f,0xEE101820.toInt())
        text(c,"پایان مسابقه",w*.39f,h*.40f,h*.075f,0xFFFF5252.toInt())
        text(c,"امتیاز: ${score.toInt()}",w*.42f,h*.51f,h*.05f)
        text(c,"برای بازی دوباره لمس کن",w*.34f,h*.64f,h*.04f,0xFFFFD54F.toInt())
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        if(e.action==MotionEvent.ACTION_DOWN) {
            val x=e.x/width; val y=e.y/height
            if(!running && !gameOver) { running=true; return true }
            if(gameOver) { reset(); return true }
            when {
                x<.25f -> lane=max(0,lane-1)
                x>.75f -> lane=min(2,lane+1)
                x in .35f.. .65f -> { boost=1f; wheelie=true; postDelayed({wheelie=false},900) }
                else -> { wheelie=!wheelie }
            }
            return true
        }
        return true
    }
    private fun reset() {
        score=0f; speed=.55f; distance=0f; boost=1f; lane=1; traffic.clear(); spawn=0f; gameOver=false; running=true
    }
}
