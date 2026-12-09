package com.repai.dataset.armcheck

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.graphics.drawable.StateListDrawable
import android.widget.Button

/** Native controls shared by coaching, saved results and movement review. */
internal object CoachUi {
    val accent=Color.rgb(91,225,181)
    val muted=Color.rgb(167,182,198)
    val background=Color.rgb(20,24,30)
    val surface=Color.rgb(32,42,51)
    val border=Color.rgb(53,67,77)
    val warning=Color.rgb(255,202,111)

    fun dp(context: Context,value: Int)=(value*context.resources.displayMetrics.density+.5f).toInt()

    fun rounded(context: Context,color: Int,radius: Int,stroke: Int?=null)=GradientDrawable().apply {
        setColor(color)
        cornerRadius=dp(context,radius).toFloat()
        if(stroke!=null) setStroke(dp(context,1),stroke)
    }

    fun actionButton(context: Context,label: String,primary: Boolean)=Button(context).apply {
        text=label
        isAllCaps=false
        textSize=16f
        typeface=Typeface.DEFAULT_BOLD
        minWidth=0;minimumWidth=0
        minHeight=dp(context,48);minimumHeight=dp(context,48)
        includeFontPadding=false
        setPadding(dp(context,10),dp(context,8),dp(context,10),dp(context,8))
        backgroundTintList=null
        val states=StateListDrawable().apply {
            addState(intArrayOf(-android.R.attr.state_enabled),rounded(context,Color.rgb(28,36,43),14,border))
            addState(intArrayOf(),rounded(context,if(primary) accent else surface,14,if(primary) null else border))
        }
        background=RippleDrawable(ColorStateList.valueOf(Color.argb(45,255,255,255)),states,rounded(context,Color.WHITE,14))
        setTextColor(ColorStateList(arrayOf(intArrayOf(-android.R.attr.state_enabled),intArrayOf()),
            intArrayOf(Color.rgb(103,121,128),if(primary) Color.rgb(12,35,30) else Color.WHITE)))
        stateListAnimator=null
    }
}
