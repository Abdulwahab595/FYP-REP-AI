package com.repai.dataset.pose

import android.content.Context
import android.util.Log
import android.graphics.PointF
import com.repai.dataset.features.FeatureExtractor
import com.repai.dataset.model.ExerciseType
import com.repai.dataset.model.SessionBuilder
import com.repai.dataset.rep.CurlRepDetector
import com.repai.dataset.rep.RepDetector
import com.google.mediapipe.framework.image.MPImage
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.poselandmarker.PoseLandmarker
import com.google.mediapipe.tasks.vision.poselandmarker.PoseLandmarker.PoseLandmarkerOptions
import com.google.mediapipe.tasks.vision.poselandmarker.PoseLandmarkerResult
import java.io.File
import java.io.IOException

/**
 * Handles initialization and management of the MediaPipe Pose Landmarker.
 */
class PoseEstimator {

    private var poseLandmarker: PoseLandmarker? = null
    private var lastTimestamp = -1L
    private val squatRepDetector = RepDetector()
    private val curlRepDetector = CurlRepDetector()
    private val shoulderRepDetector = com.repai.dataset.rep.ShoulderPressRepDetector()
    private val sessionBuilder = SessionBuilder()
    
    private var onDataCapturedListener: (() -> Unit)? = null
    private var hasNotifiedDataCaptured = false

    /**
     * Sets a listener to be notified when the first piece of data is captured.
     */
    fun setOnDataCapturedListener(listener: () -> Unit) {
        onDataCapturedListener = listener
    }

    /**
     * Sets the label for the current recording session.
     */
    fun setSessionLabel(label: String) {
        sessionBuilder.setLabel(label)
    }

    /**
     * Sets the exercise for the current recording session.
     */
    fun setExercise(exercise: ExerciseType) {
        sessionBuilder.setExercise(exercise)
    }

    /**
     * Checks if any data (frames or reps) has been captured in the current session.
     */
    fun isDataCaptured(): Boolean = sessionBuilder.isDataCaptured()

    /**
     * Returns the number of repetitions captured in the most recent session.
     * Read-only accessor for UI display only — intended to be read right after
     * shutdown() and before the next resetSessionState(). Does NOT change
     * detection, the pipeline, JSON, folder paths, labels, or dataset structure.
     */
    fun getLastSessionRepCount(): Int = sessionBuilder.getRepCount()

    /**
     * Resets the internal state of all components for a fresh recording session.
     */
    fun resetSessionState() {
        getActiveRepDetector().reset()
        sessionBuilder.reset()
        FeatureExtractor.reset()
        lastTimestamp = -1L
        hasNotifiedDataCaptured = false
        Log.d("PoseEstimator", "Session state fully reset")
    }

    private fun getActiveRepDetector(): RepDetector {
        return when (sessionBuilder.getCurrentExercise()) {
            ExerciseType.SQUAT -> squatRepDetector
            ExerciseType.BICEP_CURL -> curlRepDetector
            ExerciseType.SHOULDER_PRESS -> shoulderRepDetector
        }
    }

    /**
     * Initializes the Pose Landmarker with LIVE_STREAM mode.
     */
    fun initialize(context: Context) {
        try {
            Log.d("PoseEstimator", "initialize() CALLED")

            // 1. Verify model file exists
            val modelName = "pose_landmarker_lite.task"
            val assets = context.assets.list("")
            val modelExists = assets?.contains(modelName) == true

            if (!modelExists) {
                Log.e("PoseEstimator", "MODEL FILE MISSING")
                return
            }

            val baseOptions = BaseOptions.builder()
                .setModelAssetPath(modelName)
                .build()

            val options = PoseLandmarkerOptions.builder()
                .setBaseOptions(baseOptions)
                .setRunningMode(RunningMode.LIVE_STREAM)
                .setResultListener { result, input ->
                    Log.d("PoseEstimator", "ResultListener triggered")
                    onPoseResult(result)
                }
                .setErrorListener { error ->
                    Log.e("PoseEstimator", "MediaPipe ERROR: " + error.message)
                }
                .build()

            poseLandmarker = PoseLandmarker.createFromOptions(context, options)

            Log.d("PoseEstimator", "PoseLandmarker initialized SUCCESS")

        } catch (e: Exception) {
            Log.e("PoseEstimator", "INITIALIZATION FAILED: " + e.message)
            e.printStackTrace()
        }
    }

    private fun onPoseResult(result: PoseLandmarkerResult) {
        Log.d("DEBUG_FLOW", "onPoseResult triggered")
        val allLandmarks = result.landmarks()
        if (allLandmarks.isNullOrEmpty()) {
            Log.d("PoseEstimator", "No pose detected")
            return
        }

        val landmarks = allLandmarks[0]
        if (landmarks.size < 33) return

        try {
            // Extract landmarks for angle calculation
            val leftShoulder = landmarks[11]
            val leftElbow = landmarks[13]
            val leftWrist = landmarks[15]
            val leftHip = landmarks[23]
            val leftKnee = landmarks[25]
            val leftAnkle = landmarks[27]

            val rightShoulder = landmarks[12]
            val rightElbow = landmarks[14]
            val rightWrist = landmarks[16]
            val rightHip = landmarks[24]

            // Convert to PointF
            val shoulderPt = PointF(leftShoulder.x(), leftShoulder.y())
            val elbowPt = PointF(leftElbow.x(), leftElbow.y())
            val wristPt = PointF(leftWrist.x(), leftWrist.y())
            val hipPt = PointF(leftHip.x(), leftHip.y())
            val kneePt = PointF(leftKnee.x(), leftKnee.y())
            val anklePt = PointF(leftAnkle.x(), leftAnkle.y())

            val rShoulderPt = PointF(rightShoulder.x(), rightShoulder.y())
            val rElbowPt = PointF(rightElbow.x(), rightElbow.y())
            val rWristPt = PointF(rightWrist.x(), rightWrist.y())
            val rHipPt = PointF(rightHip.x(), rightHip.y())

            // Calculate angles and get structured FrameData
            val frameData = FeatureExtractor.extractFeatures(
                shoulderPt, hipPt, kneePt, anklePt, elbowPt, wristPt,
                rShoulderPt, rElbowPt, rWristPt, rHipPt
            )

            val currentExercise = sessionBuilder.getCurrentExercise()

            val shouldProcessFrame = when (currentExercise) {
                ExerciseType.BICEP_CURL -> true
                ExerciseType.SHOULDER_PRESS -> true
                else -> FeatureExtractor.isMovementStarted()
            }

            // ONLY process frames if movement has actually started (ignores idle start)
            if (shouldProcessFrame) {
                Log.d("DEBUG_FLOW", "Processing frame (Movement started or Upper Body Exercise)")
                val originalPhase = frameData.phase

                val elbowPhase = when {
                    frameData.elbowAngle < 80 -> "up"
                    frameData.elbowAngle > 140 -> "down"
                    else -> "mid"
                }

                val shoulderPressPhase = when {
                    (frameData.elbowAngle + frameData.rightElbowAngle) / 2.0 > 150 -> "up"
                    (frameData.elbowAngle + frameData.rightElbowAngle) / 2.0 < 95 -> "down"
                    else -> "mid"
                }

                val finalPhase = when (currentExercise) {
                    ExerciseType.BICEP_CURL -> elbowPhase
                    ExerciseType.SHOULDER_PRESS -> shoulderPressPhase
                    else -> originalPhase
                }

                Log.d("AngleDebug", "Exercise: $currentExercise " +
                        "| Elbow: ${"%.2f".format(frameData.elbowAngle)} " +
                        "| ElbowPhase: $elbowPhase " +
                        "| OriginalPhase: $originalPhase")

                Log.d("PhaseSwitch", "Exercise: $currentExercise | FinalPhase: $finalPhase")

                // Detect repetitions and build session
                val activeDetector = getActiveRepDetector()
                Log.d("DEBUG_FLOW",
                    "FinalPhase: " + finalPhase +
                    " | Elbow: " + frameData.elbowAngle +
                    " | Exercise: " + currentExercise
                )
                val isRepCompleted = activeDetector.processFrame(
                    finalPhase,
                    if (currentExercise == ExerciseType.SHOULDER_PRESS) -1.0 else frameData.kneeAngle,
                    frameData.elbowAngle,
                    frameData.rightElbowAngle
                )

                if (currentExercise == ExerciseType.BICEP_CURL) {
                    curlRepDetector.syncMovementStart(FeatureExtractor.isCurlMovementStarted())
                }

                if (currentExercise == ExerciseType.SHOULDER_PRESS) {
                    shoulderRepDetector.syncMovementStart(FeatureExtractor.isShoulderPressMovementStarted())
                }

                val shouldStoreFrame = when (currentExercise) {
                    ExerciseType.BICEP_CURL -> curlRepDetector.hasArmedInitialPosition() && FeatureExtractor.isCurlMovementStarted()
                    ExerciseType.SHOULDER_PRESS -> shoulderRepDetector.hasArmedInitialPosition() && FeatureExtractor.isShoulderPressMovementStarted()
                    else -> true
                }

                if (shouldStoreFrame) {
                    sessionBuilder.addFrame(frameData, isRepCompleted)
                    
                    if (!hasNotifiedDataCaptured && sessionBuilder.isDataCaptured()) {
                        hasNotifiedDataCaptured = true
                        onDataCapturedListener?.invoke()
                    }
                }
            } else {
                Log.d("PoseEstimator", "Ignoring frame - Waiting for movement start...")
            }

            // Keep existing shoulder/knee logs for verification
            val rightKnee = landmarks[26]

            Log.d("PoseEstimator", "Left Shoulder: x=" + leftShoulder.x() + " y=" + leftShoulder.y())
            Log.d("PoseEstimator", "Right Shoulder: x=" + rightShoulder.x() + " y=" + rightShoulder.y())
            Log.d("PoseEstimator", "Left Knee: x=" + leftKnee.x() + " y=" + leftKnee.y())
            Log.d("PoseEstimator", "Right Knee: x=" + rightKnee.x() + " y=" + rightKnee.y())

        } catch (e: Exception) {
            Log.e("PoseEstimator", "Error in onPoseResult: " + e.message)
        }
    }

    /**
     * Processes a single frame for pose estimation.
     */
    fun processFrame(image: MPImage, timestamp: Long) {
        if (poseLandmarker == null) {
            Log.e("PoseEstimator", "PoseLandmarker is NULL")
            return
        }

        val currentTimestamp = if (timestamp <= lastTimestamp) lastTimestamp + 1 else timestamp
        lastTimestamp = currentTimestamp

        try {
            poseLandmarker?.detectAsync(image, currentTimestamp)
        } catch (e: Exception) {
            Log.e("PoseEstimator", "Error during detectAsync: ${e.message}")
        }
    }

    /**
     * Shuts down the Pose Landmarker and logs session summary.
     */
    fun shutdown(context: Context) {
        // Finalize last rep in both detector and builder
        val activeDetector = getActiveRepDetector()
        
        // Check activity status BEFORE finalizing the detector session
        val isRepInProgress = activeDetector.isRepActive()

        // Shutdown-finalization validity guard: for shoulder press, only preserve the
        // active buffer if a valid peak was actually reached during this rep.
        // Must be queried BEFORE finalizeSession() which mutates repActive.
        val shouldPreserveActiveRep = when (sessionBuilder.getCurrentExercise()) {
            ExerciseType.SHOULDER_PRESS -> shoulderRepDetector.shouldPreserveActiveRepOnShutdown()
            else -> isRepInProgress
        }

        activeDetector.finalizeSession()
        sessionBuilder.finalizeActiveRep(shouldPreserveActiveRep)

        // PREVENT SAVING EMPTY SESSIONS
        if (sessionBuilder.getRepCount() == 0) {
            Log.d("DATASET_FILE", "No valid reps detected -> Skipping session save.")
            poseLandmarker?.close()
            poseLandmarker = null
            return
        }

        Log.d("SessionBuilder", "FINAL TOTAL REPS: " + sessionBuilder.getReps().size)
        Log.d(
            "SessionBuilder",
            "Discarded short reps: " + sessionBuilder.getDiscardedShortRepCount()
        )
        Log.d(
            "SessionBuilder",
            "Discarded long reps: " + sessionBuilder.getDiscardedLongRepCount()
        )
        val reps = sessionBuilder.getReps()
        for (i in reps.indices) {
            Log.d("SessionBuilder", "Rep " + (i + 1) + " frame count: " + reps[i].size)
        }

        // Generate and log JSON for verification
        val jsonOutput = sessionBuilder.toJsonString()
        Log.d("DATASET_JSON", jsonOutput)

        // Save JSON to structured local directory
        try {
            val baseDir = File(context.getExternalFilesDir(null), "dataset")
            
            // 1. Ensure exercise folder is created dynamically
            val exerciseFolder = File(baseDir, sessionBuilder.getCurrentExercise().name.lowercase())
            if (!exerciseFolder.exists()) {
                exerciseFolder.mkdirs()
            }

            // 2. Ensure label folder is created inside the exercise folder
            val labelFolder = File(exerciseFolder, sessionBuilder.getCurrentLabel())
            if (!labelFolder.exists()) {
                labelFolder.mkdirs()
            }

            val fileName = "session_" + System.currentTimeMillis() + ".json"
            val file = File(labelFolder, fileName)
            file.writeText(jsonOutput)
            Log.d("DATASET_FILE", "Saved to: " + file.absolutePath)
        } catch (e: Exception) {
            Log.e("DATASET_FILE", "FAILED TO SAVE: " + e.message)
        }
        
        poseLandmarker?.close()
        poseLandmarker = null
    }
}
