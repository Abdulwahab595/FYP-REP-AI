package com.repai.dataset.rep

import android.util.Log
import com.repai.dataset.features.FeatureExtractor

/**
 * Detects Shoulder Press repetitions based on overhead elbow extension.
 * Starts at "down" (elbows at shoulders), peaks at "up" (full extension), ends at "down".
 */
class ShoulderPressRepDetector : RepDetector() {

    // Preserve the original collection interface. The timestamped coaching API
    // extends this detector without silently changing old collection behaviour.
    private var legacyInterfaceUsed = false
    private var coachingTracker: ShoulderPressMotionTracker? = null

    fun processCoachingFrame(timestampMs: Long, rawLeftElbow: Double?, rawRightElbow: Double?,
        pressPosition: Boolean, qualityIssue: String? = null): ShoulderPressMotionEvent? {
        check(!legacyInterfaceUsed) { "Do not mix legacy and coaching input streams; reset first." }
        val tracker=coachingTracker ?: ShoulderPressMotionTracker().also { coachingTracker=it }
        val valid=listOf(rawLeftElbow,rawRightElbow).all { it!=null && it.isFinite() && it in 0.0..180.0 }
        val mean=if(valid) (rawLeftElbow!!+rawRightElbow!!)/2 else null
        return tracker.advance(timestampMs,mean,pressPosition,qualityIssue)
    }

    fun finishCoaching(): ShoulderPressMotionEvent? = coachingTracker?.finish()
    fun currentCount(): Int = coachingTracker?.count ?: repCount
    fun coachingIssue(): String? = coachingTracker?.lastIssue

    private var repCount: Int = 0
    private var repActive: Boolean = false
    private var reachedPeak: Boolean = false
    private var repFrameCount: Int = 0
    private var waitingForNextPeak: Boolean = false
    
    private var upStabilityCount: Int = 0
    private var downStabilityCount: Int = 0
    private var maxAsymmetry: Double = 0.0
    private var isArmed: Boolean = false
    private var hasSeenInitialDown: Boolean = false
    private var latestAvgElbowAngle: Double = 0.0
    private var prePeakMinElbowAngle: Double = Double.POSITIVE_INFINITY
    private var prePeakMaxElbowAngle: Double = Double.NEGATIVE_INFINITY
    private var prePeakStagnationFrameCount: Int = 0
    private var activationStartAngle: Double = 0.0
    private var localMaxAngle: Double = 0.0

    override fun processFrame(
        phase: String,
        kneeAngle: Double,
        leftElbowAngle: Double,
        rightElbowAngle: Double
    ): Boolean {
        check(coachingTracker == null) { "Do not mix legacy and coaching input streams; reset first." }
        legacyInterfaceUsed = true
        var repDetected = false

        // Track stability for transitions (using bilateral average for state)
        val avgElbowAngle = (leftElbowAngle + rightElbowAngle) / 2.0
        latestAvgElbowAngle = avgElbowAngle

        // Synchronize activation with movement start
        syncMovementStart(FeatureExtractor.isShoulderPressMovementStarted())

        if (avgElbowAngle > 150.0) {
            upStabilityCount++
        } else {
            upStabilityCount = 0
        }

        if (avgElbowAngle < 95.0) {
            downStabilityCount++
        } else {
            downStabilityCount = 0
        }

        // 1. Rep START logic
        if (!repActive) {
            // Stable DOWN position ARMS the detector
            if (!isArmed) {
                if (downStabilityCount >= 3) {
                    isArmed = true
                    hasSeenInitialDown = true
                    Log.d("ShoulderPressDetector", "Detector ARMED (stable down) - Waiting for upward movement")
                }
            } else {
                // repActive becomes TRUE ONLY when detector is armed AND actual upward movement begins
                // Crossing 105.0 confirms departure from the < 95.0 down zone
                if (avgElbowAngle > 105.0) {
                    repActive = true
                    isArmed = false
                    repFrameCount = 1
                    reachedPeak = false
                    maxAsymmetry = 0.0
                    activationStartAngle = avgElbowAngle
                    localMaxAngle = avgElbowAngle
                    clearPrePeakStagnationWatchdog()
                    Log.d("ShoulderPressDetector", "Shoulder Press rep started (threshold fallback)")
                }
            }
        } else {
            // 2. Active rep tracking
            repFrameCount++
            localMaxAngle = maxOf(localMaxAngle, avgElbowAngle)

            // Track symmetry/asymmetry during active movement
            val currentAsymmetry = kotlin.math.abs(leftElbowAngle - rightElbowAngle)
            if (currentAsymmetry > maxAsymmetry) {
                maxAsymmetry = currentAsymmetry
            }

            // Track if we reached full extension (absolute peak - safety bridge preserved)
            if (upStabilityCount >= 2) {
                reachedPeak = true
            }

            // Relative peak microphase: confirm peak via travel + reversal from local max
            if (!reachedPeak) {
                val travelFromStart = localMaxAngle - activationStartAngle
                val reversalFromPeak = localMaxAngle - avgElbowAngle
                if (travelFromStart >= 35.0 && reversalFromPeak >= 10.0) {
                    reachedPeak = true
                    Log.d("ShoulderPressDetector", "Relative peak reached: travel=${"%.2f".format(travelFromStart)}, reversal=${"%.2f".format(reversalFromPeak)}")
                }
            }

            updatePrePeakStagnationWatchdog(avgElbowAngle)

            // 3. Rep END condition
            // End rep when arms return to "down" position after reaching peak
            if (reachedPeak && downStabilityCount >= 3) {
                repCount++
                repActive = false
                reachedPeak = false
                repDetected = true

                val formattedAsymmetry = "%.2f".format(maxAsymmetry)
                Log.d("ShoulderPressDetector", "Shoulder Press rep ended. Count: $repCount, Max Asymmetry: $formattedAsymmetry")

                // Reset counts for arming logic to re-evaluate
                upStabilityCount = 0
                downStabilityCount = 0
                maxAsymmetry = 0.0
                clearPrePeakStagnationWatchdog()
            }
        }

        return repDetected
    }

    private fun updatePrePeakStagnationWatchdog(avgElbowAngle: Double) {
        if (!repActive || reachedPeak) return

        prePeakMinElbowAngle = minOf(prePeakMinElbowAngle, avgElbowAngle)
        prePeakMaxElbowAngle = maxOf(prePeakMaxElbowAngle, avgElbowAngle)
        prePeakStagnationFrameCount++

        if (prePeakStagnationFrameCount < 75) return

        val angularRange = prePeakMaxElbowAngle - prePeakMinElbowAngle
        val formattedRange = "%.2f".format(angularRange)
        Log.d("ShoulderPressDetector", "Pre-peak stagnation range: $formattedRange")

        if (angularRange < 6.0) {
            repActive = false
            reachedPeak = false
            repFrameCount = 0
            waitingForNextPeak = false
            upStabilityCount = 0
            downStabilityCount = 0
            maxAsymmetry = 0.0
            isArmed = false
            clearPrePeakStagnationWatchdog()
            Log.d("ShoulderPressDetector", "Pre-peak stagnation reset")
            return
        }

        clearPrePeakStagnationWatchdog()
    }

    private fun clearPrePeakStagnationWatchdog() {
        prePeakMinElbowAngle = Double.POSITIVE_INFINITY
        prePeakMaxElbowAngle = Double.NEGATIVE_INFINITY
        prePeakStagnationFrameCount = 0
    }

    /**
     * Synchronized activation: fires repActive early when the detector is already armed
     * and the upstream movement-start signal becomes true.
     * Old angle-crossing path (avgElbowAngle > 105.0) is preserved as backup.
     */
    fun syncMovementStart(pressMovementStarted: Boolean) {
        if (coachingTracker != null) return
        if (!pressMovementStarted || !isArmed || repActive) return
        repActive = true
        isArmed = false
        repFrameCount = 1
        reachedPeak = false
        maxAsymmetry = 0.0
        activationStartAngle = latestAvgElbowAngle
        localMaxAngle = latestAvgElbowAngle
        clearPrePeakStagnationWatchdog()
        val formattedAngle = "%.2f".format(latestAvgElbowAngle)
        Log.d("ShoulderPressDetector", "Synchronized activation: avg elbow=$formattedAngle")
    }

    override fun isRepActive(): Boolean = coachingTracker?.isActive ?: repActive

    fun hasArmedInitialPosition(): Boolean = coachingTracker?.isArmed ?: hasSeenInitialDown

    /**
     * Shutdown-finalization validity guard.
     * Returns true only if there is an active rep that has already reached its peak.
     * Prevents fake shutdown reps (idle-standing or mid-descent with no peak) from being preserved.
     */
    fun shouldPreserveActiveRepOnShutdown(): Boolean {
        if (coachingTracker != null) return false
        return if (repActive && reachedPeak) {
            Log.d("ShoulderPressDetector", "Shutdown preserve: ALLOWED (repActive=true, reachedPeak=true)")
            true
        } else {
            Log.d("ShoulderPressDetector", "Shutdown preserve: DENIED (repActive=$repActive, reachedPeak=$reachedPeak)")
            false
        }
    }

    override fun finalizeSession(): Int {
        coachingTracker?.let { it.finish(); return it.count }
        if (repActive && reachedPeak && repFrameCount >= 15) {
            repCount++
            Log.d("ShoulderPressDetector", "Final rep added at session end. Total: $repCount")
            repActive = false
        }
        return repCount
    }

    override fun reset() {
        super.reset()
        legacyInterfaceUsed = false
        coachingTracker = null
        repCount = 0
        repActive = false
        reachedPeak = false
        repFrameCount = 0
        waitingForNextPeak = false
        upStabilityCount = 0
        downStabilityCount = 0
        isArmed = false
        hasSeenInitialDown = false
        latestAvgElbowAngle = 0.0
        activationStartAngle = 0.0
        localMaxAngle = 0.0
        clearPrePeakStagnationWatchdog()
        Log.d("ShoulderPressDetector", "State reset")
    }
}
