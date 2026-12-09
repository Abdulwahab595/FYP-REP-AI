package com.repai.dataset.features

import android.graphics.PointF
import android.util.Log
import com.repai.dataset.model.FrameData
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.sqrt

/**
 * Extract movement features from raw pose landmarks.
 * Aligned with TECHNICAL_IMPLEMENTATION_MANUAL.md section ## 7. FEATURE EXTRACTION
 */
object FeatureExtractor {

    private var previousKneeAngle: Double? = null
    private var latestElbowAngle: Double = 180.0
    private var currentPhase: String = "up"
    private var frameCounter: Int = 0
    private var movementStarted = false
    private var baselineAngle: Double? = null
    private const val REQUIRED_DROP = 8.0 // Minimum angle drop to confirm movement start

    private var previousElbowAngle: Double? = null
    private var curlMovementStarted = false
    private var shoulderPressMovementStarted = false
    private var elbowMovementCounter = 0
    private const val CURL_MOVEMENT_THRESHOLD = 1.5
    private const val PRESS_MOVEMENT_THRESHOLD = 1.5
    private const val ELBOW_REQUIRED_FRAMES = 3
    
    // Thresholds for stable phase classification
    private const val UP_THRESHOLD = 160.0
    private const val DOWN_THRESHOLD = 150.0
    
    // Smoothing buffers
    private val kneeAngleBuffer = mutableListOf<Double>()
    private val hipAngleBuffer = mutableListOf<Double>()
    private val elbowAngleBuffer = mutableListOf<Double>()
    private val rightElbowAngleBuffer = mutableListOf<Double>()
    private val backAngleBuffer = mutableListOf<Double>()
    private val leftShoulderAngleBuffer = mutableListOf<Double>()
    private val rightShoulderAngleBuffer = mutableListOf<Double>()
    private const val BUFFER_SIZE = 5

    /**
     * Calculates biomechanical features including knee, hip, and elbow angles.
     */
    fun extractFeatures(
        shoulder: PointF,
        hip: PointF,
        knee: PointF,
        ankle: PointF,
        elbow: PointF,
        wrist: PointF,
        rightShoulder: PointF,
        rightElbow: PointF,
        rightWrist: PointF,
        rightHip: PointF
    ): FrameData {
        // 1. Calculate Knee Angle (hip -> knee -> ankle)
        val kneeAngle = calculateAngle(hip, knee, ankle)
        
        // 2. Calculate Hip Angle (shoulder -> hip -> knee)
        val hipAngle = calculateAngle(shoulder, hip, knee)

        // 3. Calculate Elbow Angle (shoulder -> elbow -> wrist)
        val elbowAngle = calculateAngle(shoulder, elbow, wrist)

        // 4. Calculate Right Elbow Angle (rightShoulder -> rightElbow -> rightWrist)
        val rightElbowAngle = calculateAngle(rightShoulder, rightElbow, rightWrist)

        // 5. Calculate Left Shoulder Angle (hip -> shoulder -> elbow)
        val leftShoulderAngle = calculateAngle(hip, shoulder, elbow)

        // 6. Calculate Right Shoulder Angle (rightHip -> rightShoulder -> rightElbow)
        val rightShoulderAngle = calculateAngle(rightHip, rightShoulder, rightElbow)

        // 7. Calculate Back Angle (torso tilt relative to vertical)
        val verticalPoint = PointF(hip.x, hip.y + 10f)
        val backAngle = calculateAngle(shoulder, hip, verticalPoint)

        // Apply Smoothing to Knee Angle
        kneeAngleBuffer.add(kneeAngle)
        if (kneeAngleBuffer.size > BUFFER_SIZE) kneeAngleBuffer.removeAt(0)
        val smoothedKneeAngle = kneeAngleBuffer.average()

        // Apply Smoothing to Hip Angle
        hipAngleBuffer.add(hipAngle)
        if (hipAngleBuffer.size > BUFFER_SIZE) hipAngleBuffer.removeAt(0)
        val smoothedHipAngle = hipAngleBuffer.average()

        // Apply Smoothing to Elbow Angle
        elbowAngleBuffer.add(elbowAngle)
        if (elbowAngleBuffer.size > BUFFER_SIZE) elbowAngleBuffer.removeAt(0)
        val smoothedElbowAngle = elbowAngleBuffer.average()
        latestElbowAngle = smoothedElbowAngle

        // Apply Smoothing to Right Elbow Angle
        rightElbowAngleBuffer.add(rightElbowAngle)
        if (rightElbowAngleBuffer.size > BUFFER_SIZE) rightElbowAngleBuffer.removeAt(0)
        val smoothedRightElbowAngle = rightElbowAngleBuffer.average()

        // Apply Smoothing to Back Angle
        backAngleBuffer.add(backAngle)
        if (backAngleBuffer.size > BUFFER_SIZE) backAngleBuffer.removeAt(0)
        val smoothedBackAngle = backAngleBuffer.average()

        // Apply Smoothing to Left Shoulder Angle
        leftShoulderAngleBuffer.add(leftShoulderAngle)
        if (leftShoulderAngleBuffer.size > BUFFER_SIZE) leftShoulderAngleBuffer.removeAt(0)
        val smoothedLeftShoulderAngle = leftShoulderAngleBuffer.average()

        // Apply Smoothing to Right Shoulder Angle
        rightShoulderAngleBuffer.add(rightShoulderAngle)
        if (rightShoulderAngleBuffer.size > BUFFER_SIZE) rightShoulderAngleBuffer.removeAt(0)
        val smoothedRightShoulderAngle = rightShoulderAngleBuffer.average()

        // Elbow Movement Start Detection (Curl & Press)
        val elbowDelta = if (previousElbowAngle == null) 0.0 else abs(smoothedElbowAngle - previousElbowAngle!!)
        if (!curlMovementStarted || !shoulderPressMovementStarted) {
            if (elbowDelta > CURL_MOVEMENT_THRESHOLD) {
                elbowMovementCounter++
                if (elbowMovementCounter >= ELBOW_REQUIRED_FRAMES) {
                    curlMovementStarted = true
                    shoulderPressMovementStarted = true
                    Log.d("FeatureExtractor", "Elbow movement confirmed")
                }
            } else {
                elbowMovementCounter = 0
            }
        }
        previousElbowAngle = smoothedElbowAngle

        // Velocity/Delta Calculation using Smoothed Knee Angle
        val delta = if (previousKneeAngle == null) {
            0.0
        } else {
            smoothedKneeAngle - (previousKneeAngle!!)
        }

        // Phase Detection: Classification-based stability (HARDENED)
        // This prevents micro-delta noise from flipping phases near the standing position
        if (smoothedKneeAngle > UP_THRESHOLD) {
            currentPhase = "up"
        } else if (smoothedKneeAngle < DOWN_THRESHOLD) {
            currentPhase = "down"
        }
        
        Log.d("FeatureExtractor", "Stable Phase: $currentPhase | Knee: ${"%.2f".format(smoothedKneeAngle)}")

        // Movement Start Detection
        if (!movementStarted) {
            if (baselineAngle == null) {
                baselineAngle = smoothedKneeAngle
            }

            if (currentPhase == "down") {
                val currentDrop = (baselineAngle ?: smoothedKneeAngle) - smoothedKneeAngle
                if (currentDrop >= REQUIRED_DROP) {
                    movementStarted = true
                    Log.d("FeatureExtractor", "Movement confirmed (strong descent)")
                }
            } else if (smoothedKneeAngle > UP_THRESHOLD) {
                // Only update baseline when in a clear standing/top position
                baselineAngle = smoothedKneeAngle
            }
        }
        
        // Create structured FrameData using smoothed values
        val frameData = FrameData(
            frameId = frameCounter++,
            timestamp = System.currentTimeMillis(),
            kneeAngle = smoothedKneeAngle,
            hipAngle = smoothedHipAngle,
            elbowAngle = smoothedElbowAngle,
            rightElbowAngle = smoothedRightElbowAngle,
            backAngle = smoothedBackAngle,
            leftShoulderAngle = smoothedLeftShoulderAngle,
            rightShoulderAngle = smoothedRightShoulderAngle,
            phase = currentPhase,
            velocity = delta
        )

        Log.d("FeatureExtractor", "Knee: ${"%.2f".format(smoothedKneeAngle)} | Hip: ${"%.2f".format(smoothedHipAngle)} | Elbow: ${"%.2f".format(smoothedElbowAngle)} | R-Elbow: ${"%.2f".format(smoothedRightElbowAngle)}")
        Log.d("FeatureExtractor", "Delta: ${"%.2f".format(delta)} | Phase: $currentPhase")

        // Update state for next frame
        previousKneeAngle = smoothedKneeAngle

        return frameData
    }

    /**
     * Helper to calculate angle between three points.
     */
    private fun calculateAngle(a: PointF, b: PointF, c: PointF): Double {
        val ab = PointF(a.x - b.x, a.y - b.y)
        val cb = PointF(c.x - b.x, c.y - b.y)

        val dot = (ab.x * cb.x + ab.y * cb.y)
        val magAB = sqrt(ab.x * ab.x + ab.y * ab.y)
        val magCB = sqrt(cb.x * cb.x + cb.y * cb.y)

        return if (magAB * magCB == 0f) {
            0.0
        } else {
            val cosTheta = (dot / (magAB * magCB)).coerceIn(-1f, 1f)
            Math.toDegrees(acos(cosTheta.toDouble()))
        }
    }

    /**
     * Resets extractor state for a new session.
     */
    fun reset() {
        previousKneeAngle = null
        latestElbowAngle = 180.0
        currentPhase = "up"
        frameCounter = 0
        movementStarted = false
        baselineAngle = null
        previousElbowAngle = null
        curlMovementStarted = false
        shoulderPressMovementStarted = false
        elbowMovementCounter = 0
        kneeAngleBuffer.clear()
        hipAngleBuffer.clear()
        elbowAngleBuffer.clear()
        rightElbowAngleBuffer.clear()
        backAngleBuffer.clear()
        leftShoulderAngleBuffer.clear()
        rightShoulderAngleBuffer.clear()
        Log.d("FeatureExtractor", "State reset for new session")
    }

    fun isMovementStarted(): Boolean = movementStarted

    fun isCurlMovementStarted(): Boolean = curlMovementStarted

    fun isShoulderPressMovementStarted(): Boolean = shoulderPressMovementStarted

    /**
     * Returns the latest smoothed elbow angle.
     */
    fun getLatestElbowAngle(): Double = latestElbowAngle
}
