package com.repai.dataset.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import android.util.Log
import android.widget.Button
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.TextView
import android.view.View
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import com.repai.dataset.R
import com.repai.dataset.camera.CameraManager
import com.repai.dataset.model.ExerciseType
import com.repai.dataset.pose.PoseEstimator

class MainActivity : ComponentActivity() {

    private lateinit var previewView: PreviewView
    private lateinit var cameraManager: CameraManager
    private lateinit var poseEstimator: PoseEstimator

    private lateinit var radioLabelGroup: RadioGroup
    private lateinit var radioButtons: List<RadioButton>

    // UI-only status card views (additive; not part of the data pipeline)
    private lateinit var tvStatusExercise: TextView
    private lateinit var tvStatusLabel: TextView
    private lateinit var tvStatusValue: TextView
    private var currentStatus: String = "Ready"

    // UI-only setup/recording cards toggled by View.GONE / View.VISIBLE
    private lateinit var cardStatus: View
    private lateinit var cardExercise: View
    private lateinit var cardLabel: View
    private lateinit var cardRecordingBadge: View
    private lateinit var tvRecordingBadge: TextView

    private var selectedExercise: ExerciseType = ExerciseType.SQUAT
    private var currentRecordingLabel = selectedExercise.validLabels.first()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Log.d("MainActivity", "onCreate() - Initializing PoseEstimator")

        setContentView(R.layout.activity_main)

        poseEstimator = PoseEstimator()
        poseEstimator.initialize(this)

        // Lock labels once data capture begins
        poseEstimator.setOnDataCapturedListener {
            runOnUiThread {
                for (button in radioButtons) {
                    button.isEnabled = false
                }
                // UI-only: reflect recording state in the status card
                currentStatus = "Recording"
                refreshStatusCard()
                // UI-only: collapse setup cards, show the compact recording badge
                setRecordingUi(true)
                Log.d("MainActivity", "Label selection LOCKED - Session active")
            }
        }

        // Initialize Views
        previewView = findViewById(R.id.previewView)
        radioLabelGroup = findViewById(R.id.radioLabelGroup)
        radioButtons = listOf(
            findViewById(R.id.radioLabel1),
            findViewById(R.id.radioLabel2),
            findViewById(R.id.radioLabel3),
            findViewById(R.id.radioLabel4),
            findViewById(R.id.radioLabel5)
        )

        // UI-only status card views
        tvStatusExercise = findViewById(R.id.tvStatusExercise)
        tvStatusLabel = findViewById(R.id.tvStatusLabel)
        tvStatusValue = findViewById(R.id.tvStatusValue)

        // UI-only setup/recording cards
        cardStatus = findViewById(R.id.cardStatus)
        cardExercise = findViewById(R.id.cardExercise)
        cardLabel = findViewById(R.id.cardLabel)
        cardRecordingBadge = findViewById(R.id.cardRecordingBadge)
        tvRecordingBadge = findViewById(R.id.tvRecordingBadge)

        // Handle Label Changes
        radioLabelGroup.setOnCheckedChangeListener { _, checkedId ->
            val radioButton = findViewById<RadioButton>(checkedId)
            if (radioButton != null && radioButton.visibility == View.VISIBLE) {
                currentRecordingLabel = radioButton.text.toString()
                poseEstimator.setSessionLabel(currentRecordingLabel)
                refreshStatusCard()
                Log.d("MainActivity", "Label manually changed to: $currentRecordingLabel")
            }
        }

        // Initialize UI State
        updateLabelUI()
        poseEstimator.setExercise(selectedExercise)

        // Exercise Selection Buttons
        findViewById<Button>(R.id.btnSquat).setOnClickListener {
            selectedExercise = ExerciseType.SQUAT
            poseEstimator.resetSessionState()
            poseEstimator.setExercise(selectedExercise)
            updateLabelUI()
            Log.d("MainActivity", "Selected Exercise: $selectedExercise")
        }

        findViewById<Button>(R.id.btnBicepCurl).setOnClickListener {
            selectedExercise = ExerciseType.BICEP_CURL
            poseEstimator.resetSessionState()
            poseEstimator.setExercise(selectedExercise)
            updateLabelUI()
            Log.d("MainActivity", "Selected Exercise: $selectedExercise")
        }

        findViewById<Button>(R.id.btnShoulderPress).setOnClickListener {
            selectedExercise = ExerciseType.SHOULDER_PRESS
            poseEstimator.resetSessionState()
            poseEstimator.setExercise(selectedExercise)
            updateLabelUI()
            Log.d("MainActivity", "Selected Exercise: $selectedExercise")
        }

        // Stop Button
        findViewById<Button>(R.id.btnStop).setOnClickListener {
            Log.d("MainActivity", "Stop Session clicked")
            poseEstimator.shutdown(this)

            // UI-ONLY visual reset after the session is saved.
            // This does NOT start a new session: PoseEstimator.shutdown() closes the
            // PoseLandmarker, so recording again still requires an app restart.
            // Read the final saved rep count (read-only) for demo clarity; we avoid
            // the word "Ready" so this never implies the app can record again as-is.
            val savedReps = poseEstimator.getLastSessionRepCount()
            currentStatus = if (savedReps > 0) {
                val unit = if (savedReps == 1) "rep" else "reps"
                "Session Saved — $savedReps $unit recorded"
            } else {
                "Session Ended — 0 valid reps recorded"
            }
            setRecordingUi(false)
            refreshStatusCard()
        }

        cameraManager = CameraManager(this, previewView, this)

        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA)
            == PackageManager.PERMISSION_GRANTED
        ) {
            startCamera()
        } else {
            requestPermission.launch(Manifest.permission.CAMERA)
        }
    }

    private fun updateLabelUI() {
        val labels = selectedExercise.validLabels
        radioLabelGroup.clearCheck()

        for (i in radioButtons.indices) {
            if (i < labels.size) {
                radioButtons[i].visibility = View.VISIBLE
                radioButtons[i].isEnabled = true
                radioButtons[i].text = labels[i]
                if (i == 0) {
                    radioButtons[i].isChecked = true
                    currentRecordingLabel = labels[i]
                }
            } else {
                radioButtons[i].visibility = View.GONE
            }
        }

        // Ensure the estimator is updated with the default label for the new exercise
        poseEstimator.setSessionLabel(currentRecordingLabel)

        // UI-only: a freshly selected exercise/label resets the visible status to Ready
        currentStatus = "Ready"
        refreshStatusCard()
        // UI-only: restore setup cards, hide the compact recording badge
        setRecordingUi(false)
    }

    /**
     * UI-only helper. Updates the on-screen status card text and colour.
     * Does NOT modify labels, sessions, rep detection, or JSON generation.
     */
    private fun refreshStatusCard() {
        if (!::tvStatusExercise.isInitialized) return
        tvStatusExercise.text = "Exercise: " + exerciseDisplayName(selectedExercise)
        tvStatusLabel.text = "Label: " + currentRecordingLabel
        tvStatusValue.text = "Status: " + currentStatus
        val colorRes = if (currentStatus == "Recording") {
            R.color.rep_status_recording
        } else {
            R.color.rep_status_ready
        }
        tvStatusValue.setTextColor(ContextCompat.getColor(this, colorRes))
    }

    /**
     * UI-only display name for the status card. The canonical value written to
     * JSON/folders is still ExerciseType.name.lowercase() inside SessionBuilder
     * (untouched here), so this does not affect the dataset in any way.
     */
    private fun exerciseDisplayName(exercise: ExerciseType): String = when (exercise) {
        ExerciseType.SQUAT -> "Squat"
        ExerciseType.BICEP_CURL -> "Bicep Curl"
        ExerciseType.SHOULDER_PRESS -> "Shoulder Press"
    }

    /**
     * UI-only. Collapses the large setup cards and shows a compact recording
     * badge while data capture is active, and reverses it for setup mode.
     * Pure View visibility toggling — no pipeline, label, or session changes.
     */
    private fun setRecordingUi(recording: Boolean) {
        if (!::cardStatus.isInitialized) return
        val setupVisibility = if (recording) View.GONE else View.VISIBLE
        cardStatus.visibility = setupVisibility
        cardExercise.visibility = setupVisibility
        cardLabel.visibility = setupVisibility
        cardRecordingBadge.visibility = if (recording) View.VISIBLE else View.GONE
        if (recording) {
            tvRecordingBadge.text =
                "Recording: " + exerciseDisplayName(selectedExercise) + " | " + currentRecordingLabel
        }
    }

    private val requestPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) {
                startCamera()
            }
        }

    private fun startCamera() {
        cameraManager.startCamera(poseEstimator) { imageProxy ->
            imageProxy.close()
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        poseEstimator.shutdown(this)
        cameraManager.shutdown()
    }
}
