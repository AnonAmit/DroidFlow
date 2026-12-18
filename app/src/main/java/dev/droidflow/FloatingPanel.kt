package dev.droidflow

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.*
import android.graphics.drawable.GradientDrawable
import android.text.*
import android.view.*
import android.view.inputmethod.*
import android.widget.*
import dev.droidflow.core.*
import kotlin.math.*

private const val RED = 0xffff4039.toInt()
private const val INK = 0xff141415.toInt()
private const val LIGHT = 0xffb8b8ba.toInt()
private fun Context.dp(n: Int) = (resources.displayMetrics.density*n).roundToInt()
private fun pill(color: Int, border: Boolean = false) = GradientDrawable().apply {
    setColor(color)
    cornerRadius=1000f
    if (border) setStroke(2,0xff444446.toInt())
}

/** A tiny dotted sphere. Its equator rotates while working and becomes a level meter for voice. */
internal class SignalBall(context: Context) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    var phase = Phase.Idle
        set(value) { if (field != value) { field=value; invalidate() } }
    var listening = false
        set(value) { field=value; invalidate() }
    var level = 0f
    var previewTime: Float? = null
    override fun onDraw(canvas: Canvas) {
        val motion = ValueAnimator.areAnimatorsEnabled()
        val t = previewTime ?: if (motion) (android.os.SystemClock.uptimeMillis()%60000L)/1000f else 0f
        val wave = phase == Phase.Listening
        val moving = phase in listOf(Phase.Observing,Phase.Planning,Phase.Executing,Phase.Verifying)
        val pulse = sin(t*PI*2).toFloat()
        canvas.save()
        canvas.translate(width/2f,height/2f)
        val scale = min(width,height)/52f
        canvas.scale(scale,scale)
        paint.style=Paint.Style.FILL
        paint.color=0xff242425.toInt()
        canvas.drawCircle(0f,0f,21f,paint)
        paint.style=Paint.Style.STROKE
        paint.strokeWidth=1.4f
        paint.strokeCap=Paint.Cap.ROUND
        paint.color=if (phase==Phase.Paused) LIGHT else RED
        if (moving || wave) canvas.drawArc(-21f,-21f,21f,21f,t*180,92+22*pulse,false,paint)
        if (phase==Phase.Completed) {
            paint.color=Color.WHITE
            paint.strokeWidth=2.7f
            canvas.drawLine(-8f,0f,-2f,6f,paint)
            canvas.drawLine(-2f,6f,9f,-6f,paint)
        } else if (wave || phase==Phase.Paused) {
            for (i in -3..3) {
                if (!wave && abs(i)!=1) continue
                val h=if(wave) 1.3f+(4-abs(i))*(0.45f+2.25f*level.coerceIn(0f,1f))*
                    (0.55f+0.45f*sin(t*9f+i*1.85f)) else 7f
                paint.strokeWidth=if(wave) 2.3f else 3.1f
                paint.color=if(wave && i==0) RED else Color.WHITE
                canvas.drawLine(i*3.5f,-h,i*3.5f,h,paint)
            }
        } else {
            canvas.rotate(if(moving) 26+t*45 else 26f)
            val r=15f + if(moving) pulse*0.7f else 0f
            paint.style=Paint.Style.FILL
            for (j in -5..5) {
                val a=j*0.278f
                for (i in -5..5) {
                    val b=i*0.28f
                    val z=cos(a)*cos(b)
                    val x=r*sin(b)*cos(a)
                    val y=r*sin(a)+sin(2*b+t*if(moving) 4 else 0)*z*2.5f
                    paint.color=if(j==0) RED else Color.WHITE
                    paint.alpha=if(j==0) 255 else (72+180*z).roundToInt()
                    canvas.drawCircle(x,y,if(j==0) 1.35f else 0.47f+0.73f*z,paint)
                }
            }
        }
        canvas.restore()
        if (listening) {
            paint.style=Paint.Style.FILL
            paint.color=INK
            canvas.drawCircle(width*.82f,height*.21f,5.5f*scale,paint)
            paint.color=RED
            canvas.drawCircle(width*.82f,height*.21f,3.4f*scale,paint)
        }
        if (previewTime==null && motion && (moving || wave)) postInvalidateDelayed(33)
    }
}

internal class Capsule @JvmOverloads constructor(context: Context, private val stop: () -> Unit = {}) : LinearLayout(context) {
    val ball=SignalBall(context)
    private val heading=TextView(context).apply {
        textSize=10f
        typeface=Typeface.MONOSPACE
        letterSpacing=.075f
        setTextColor(LIGHT)
        maxLines=1
    }
    private val line=TextView(context).apply {
        textSize=14f
        setTextColor(Color.WHITE)
        typeface=Typeface.create("sans-serif-medium",Typeface.NORMAL)
        maxLines=2
        ellipsize=TextUtils.TruncateAt.END
    }
    val caption=LinearLayout(context).apply {
        orientation=VERTICAL
        gravity=Gravity.CENTER_VERTICAL
        setPadding(context.dp(4),context.dp(6),context.dp(8),context.dp(6))
        addView(heading)
        addView(line)
    }
    private val emergency=Button(context).apply {
        text="Stop"
        isAllCaps=false
        textSize=13f
        minWidth=0
        minimumWidth=0
        setPadding(0,0,0,0)
        setTextColor(Color.WHITE)
        background=pill(0xffc32a25.toInt())
        filterTouchesWhenObscured=true
        setOnClickListener { stop() }
    }
    init {
        orientation=HORIZONTAL
        gravity=Gravity.CENTER_VERTICAL
        background=pill(INK,true)
        addView(ball,LayoutParams(context.dp(52),context.dp(52)))
        addView(caption,LayoutParams(0,-2,1f))
        addView(emergency,LayoutParams(context.dp(54),context.dp(48)).apply { marginEnd=context.dp(4) })
    }
    fun bind(live: Live, mic: Boolean, local: Boolean, running: Boolean, compact: Boolean=false, animate: Boolean=true) {
        val state=live.phase
        ball.phase=state
        ball.listening=mic
        emergency.visibility=if(running || mic) VISIBLE else GONE
        caption.visibility=if(compact) GONE else VISIBLE
        val title=when(state) {
            Phase.Idle -> "READY"
            Phase.Listening -> "LISTENING"
            Phase.AwaitingConfirmation -> "REVIEW"
            Phase.Paused -> "PAUSED"
            Phase.Completed -> "DONE"
            Phase.Failed -> "STOPPED"
            Phase.Cancelled -> "CANCELLED"
            else -> "STEP %02d".format(live.count+1)
        }
        heading.text="$title  ·  "+if(local) "LOCAL" else "CLOUD"
        if (line.text.toString()!=live.message) {
            line.text=live.message
            if(animate && isAttachedToWindow && state!=Phase.Listening) {
                line.animate().cancel()
                line.alpha=.45f
                line.translationY=context.dp(3).toFloat()
                line.animate().alpha(1f).translationY(0f).setDuration(155).start()
            }
        }
        ball.contentDescription=when {
            state==Phase.Paused -> "Resume task"
            running -> "Pause task"
            else -> "DroidFlow commands"
        }
    }
}

/** Only the command editor takes focus. It collapses before any screen is read. */
internal class FloatingPanel(
    private val context: Context, private val pause: () -> Unit, stop: () -> Unit,
    private val approve: () -> Unit, private val send: (String) -> Unit,
    private val voice: () -> Unit, private val end: () -> Unit
) {
    private val wm=context.getSystemService(WindowManager::class.java)
    private val input=context.getSystemService(InputMethodManager::class.java)
    private fun dp(n: Int)=context.dp(n)
    private val display get()=context.resources.displayMetrics
    private val baseFlags=WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or WindowManager.LayoutParams.FLAG_SECURE
    private val params=WindowManager.LayoutParams(dp(52),-2,WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
        baseFlags or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,PixelFormat.TRANSLUCENT).apply {
        gravity=Gravity.TOP or Gravity.START
        x=dp(12); y=dp(82)
        softInputMode=WindowManager.LayoutParams.SOFT_INPUT_ADJUST_PAN
        title="DroidFlow"
    }
    private val box=LinearLayout(context).apply {
        orientation=LinearLayout.VERTICAL
        elevation=dp(6).toFloat()
        layoutDirection=View.LAYOUT_DIRECTION_LTR
        filterTouchesWhenObscured=true
    }
    private val header=Capsule(context,stop)
    private val sheet=LinearLayout(context).apply {
        orientation=LinearLayout.VERTICAL
        background=pill(INK,true).apply { cornerRadius=dp(24).toFloat() }
        setPadding(dp(12),dp(10),dp(12),dp(10))
    }
    private val detail=TextView(context).apply { textSize=15f; setTextColor(Color.WHITE); setPadding(dp(6),dp(4),dp(6),dp(8)) }
    private val scroller=object : ScrollView(context) {
        override fun onMeasure(widthMeasureSpec: Int,heightMeasureSpec: Int) {
            super.onMeasure(widthMeasureSpec,MeasureSpec.makeMeasureSpec(displayMetricsHeight()/4,MeasureSpec.AT_MOST))
        }
        private fun displayMetricsHeight()=resources.displayMetrics.heightPixels
    }
    private val editor=EditText(context).apply {
        hint="Open Calculator…"
        setTextColor(Color.WHITE)
        setHintTextColor(LIGHT)
        textSize=17f
        maxLines=3
        filters=arrayOf(InputFilter.LengthFilter(500))
        inputType=InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
        imeOptions=EditorInfo.IME_ACTION_SEND or EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING
        setOnEditorActionListener { _,action,_ ->
            if(action==EditorInfo.IME_ACTION_SEND) { submit(); true } else false
        }
    }
    private val controls=LinearLayout(context)
    private var right=true
    private var expanded=false
    val attached get()=box.isAttachedToWindow && box.isShown
    val editing get()=expanded
    val isPaused get()=current.phase==Phase.Paused
    private var running=false
    private var mic=false
    private var local=true
    private var session=false
    private var question: String?=null
    private var current=Live(Phase.Idle,"Tap to give a command")
    private var compact=false
    private val expire=Runnable {
        if (!session) hide() else if (!expanded && !running) {
            current=Live(if(mic) Phase.Listening else Phase.Idle,if(mic) "Say a command" else "Tap to give a command")
            compact=!mic
            render()
        }
    }
    init {
        box.addView(header,LinearLayout.LayoutParams(-1,-2))
        box.addView(sheet,LinearLayout.LayoutParams(-1,-2).apply { topMargin=dp(5) })
        sheet.addView(scroller.apply { addView(detail) })
        sheet.addView(editor)
        sheet.addView(controls)
        val click=View.OnClickListener {
            when {
                question!=null -> Unit
                running -> pause()
                session -> { expanded=!expanded; render() }
                else -> hide()
            }
        }
        header.ball.setOnClickListener(click)
        header.caption.setOnClickListener(click)
        var x=0f; var y=0f; var left=0; var top=0; var moved=false
        val gesture=View.OnTouchListener { v,e ->
            when(e.actionMasked) {
                MotionEvent.ACTION_DOWN -> { x=e.rawX; y=e.rawY; left=params.x; top=params.y; moved=false }
                MotionEvent.ACTION_MOVE -> {
                    val dx=e.rawX-x; val dy=e.rawY-y
                    if(abs(dx)+abs(dy)>dp(7)) moved=true
                    if(moved) {
                        params.x=(left+dx.toInt()).coerceIn(0,max(0,display.widthPixels-params.width))
                        params.y=(top+dy.toInt()).coerceIn(0,max(0,display.heightPixels-box.height-dp(60)))
                        update()
                    }
                }
                MotionEvent.ACTION_UP -> if(!moved) v.performClick() else {
                    right=params.x+params.width/2>display.widthPixels/2
                    dock()
                }
                MotionEvent.ACTION_CANCEL -> dock()
            }
            true
        }
        header.ball.setOnTouchListener(gesture)
        header.caption.setOnTouchListener(gesture)
    }
    private fun button(text: String, primary: Boolean=false, click: () -> Unit) {
        controls.addView(Button(context).apply {
            isAllCaps=false
            this.text=text
            textSize=14f
            setTextColor(if(primary) Color.BLACK else Color.WHITE)
            setPadding(0,0,0,0)
            background=pill(if(primary) Color.WHITE else 0xff333335.toInt())
            filterTouchesWhenObscured=true
            setOnClickListener { click() }
        },LinearLayout.LayoutParams(0,dp(48),1f).apply { setMargins(dp(2),0,dp(2),0) })
    }
    private fun submit() {
        val text=editor.text.toString().trim()
        if(text.isEmpty()) return
        expanded=false
        render()
        send(text)
    }
    fun level(rms: Float) { header.ball.level=rms }
    fun show(live: Live, question: String?, local: Boolean, mic: Boolean, session: Boolean, running: Boolean) {
        if (expanded && !running && live.phase==Phase.Listening) return
        this.current=live; this.question=question; this.local=local; this.mic=mic
        this.session=session; this.running=running
        compact=false
        expanded=false
        render()
    }
    private fun dock() {
        params.x=if(right) max(dp(8),display.widthPixels-params.width-dp(12)) else dp(12)
        update()
    }
    private fun update() {
        if(box.parent!=null) wm.updateViewLayout(box,params)
    }
    private fun render() {
        box.removeCallbacks(expire)
        val prompt=question!=null
        val edit=expanded && !prompt
        val full=prompt || edit || current.message.contains('\n')
        val wasEditing=editor.hasFocus()
        val mini=compact && !full && !mic && !running
        header.bind(current,mic,local,running,mini)
        sheet.visibility=if(full) View.VISIBLE else View.GONE
        detail.visibility=if(edit) View.GONE else View.VISIBLE
        scroller.scrollTo(0,0)
        detail.text=question ?: current.message
        editor.visibility=if(edit) View.VISIBLE else View.GONE
        controls.removeAllViews()
        if(prompt) button("Allow once",true) { approve() }
        if(edit) {
            button("End") { end() }
            button(if(mic) "Mute" else "Voice") { expanded=false; render(); voice() }
            button("Run",true) { submit() }
        } else {
            if(wasEditing) input.hideSoftInputFromWindow(editor.windowToken,0)
            editor.text.clear()
            editor.clearFocus()
        }
        val old=params.width
        params.width=min(display.widthPixels-dp(24),dp(when { full -> 324; mini -> 52; mic || running -> 268; else -> 226 }))
        params.flags=baseFlags or (if(edit) 0 else WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE)
        params.y=min(params.y,max(dp(8),display.heightPixels-(if(full) dp(315) else dp(146))))
        if (box.parent==null) wm.addView(box,params)
        dock()
        if(old!=params.width) {
            box.pivotX=if(right) params.width.toFloat() else 0f
            box.animate().cancel()
            box.scaleX=.88f; box.alpha=.75f
            box.animate().scaleX(1f).alpha(1f).setDuration(190).start()
        }
        if(edit) {
            editor.requestFocus()
            editor.post { if(expanded) input.showSoftInput(editor,InputMethodManager.SHOW_IMPLICIT) }
        }
        if(!running && !expanded && current.phase!=Phase.Listening && !mini)
            box.postDelayed(expire,if(!session || full) 8000L else 3200L)
    }
    fun hide() {
        box.removeCallbacks(expire)
        expanded=false
        editor.text.clear()
        if(box.parent!=null) runCatching { wm.removeViewImmediate(box) }
    }
}
