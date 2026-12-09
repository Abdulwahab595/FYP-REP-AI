package com.repai.dataset.armcheck

import android.app.Dialog
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/** Scrollable saved-result cards with review actions kept within reach. */
internal class CoachSetSummaryDialog(
    context: Context,
    summary: CoachSetSummary,
    canReview: Boolean,
    onReview: ()->Unit
) : Dialog(context,android.R.style.Theme_Material_NoActionBar) {
    init {
        val root=LinearLayout(context).apply {
            orientation=LinearLayout.VERTICAL
            setBackgroundColor(CoachUi.background)
            setPadding(dp(16),dp(12),dp(16),dp(12))
        }
        root.addView(line("SET SUMMARY",12f,CoachUi.accent,true))
        root.addView(line(summary.exercise,25f,Color.WHITE,true),LinearLayout.LayoutParams(-1,-2).apply { topMargin=dp(3);bottomMargin=dp(12) })
        val content=LinearLayout(context).apply { orientation=LinearLayout.VERTICAL }
        val scroll=ScrollView(context).apply { isFillViewport=true;addView(content) }
        root.addView(scroll,LinearLayout.LayoutParams(-1,0,1f))
        val countCard=card()
        countCard.addView(line("${summary.count} / ${summary.target}",40f,CoachUi.accent,true))
        countCard.addView(line("Reps counted",13f,CoachUi.muted))
        countCard.addView(line(summary.details,13f,CoachUi.muted),LinearLayout.LayoutParams(-1,-2).apply { topMargin=dp(8) })
        countCard.addView(line(summary.message,15f,Color.WHITE),LinearLayout.LayoutParams(-1,-2).apply { topMargin=dp(5) })
        content.addView(countCard,LinearLayout.LayoutParams(-1,-2))
        for(check in summary.checks) {
            val issue=card()
            issue.addView(line(check.title,18f,Color.WHITE,true))
            issue.addView(line(check.result,16f,if(check.flagged>0 || check.assessed==0) CoachUi.warning else CoachUi.accent),
                LinearLayout.LayoutParams(-1,-2).apply { topMargin=dp(7) })
            if(check.repList.isNotEmpty()) issue.addView(line(check.repList,14f,CoachUi.warning),
                LinearLayout.LayoutParams(-1,-2).apply { topMargin=dp(4) })
            issue.addView(line(check.coverage,13f,CoachUi.muted),LinearLayout.LayoutParams(-1,-2).apply { topMargin=dp(7) })
            content.addView(issue,LinearLayout.LayoutParams(-1,-2).apply { topMargin=dp(10) })
        }
        content.addView(line("For your next set",18f,Color.WHITE,true),LinearLayout.LayoutParams(-1,-2).apply { topMargin=dp(16);bottomMargin=dp(6) })
        content.addView(line(summary.nextSet,16f,Color.WHITE))
        if(summary.checks.any { it.unknown>0 }) content.addView(line("Unassessed reps are not marked correct.",13f,CoachUi.muted),
            LinearLayout.LayoutParams(-1,-2).apply { topMargin=dp(10) })
        if(summary.notes.isNotEmpty()) {
            val notes=LinearLayout(context).apply {
                orientation=LinearLayout.VERTICAL
                visibility=View.GONE
                summary.notes.forEach { note -> addView(line(note,13f,CoachUi.muted),
                    LinearLayout.LayoutParams(-1,-2).apply { topMargin=dp(7) }) }
            }
            val toggle=CoachUi.actionButton(context,"About these results ▾",false).apply {
                textSize=13f;gravity=Gravity.START or Gravity.CENTER_VERTICAL
                setOnClickListener {
                    val opening=notes.visibility!=View.VISIBLE
                    notes.visibility=if(opening) View.VISIBLE else View.GONE
                    text=if(opening) "About these results ▴" else "About these results ▾"
                }
            }
            content.addView(toggle,LinearLayout.LayoutParams(-1,-2).apply { topMargin=dp(12) })
            content.addView(notes)
        }
        content.addView(line("Saved on this phone",12f,CoachUi.muted),LinearLayout.LayoutParams(-1,-2).apply { topMargin=dp(12);bottomMargin=dp(10) })
        if(canReview) root.addView(line(summary.reviewHint,12f,CoachUi.muted),LinearLayout.LayoutParams(-1,-2).apply { topMargin=dp(10);bottomMargin=dp(7) })
        val actions=LinearLayout(context).apply { orientation=LinearLayout.HORIZONTAL }
        if(canReview) actions.addView(CoachUi.actionButton(context,"Review movement",true).apply { setOnClickListener { onReview() } },
            LinearLayout.LayoutParams(0,-2,2f).apply { marginEnd=dp(8) })
        actions.addView(CoachUi.actionButton(context,"Done",!canReview).apply { setOnClickListener { dismiss() } },
            LinearLayout.LayoutParams(0,-2,1f))
        root.addView(actions,LinearLayout.LayoutParams(-1,-2).apply { topMargin=dp(if(canReview) 0 else 10) })
        setContentView(root)
    }

    private fun dp(value: Int)=CoachUi.dp(context,value)
    private fun card()=LinearLayout(context).apply {
        orientation=LinearLayout.VERTICAL
        background=CoachUi.rounded(context,CoachUi.surface,16,CoachUi.border)
        setPadding(dp(14),dp(13),dp(14),dp(13))
    }
    private fun line(value: String,size: Float,color: Int,bold: Boolean=false)=TextView(context).apply {
        text=value;textSize=size;setTextColor(color);includeFontPadding=false
        if(bold) typeface=Typeface.DEFAULT_BOLD
    }
}
