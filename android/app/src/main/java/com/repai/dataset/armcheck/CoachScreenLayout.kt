package com.repai.dataset.armcheck

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.graphics.drawable.StateListDrawable
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import androidx.camera.view.PreviewView

/** Shared view structure only. Session, capture and coaching decisions stay in the activities. */
internal class CoachScreenLayout(private val context: Context, title: String, backLabel: String) {
    private val accent=Color.rgb(91,225,181)
    private val muted=Color.rgb(167,182,198)
    private val surface=Color.rgb(32,42,51)
    private val border=Color.rgb(53,67,77)
    val root=LinearLayout(context).apply {
        orientation=LinearLayout.VERTICAL
        setPadding(dp(14),dp(10),dp(14),dp(10))
        setBackgroundColor(Color.rgb(20,24,30))
    }
    val back=actionButton(backLabel,false).apply { textSize=13f }
    val more=actionButton("⋮",false).apply { textSize=25f;contentDescription="More $title options" }
    val stage=text("Get ready",12f,muted)
    val setup=LinearLayout(context).apply {
        orientation=LinearLayout.VERTICAL
        background=rounded(surface,14,border)
        setPadding(dp(10),dp(5),dp(10),dp(5))
    }
    val preview=PreviewView(context).apply {
        scaleType=PreviewView.ScaleType.FIT_CENTER
        setBackgroundColor(Color.BLACK)
    }
    val counter=text("0 / 8",44f,accent).apply {
        typeface=Typeface.DEFAULT_BOLD
        gravity=Gravity.CENTER
        setSingleLine(true)
    }
    val progress=ProgressBar(context,null,android.R.attr.progressBarStyleHorizontal).apply {
        max=8
        progressTintList=ColorStateList.valueOf(accent)
        progressBackgroundTintList=ColorStateList.valueOf(border)
        contentDescription="Eight-rep set progress"
    }
    val metadata=text("",12f,Color.WHITE).apply {
        gravity=Gravity.END
        maxWidth=dp(132)
        setPadding(dp(8),dp(6),dp(8),dp(6))
        background=rounded(Color.argb(220,20,24,30),10)
        visibility=View.GONE
    }
    val status=text("Starting camera…",15f,Color.WHITE).apply { minLines=2 }
    val feedback=text("",13f,muted)
    val detail=text("",12f,muted)
    val start=actionButton("Start set",true)
    val finish=actionButton("Finish",false)
    val review=actionButton("Review last set",false).apply {
        setTextColor(ColorStateList(arrayOf(intArrayOf(-android.R.attr.state_enabled),intArrayOf()),
            intArrayOf(Color.rgb(103,121,128),accent)))
        visibility=View.GONE
    }
    val voice=text("Preparing voice…",12f,muted)

    init {
        val heading=LinearLayout(context).apply {
            orientation=LinearLayout.HORIZONTAL
            gravity=Gravity.CENTER_VERTICAL
        }
        heading.addView(back,LinearLayout.LayoutParams(dp(92),dp(48)))
        val titleBlock=LinearLayout(context).apply {
            orientation=LinearLayout.VERTICAL
            setPadding(dp(12),0,dp(8),0)
            addView(text(title,21f,Color.WHITE).apply { typeface=Typeface.DEFAULT_BOLD })
            addView(stage)
        }
        heading.addView(titleBlock,LinearLayout.LayoutParams(0,-2,1f))
        heading.addView(more,LinearLayout.LayoutParams(dp(48),dp(48)))
        root.addView(heading,LinearLayout.LayoutParams(-1,-2).apply { bottomMargin=dp(8) })
        root.addView(setup,LinearLayout.LayoutParams(-1,-2).apply { bottomMargin=dp(8) })

        val camera=FrameLayout(context).apply {
            background=rounded(Color.BLACK,18,border)
            clipToOutline=true
        }
        camera.addView(preview,FrameLayout.LayoutParams(-1,-1))
        val countPanel=LinearLayout(context).apply {
            orientation=LinearLayout.VERTICAL
            setPadding(dp(10),dp(5),dp(10),dp(8))
            background=rounded(Color.argb(225,20,24,30),12)
            addView(counter,LinearLayout.LayoutParams(-1,-2))
            addView(text("Reps",11f,muted).apply { gravity=Gravity.CENTER },LinearLayout.LayoutParams(-1,-2))
            addView(progress,LinearLayout.LayoutParams(-1,dp(4)).apply { topMargin=dp(5) })
        }
        camera.addView(countPanel,FrameLayout.LayoutParams(dp(126),-2,Gravity.TOP or Gravity.START).apply {
            setMargins(dp(8),dp(8),dp(8),dp(8))
        })
        camera.addView(metadata,FrameLayout.LayoutParams(-2,-2,Gravity.TOP or Gravity.END).apply {
            setMargins(dp(8),dp(8),dp(8),dp(8))
        })
        root.addView(camera,LinearLayout.LayoutParams(-1,0,1f))

        val guidance=LinearLayout(context).apply {
            orientation=LinearLayout.VERTICAL
            background=rounded(surface,14,border)
            setPadding(dp(12),dp(9),dp(12),dp(9))
            addView(status,LinearLayout.LayoutParams(-1,-2))
            addView(feedback,LinearLayout.LayoutParams(-1,-2).apply { topMargin=dp(3) })
            addView(detail,LinearLayout.LayoutParams(-1,-2).apply { topMargin=dp(3) })
        }
        root.addView(guidance,LinearLayout.LayoutParams(-1,-2).apply { topMargin=dp(10);bottomMargin=dp(10) })
        val actions=LinearLayout(context).apply { orientation=LinearLayout.HORIZONTAL }
        actions.addView(start,LinearLayout.LayoutParams(0,-2,1f).apply { marginEnd=dp(5) })
        actions.addView(finish,LinearLayout.LayoutParams(0,-2,1f).apply { marginStart=dp(5) })
        actions.addView(review,LinearLayout.LayoutParams(0,-2,1f).apply { marginStart=dp(5) })
        root.addView(actions)
        root.addView(voice,LinearLayout.LayoutParams(-1,-2).apply { topMargin=dp(6) })
    }

    fun updateSessionUi(recording: Boolean, busy: Boolean, hasReview: Boolean) {
        setup.visibility=if(recording) View.GONE else View.VISIBLE
        val showReview=hasReview && !busy
        review.visibility=if(showReview) View.VISIBLE else View.GONE
        finish.visibility=if(showReview) View.GONE else View.VISIBLE
        review.isEnabled=!busy
    }

    private fun text(value: String,size: Float,color: Int)=TextView(context).apply {
        text=value
        textSize=size
        setTextColor(color)
        includeFontPadding=false
    }

    fun actionButton(label: String,primary: Boolean)=Button(context).apply {
        text=label
        isAllCaps=false
        textSize=16f
        typeface=Typeface.DEFAULT_BOLD
        minWidth=0
        minimumWidth=0
        minHeight=dp(48)
        minimumHeight=dp(48)
        includeFontPadding=false
        setPadding(dp(10),dp(8),dp(10),dp(8))
        backgroundTintList=null
        val backgroundStates=StateListDrawable().apply {
            addState(intArrayOf(-android.R.attr.state_enabled),rounded(Color.rgb(28,36,43),14,border))
            addState(intArrayOf(),rounded(if(primary) accent else surface,14,if(primary) null else border))
        }
        background=RippleDrawable(ColorStateList.valueOf(Color.argb(45,255,255,255)),backgroundStates,rounded(Color.WHITE,14))
        setTextColor(ColorStateList(arrayOf(intArrayOf(-android.R.attr.state_enabled),intArrayOf()),
            intArrayOf(Color.rgb(103,121,128),if(primary) Color.rgb(12,35,30) else Color.WHITE)))
        stateListAnimator=null
    }

    private fun rounded(color: Int,radius: Int,stroke: Int?=null)=GradientDrawable().apply {
        setColor(color)
        cornerRadius=dp(radius).toFloat()
        if(stroke!=null) setStroke(dp(1),stroke)
    }

    private fun dp(value: Int)=(value*context.resources.displayMetrics.density+.5f).toInt()
}
