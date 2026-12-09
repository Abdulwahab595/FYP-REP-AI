package com.repai.dataset.armcheck

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ExerciseSelectionNavigationTest {
    @Test fun launcherOpensTheExerciseSelection() {
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val launch=checkNotNull(context.packageManager.getLaunchIntentForPackage(context.packageName))
        assertEquals(ExerciseSelectionActivity::class.java.name,launch.component!!.className)
    }

    @Test fun exerciseRoutesRetainTheirCoachesAndSquatUsesDirectMode() {
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val destinations=mapOf(CoachExercise.CURL to ArmCheckActivity::class.java,
            CoachExercise.SQUAT to SquatCoachActivity::class.java,
            CoachExercise.SHOULDER_PRESS to ShoulderCoachActivity::class.java)
        for((exercise,destination) in destinations) {
            val intent=ExerciseSelectionActivity.coachIntent(context,exercise)
            assertEquals(destination.name,intent.component!!.className)
            assertTrue(intent.getBooleanExtra(ExerciseSelectionActivity.EXTRA_FROM_SELECTION,false))
            assertEquals(exercise==CoachExercise.SQUAT,intent.getBooleanExtra(SquatCoachActivity.EXTRA_REFERENCE_FREE,false))
        }
    }
}
