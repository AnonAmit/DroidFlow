package dev.droidflow.calculator

import android.app.Activity
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.widget.*
import java.math.BigInteger

/** Standalone integer calculator for emulators without an accessible calculator. No agent APIs. */
class CalculatorActivity : Activity() {
    private var entry="0"
    private var left: BigInteger?=null
    private var op=""
    private var replace=true
    private fun press(key:String): String {
        when(key) {
            "AC" -> { entry="0";left=null;op="";replace=true }
            "+","−","×" -> {
                if(left!=null && !replace) press("=")
                left=entry.toBigInteger()
                op=key
                replace=true
            }
            "=" -> {
                val a=left ?: return entry
                val b=entry.toBigInteger()
                entry=when(op) { "+" -> a+b; "−" -> a-b; else -> a*b }.toString()
                op=""
                left=null
                replace=true
            }
            else -> {
                if(replace || entry=="0") entry=key else if(entry.length<12) entry+=key
                replace=false
            }
        }
        return if(left==null) entry else left.toString()+op+if(replace) "" else entry
    }
    override fun onCreate(state:Bundle?) {
        super.onCreate(state)
        fun dp(i:Int)=(i*resources.displayMetrics.density).toInt()
        val box=LinearLayout(this).apply {
            orientation=LinearLayout.VERTICAL
            setBackgroundColor(Color.rgb(9,9,9))
            setPadding(dp(16),dp(44),dp(16),dp(48))
        }
        val display=TextView(this).apply {
            text="0"
            gravity=Gravity.END or Gravity.CENTER_VERTICAL
            textSize=48f
            setTextColor(Color.WHITE)
            setPadding(dp(12),0,dp(16),0)
        }
        box.addView(display,LinearLayout.LayoutParams(-1,0,2.2f))
        for(line in listOf(listOf("7","8","9","×"),listOf("4","5","6","−"),
                listOf("1","2","3","+"),listOf("AC","0","="))) {
            val row=LinearLayout(this)
            for(key in line) {
                val view=Button(this).apply {
                    text=key
                    isAllCaps=false
                    textSize=24f
                    setTextColor(Color.WHITE)
                    background=GradientDrawable().apply {
                        cornerRadius=dp(36).toFloat()
                        setColor(when(key) {
                            "=" -> Color.rgb(202,41,35)
                            "+","−","×","AC" -> Color.rgb(69,69,69)
                            else -> Color.rgb(32,32,32)
                        })
                    }
                    setOnClickListener { display.text=press(key) }
                }
                row.addView(view,LinearLayout.LayoutParams(0,-1,if(key=="=") 2f else 1f).apply {
                    setMargins(dp(4),dp(4),dp(4),dp(4))
                })
            }
            box.addView(row,LinearLayout.LayoutParams(-1,0,1f))
        }
        setContentView(box)
    }
}
