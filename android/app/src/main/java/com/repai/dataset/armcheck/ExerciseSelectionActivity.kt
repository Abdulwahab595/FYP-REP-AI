package com.repai.dataset.armcheck

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.repai.dataset.R

internal enum class CoachExercise(val title: Int, val view: Int, val illustration: Int) {
    CURL(R.string.exercise_curl,R.string.exercise_side_view,R.drawable.exercise_curl),
    SQUAT(R.string.exercise_squat,R.string.exercise_side_view,R.drawable.exercise_squat),
    SHOULDER_PRESS(R.string.exercise_press,R.string.exercise_front_view,R.drawable.exercise_press)
}

class ExerciseSelectionActivity : ComponentActivity() {
    companion object {
        const val EXTRA_FROM_SELECTION = "com.repai.dataset.armcheck.FROM_EXERCISE_SELECTION"

        internal fun coachIntent(context: Context, exercise: CoachExercise): Intent {
            val intent=when(exercise) {
                CoachExercise.CURL -> Intent(context,ArmCheckActivity::class.java)
                CoachExercise.SQUAT -> Intent(context,SquatCoachActivity::class.java)
                    .putExtra(SquatCoachActivity.EXTRA_REFERENCE_FREE,true)
                CoachExercise.SHOULDER_PRESS -> Intent(context,ShoulderCoachActivity::class.java)
            }
            return intent.putExtra(EXTRA_FROM_SELECTION,true)
        }
    }

    private var openingCoach=false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme=darkColorScheme(
                primary=Color(0xFF5BE1B5),background=Color(0xFF14181E),surface=Color(0xFF202A33)
            )) {
                ExerciseSelectionScreen { exercise ->
                    if(!openingCoach) {
                        openingCoach=true
                        startActivity(coachIntent(this,exercise))
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        openingCoach=false
    }
}

@Composable
internal fun ExerciseSelectionScreen(onSelect: (CoachExercise) -> Unit) {
    Surface(modifier=Modifier.fillMaxSize(),color=Color(0xFF14181E)) {
        Column(modifier=Modifier.verticalScroll(rememberScrollState()).padding(horizontal=20.dp,vertical=24.dp)) {
            Text(stringResource(R.string.app_name),fontSize=21.sp,fontWeight=FontWeight.Bold,color=Color(0xFF5BE1B5))
            Spacer(Modifier.height(24.dp))
            Text(stringResource(R.string.choose_exercise),fontSize=30.sp,lineHeight=36.sp,
                fontWeight=FontWeight.SemiBold,color=Color(0xFFF2F6F7),modifier=Modifier.semantics { heading() })
            Spacer(Modifier.height(24.dp))
            Column(verticalArrangement=Arrangement.spacedBy(14.dp)) {
                CoachExercise.entries.forEach { exercise -> ExerciseCard(exercise) { onSelect(exercise) } }
            }
        }
    }
}

@Composable
private fun ExerciseCard(exercise: CoachExercise, onClick: () -> Unit) {
    val title=stringResource(exercise.title)
    val action=stringResource(R.string.open_exercise,title)
    Card(modifier=Modifier.fillMaxWidth().heightIn(min=128.dp)
        .clickable(role=Role.Button,onClickLabel=action,onClick=onClick),
        shape=RoundedCornerShape(20.dp),border=BorderStroke(1.dp,Color(0xFF35434D)),
        colors=CardDefaults.cardColors(containerColor=Color(0xFF202A33))) {
        Row(modifier=Modifier.fillMaxWidth().padding(14.dp),verticalAlignment=Alignment.CenterVertically) {
            Image(painterResource(exercise.illustration),contentDescription=null,
                modifier=Modifier.size(width=88.dp,height=108.dp),contentScale=ContentScale.Fit)
            Spacer(Modifier.width(14.dp))
            Column(modifier=Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(7.dp)) {
                Text(title,fontSize=22.sp,lineHeight=27.sp,fontWeight=FontWeight.SemiBold,color=Color(0xFFF2F6F7))
                Text(stringResource(exercise.view),fontSize=14.sp,color=Color(0xFFA7B6C6))
            }
            Spacer(Modifier.width(8.dp))
            Canvas(modifier=Modifier.size(18.dp)) {
                val middle=Offset(size.width*.65f,size.height*.5f)
                drawLine(Color(0xFF5BE1B5),Offset(size.width*.3f,size.height*.2f),middle,2.dp.toPx(),StrokeCap.Round)
                drawLine(Color(0xFF5BE1B5),middle,Offset(size.width*.3f,size.height*.8f),2.dp.toPx(),StrokeCap.Round)
            }
        }
    }
}
