package ir.motorush.game

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.view.MotionEvent
import android.view.View
import android.os.SystemClock
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

class MotorRushView(context: Context) : View(context) {
    private enum class Screen { MENU, PLAYING, PAUSED, GARAGE, RESULT }
    private data class Traffic(var lane:Int, var z:Float, val color:Int, val truck:Boolean=false)
    private data class Pickup(var lane:Int, var z:Float)
    private val prefs=context.getSharedPreferences("motor_rush_save",Context.MODE_PRIVATE)
    private val p=Paint(Paint.ANTI_ALIAS_FLAG)
    private var screen=Screen.MENU
    private var last=SystemClock.uptimeMillis()
    private var lane=1
    private var score=0
    private var coins= prefs.getInt("coins",0)
    private var best=prefs.getInt("best",0)
    private var selectedBike=prefs.getInt("bike",0)
    private var unlocked=prefs.getInt("unlocked",0)
    private var distance=0f
    private var speed=.52f
    private var boost=0f
    private var shield=0f
    private var wheelie=0f
    private var spawn=0f
    private var pickupSpawn=2f
    private var nearMisses=0
    private var collected=0
    private var missionProgress=0
    private var roadScroll=0f
    private var resultCoins=0
    private var resultText="تصادف کردی!"
    private val traffic= mutableListOf<Traffic>()
    private val pickups= mutableListOf<Pickup>()
    private val bikePrices=intArrayOf(0,250,600,1200,2200)
    private val bikeNames=arrayOf("استریت ۱۵۰","اسپرت ۲۵۰","نیکد ۴۰۰","سوپراسپرت","هایپر ۱۰۰۰")
    private val bikeColors=intArrayOf(0xFFE53935.toInt(),0xFF29B6F6.toInt(),0xFFFFB300.toInt(),0xFFAB47BC.toInt(),0xFFEEEEEE.toInt())
    private val carColors=intArrayOf(0xFFFFC857.toInt(),0xFF42A5F5.toInt(),0xFFEF5350.toInt(),0xFFECEFF1.toInt(),0xFF66BB6A.toInt())
    private val dark=0xFF101820.toInt()
    private val gold=0xFFFFD54F.toInt()

    private fun fill(c:Canvas,color:Int){p.color=color;p.style=Paint.Style.FILL}
    private fun rect(c:Canvas,l:Float,t:Float,r:Float,b:Float,color:Int,rad:Float=0f){
        fill(c,color); if(rad>0)c.drawRoundRect(l,t,r,b,rad,rad,p) else c.drawRect(l,t,r,b,p)
    }
    private fun label(c:Canvas,s:String,x:Float,y:Float,size:Float,color:Int=0xFFFFFFFF.toInt(),center:Boolean=false){
        fill(c,color);p.textSize=size;p.typeface=Typeface.create("sans-serif",Typeface.BOLD)
        if(center)p.textAlign=Paint.Align.CENTER else p.textAlign=Paint.Align.LEFT
        c.drawText(s,x,y,p);p.textAlign=Paint.Align.LEFT
    }
    private fun button(c:Canvas,r:RectF,title:String,active:Boolean=true){
        rect(c,r.left,r.top,r.right,r.bottom,if(active)0xEE172633.toInt() else 0xAA333333.toInt(),r.height()*.22f)
        fill(c,if(active)gold else 0xFF9E9E9E.toInt());p.style=Paint.Style.STROKE;p.strokeWidth=2.5f;c.drawRoundRect(r,r.height()*.22f,r.height()*.22f,p);p.style=Paint.Style.FILL
        label(c,title,r.centerX(),r.centerY()+r.height()*.13f,min(r.height()*.34f,32f),0xFFFFFFFF.toInt(),true)
    }
    private fun roadX(w:Float,l:Int,z:Float):Float {
        val rw=w*(.16f+z*.70f)
        return w/2-rw/2+rw*(l+.5f)/3f
    }

    override fun onDraw(c:Canvas){
        super.onDraw(c)
        val now=SystemClock.uptimeMillis();val dt=min(.05f,(now-last)/1000f);last=now
        if(screen==Screen.PLAYING)update(dt)
        drawBackground(c,width.toFloat(),height.toFloat())
        when(screen){
            Screen.MENU->drawMenu(c)
            Screen.GARAGE->drawGarage(c)
            Screen.PLAYING->drawRace(c)
            Screen.PAUSED-> {drawRace(c);drawPause(c)}
            Screen.RESULT-> {drawRace(c);drawResult(c)}
        }
        postInvalidateOnAnimation()
    }

    private fun update(dt:Float){
        val mult=if(boost>0)1.55f else 1f
        boost=max(0f,boost-dt*.42f);shield=max(0f,shield-dt);wheelie=max(0f,wheelie-dt)
        speed=min(1.65f,speed+dt*.006f)
        distance+=dt*speed*mult*105f;roadScroll+=dt*speed*mult
        score+=(dt*speed*mult*16).toInt().coerceAtLeast(1)
        spawn-=dt
        if(spawn<=0){traffic.add(Traffic(Random.nextInt(3),.02f,carColors.random(),Random.nextFloat()<.18f));spawn=max(.43f,1.35f-speed*.55f)}
        pickupSpawn-=dt
        if(pickupSpawn<=0){pickups.add(Pickup(Random.nextInt(3),.02f));pickupSpawn=2.1f+Random.nextFloat()*1.8f}
        val it=traffic.iterator()
        while(it.hasNext()){
            val v=it.next();val old=v.z;v.z+=dt*(.31f+speed*.28f)*mult
            if(v.lane==lane && v.z in .83f..1.02f){
                if(shield>0){shield=0f;it.remove();continue}
                finish("با مانع برخورد کردی");return
            }
            if(v.lane==lane && old<.78f && v.z>=.78f)nearMisses++
            if(v.z>1.12f)it.remove()
        }
        val pi=pickups.iterator()
        while(pi.hasNext()){
            val item=pi.next();item.z+=dt*(.31f+speed*.28f)*mult
            if(item.lane==lane && item.z in .82f..1.02f){collected++;coins++;missionProgress++;pi.remove()}
            else if(item.z>1.1f)pi.remove()
        }
    }

    private fun finish(message:String){
        screen=Screen.RESULT;resultText=message;resultCoins=collected
        best=max(best,score);prefs.edit().putInt("best",best).putInt("coins",coins).apply()
    }
    private fun startRace(){
        lane=1;score=0;distance=0f;speed=.52f;boost=0f;shield=0f;wheelie=0f;spawn=.5f;pickupSpawn=1.5f
        nearMisses=0;collected=0;traffic.clear();pickups.clear();screen=Screen.PLAYING;last=SystemClock.uptimeMillis()
    }
    private fun drawBackground(c:Canvas,w:Float,h:Float){
        rect(c,0f,0f,w,h,0xFF78C9E8.toInt())
        rect(c,0f,h*.34f,w,h,0xFF3D843F.toInt())
        fill(c,0xFF2E6740.toInt())
        val hill=Path().apply{moveTo(0f,h*.43f);lineTo(w*.14f,h*.24f);lineTo(w*.31f,h*.41f);lineTo(w*.55f,h*.20f);lineTo(w*.78f,h*.41f);lineTo(w*.93f,h*.26f);lineTo(w,h*.4f);lineTo(w,h*.5f);lineTo(0f,h*.5f);close()}
        c.drawPath(hill,p)
        fill(c,0xFF343A40.toInt())
        val road=Path().apply{moveTo(w*.42f,h*.34f);lineTo(w*.58f,h*.34f);lineTo(w*.97f,h);lineTo(w*.03f,h);close()};c.drawPath(road,p)
        val phase=roadScroll%1f
        for(i in 0..12){
            val z=(i/13f+phase/13f)%1f;val y=h*(.35f+z*.65f);val rw=w*(.16f+z*.70f)
            rect(c,w/2-rw/2,y,w/2-rw/2+rw*.014f,y+h*(.006f+z*.016f),gold)
            rect(c,w/2+rw/2-rw*.014f,y,w/2+rw/2,y+h*(.006f+z*.016f),gold)
            for(div in 1..2){val x=w/2-rw/2+rw*div/3f;rect(c,x-rw*.003f,y,x+rw*.003f,y+h*(.006f+z*.016f),0xFFECEFF1.toInt())}
        }
        for(i in 0..7){
            val z=((i/8f)+(roadScroll%7f)/56f)%1f;val y=h*(.36f+z*.64f);val side=w*(.23f+z*.43f);val trunk=w*(.004f+z*.008f)
            rect(c,w/2-side,y-h*(.055f+z*.06f),w/2-side+trunk,y,0xFF5D4037.toInt())
            fill(c,0xFF1F6D35.toInt());c.drawCircle(w/2-side,y-h*(.07f+z*.06f),w*(.012f+z*.025f),p)
            rect(c,w/2+side-trunk,y-h*(.055f+z*.06f),w/2+side,y,0xFF5D4037.toInt())
            fill(c,0xFF1F6D35.toInt());c.drawCircle(w/2+side,y-h*(.07f+z*.06f),w*(.012f+z*.025f),p)
        }
    }

    private fun drawRace(c:Canvas){
        val w=width.toFloat();val h=height.toFloat()
        traffic.sortedBy{it.z}.forEach{v->
            val x=roadX(w,v.lane,v.z);val y=h*(.36f+v.z*.64f);val cw=w*(.026f+v.z*.068f);val ch=h*(if(v.truck).13f else .09f)*(0.4f+v.z)
            rect(c,x-cw/2,y-ch,x+cw/2,y,v.color,4f)
            rect(c,x-cw*.34f,y-ch*.72f,x+cw*.34f,y-ch*.24f,0xFF263238.toInt(),3f)
            rect(c,x-cw*.48f,y-ch*.2f,x-cw*.34f,y,0xFFFF5252.toInt())
            rect(c,x+cw*.34f,y-ch*.2f,x+cw*.48f,y,0xFFFF5252.toInt())
            rect(c,x-cw*.42f,y-ch*.08f,x-cw*.2f,y,0xFFFFE082.toInt())
            rect(c,x+cw*.2f,y-ch*.08f,x+cw*.42f,y,0xFFFFE082.toInt())
        }
        pickups.forEach{item->
            val x=roadX(w,item.lane,item.z);val y=h*(.36f+item.z*.64f);val r=w*(.008f+item.z*.014f)
            fill(c,gold);c.drawCircle(x,y-r,r,p);label(c,"$",x,y+r*.35f,r*1.1f,dark,true)
        }
        drawBike(c,roadX(w,lane,.91f),h*.91f,w,h)
        // HUD and controls
        rect(c,0f,0f,w,h*.13f,0xCC0B1724.toInt())
        label(c,"MOTOR RUSH",w*.025f,h*.075f,h*.045f,gold)
        label(c,"امتیاز: $score",w*.39f,h*.075f,h*.04f,0xFFFFFFFF.toInt(),true)
        label(c,"سکه: $coins",w*.73f,h*.075f,h*.04f,0xFFFFE082.toInt())
        button(c,RectF(w*.025f,h*.78f,w*.17f,h*.96f),"◀")
        button(c,RectF(w*.83f,h*.78f,w*.975f,h*.96f),"▶")
        button(c,RectF(w*.41f,h*.80f,w*.59f,h*.96f),"BOOST")
        button(c,RectF(w*.90f,h*.15f,w*.98f,h*.27f),"Ⅱ")
        if(wheelie>0)label(c,"WHEELIE!",w*.5f,h*.25f,h*.05f,gold,true)
        if(boost>0)label(c,"TURBO!",w*.5f,h*.34f,h*.04f,0xFFFF8A65.toInt(),true)
        if(shield>0)label(c,"SHIELD",w*.5f,h*.40f,h*.035f,0xFF80DEEA.toInt(),true)
    }

    private fun drawBike(c:Canvas,x:Float,y:Float,w:Float,h:Float){
        val bw=w*.105f;val bh=h*.19f
        fill(c,0xFF101418.toInt());c.drawOval(x-bw*.23f,y-bh*.10f,x+bw*.23f,y+bh*.10f,p)
        fill(c,bikeColors[selectedBike]);val body=Path().apply{
            if(wheelie>0){moveTo(x-bw*.45f,y-bh*.45f);lineTo(x-bw*.18f,y-bh*.95f);lineTo(x+bw*.3f,y-bh*.72f);lineTo(x+bw*.5f,y-bh*.28f);lineTo(x+bw*.1f,y);lineTo(x-bw*.35f,y);close()}
            else{moveTo(x-bw*.48f,y-bh*.25f);lineTo(x-bw*.2f,y-bh*.8f);lineTo(x+bw*.22f,y-bh*.72f);lineTo(x+bw*.48f,y-bh*.2f);lineTo(x+bw*.15f,y);lineTo(x-bw*.35f,y);close()}
        };c.drawPath(body,p)
        fill(c,0xFF20252B.toInt());c.drawCircle(x,y-bh*.72f,bw*.18f,p)
        rect(c,x-bw*.52f,y-bh*.22f,x-bw*.32f,y-bh*.12f,0xFFCFD8DC.toInt())
        rect(c,x+bw*.32f,y-bh*.22f,x+bw*.52f,y-bh*.12f,0xFFCFD8DC.toInt())
        fill(c,0xFFFFF59D.toInt());c.drawCircle(x,y-bh*.24f,bw*.055f,p)
    }

    private fun panel(c:Canvas,title:String,subtitle:String){
        val w=width.toFloat();val h=height.toFloat()
        rect(c,w*.20f,h*.12f,w*.80f,h*.88f,0xEE101820.toInt(),22f)
        label(c,title,w*.5f,h*.27f,h*.085f,gold,true)
        label(c,subtitle,w*.5f,h*.36f,h*.038f,0xFFCFD8DC.toInt(),true)
    }
    private fun drawMenu(c:Canvas){
        val w=width.toFloat();val h=height.toFloat()
        panel(c,"موتورباز","مسابقه بده، سکه جمع کن، موتور بخر!")
        label(c,"بهترین رکورد: $best",w*.5f,h*.45f,h*.04f,0xFFFFFFFF.toInt(),true)
        label(c,"موجودی: $coins سکه",w*.5f,h*.52f,h*.04f,0xFFFFE082.toInt(),true)
        button(c,RectF(w*.34f,h*.59f,w*.66f,h*.72f),"شروع مسابقه")
        button(c,RectF(w*.34f,h*.75f,w*.66f,h*.85f),"گاراژ موتور")
    }
    private fun drawPause(c:Canvas){
        val w=width.toFloat();val h=height.toFloat()
        rect(c,w*.3f,h*.28f,w*.7f,h*.72f,0xEE101820.toInt(),20f)
        label(c,"بازی متوقف شد",w*.5f,h*.42f,h*.06f,gold,true)
        button(c,RectF(w*.38f,h*.50f,w*.62f,h*.62f),"ادامه")
    }
    private fun drawResult(c:Canvas){
        val w=width.toFloat();val h=height.toFloat()
        rect(c,w*.25f,h*.22f,w*.75f,h*.80f,0xEE101820.toInt(),20f)
        label(c,"پایان مسابقه",w*.5f,h*.34f,h*.07f,0xFFFF6E6E.toInt(),true)
        label(c,resultText,w*.5f,h*.43f,h*.035f,0xFFFFFFFF.toInt(),true)
        label(c,"امتیاز: $score   |   رکورد: $best",w*.5f,h*.52f,h*.035f,0xFFFFFFFF.toInt(),true)
        label(c,"سکه‌های این دور: $resultCoins",w*.5f,h*.59f,h*.035f,gold,true)
        button(c,RectF(w*.34f,h*.65f,w*.66f,h*.75f),"دوباره بازی کن")
    }
    private fun drawGarage(c:Canvas){
        val w=width.toFloat();val h=height.toFloat()
        panel(c,"گاراژ","موتور بعدی را انتخاب یا آزاد کن")
        val i=selectedBike
        drawBike(c,w*.5f,h*.52f,w,h)
        label(c,bikeNames[i],w*.5f,h*.63f,h*.05f,0xFFFFFFFF.toInt(),true)
        val price=bikePrices[i]
        val unlockedBike=i<=unlocked
        label(c,if(unlockedBike)"آزاد شده" else "قیمت: $price سکه",w*.5f,h*.70f,h*.035f,if(unlockedBike)0xFF81C784.toInt() else gold,true)
        button(c,RectF(w*.23f,h*.75f,w*.38f,h*.85f),"قبلی")
        button(c,RectF(w*.40f,h*.75f,w*.60f,h*.85f),if(unlockedBike)"انتخاب" else "خرید")
        button(c,RectF(w*.62f,h*.75f,w*.77f,h*.85f),"بعدی")
        button(c,RectF(w*.40f,h*.87f,w*.60f,h*.95f),"بازگشت")
    }

    override fun onTouchEvent(e:MotionEvent):Boolean{
        if(e.action!=MotionEvent.ACTION_DOWN)return true
        val x=e.x/width;val y=e.y/height
        when(screen){
            Screen.MENU->when{
                y in .56f.. .74f->startRace()
                y in .74f.. .88f->screen=Screen.GARAGE
            }
            Screen.GARAGE->when{
                y in .73f.. .87f && x<.40f->selectedBike=max(0,selectedBike-1)
                y in .73f.. .87f && x>.60f->selectedBike=min(4,selectedBike+1)
                y in .73f.. .87f && x in .40f.. .60f->{
                    if(selectedBike<=unlocked){prefs.edit().putInt("bike",selectedBike).apply()}
                    else if(selectedBike==unlocked+1 && coins>=bikePrices[selectedBike]){
                        coins-=bikePrices[selectedBike];unlocked=selectedBike
                        prefs.edit().putInt("coins",coins).putInt("unlocked",unlocked).putInt("bike",selectedBike).apply()
                    }
                }
                y>.86f->screen=Screen.MENU
            }
            Screen.PLAYING->when{
                x>.88f && y<.30f->screen=Screen.PAUSED
                x<.25f->lane=max(0,lane-1)
                x>.75f->lane=min(2,lane+1)
                x in .38f.. .62f && y>.72f->{boost=1.6f;wheelie=.8f}
                else->{wheelie=.7f}
            }
            Screen.PAUSED->{if(y>.45f)screen=Screen.PLAYING}
            Screen.RESULT->{if(y>.60f)startRace() else screen=Screen.MENU}
        }
        invalidate();return true
    }
}
