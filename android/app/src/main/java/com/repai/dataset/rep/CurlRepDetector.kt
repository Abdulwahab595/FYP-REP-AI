package com.repai.dataset.rep

import android.util.Log

/**
 * Detects Bicep Curl repetitions based on elbow phase transitions.
 * Peaks at "up" (contracted) and ends at "down" (extended).
 */
class CurlRepDetector : RepDetector() {

    private var repCount: Int = 0
    private var repActive: Boolean = false
    private var reachedPeak: Boolean = false
    private var repFrameCount: Int = 0
    private var waitingForNextPeak: Boolean = false
    
    private var upStabilityCount: Int = 0
    private var downStabilityCount: Int = 0
    private var hasSeenInitialDown: Boolean = false
    private var activationStartAngle: Double? = null
    private var latestElbowAngle: Double = 180.0
    private var localMinAngle: Double? = null
    private var relativeReturnStabilityCount: Int = 0
    private var postCompletionReturnAngle: Double? = null
    private var latestPhase: String = "down"
    private var preActivationDownFrames: Int = 0

    // Stagnation watchdog: detects zombie pre-peak idle reps
    private var stagnationMinAngle: Double = Double.MAX_VALUE
    private var stagnationMaxAngle: Double = -Double.MAX_VALUE
    private var stagnationFrameCount: Int = 0

    companion object {
        private const val REQUIRED_DOWN_STABILITY = 10
        private const val MIN_ACTIVATION_TRAVEL = 15.0
        private const val MIN_PEAK_CONTRACTION = 35.0
        private const val MIN_PEAK_REVERSAL = 15.0
        private const val RELATIVE_COMPLETION_MARGIN = 15.0
        private const val REQUIRED_RELATIVE_RETURN_STABILITY = 5
        private const val PRE_ACTIVATION_IDLE_RESET_FRAMES = 45
        private const val STAGNATION_WINDOW_FRAMES = 75
        private const val STAGNATION_RANGE_THRESHOLD = 6.0
    }

    override fun processFrame(
        phase: String,
        kneeAngle: Double,
        leftElbowAngle: Double,
        rightElbowAngle: Double
    ): Boolean {
        return processCurl(phase, leftElbowAngle)
    }

    /**
     * Processes each frame's phase and returns true if a repetition was just completed.
     */
    private fun processCurl(phase: String, elbowAngle: Double): Boolean {
        var repDetected = false
        latestElbowAngle = elbowAngle
        latestPhase = phase

        // Track stability for transitions
        if (phase == "up") {
            upStabilityCount++
        } else {
            upStabilityCount = 0
        }

        if (phase == "down") {
            downStabilityCount++
        } else {
            downStabilityCount = 0
        }

        // Guard: Ensure system only starts counting AFTER user reaches a stable down position
        if (!hasSeenInitialDown) {
            if (phase == "down" && downStabilityCount >= 3) {
                hasSeenInitialDown = true
                Log.d("CurlRepDetector", "Initial DOWN position detected - system armed")
            }
            return false
        }

        // 1. Rep START logic
        if (!repActive) {
            if (waitingForNextPeak) {
                val completionAngle = postCompletionReturnAngle
                val resetTravel = if (completionAngle == null) {
                    0.0
                } else {
                    completionAngle - elbowAngle
                }

                if (completionAngle != null && resetTravel >= MIN_ACTIVATION_TRAVEL) {
                    waitingForNextPeak = false
                    activationStartAngle = completionAngle
                    postCompletionReturnAngle = null
                    Log.d(
                        "CurlRepDetector",
                        "Wait-lock reset: travel=${"%.2f".format(resetTravel)}"
                    )
                } else {
                    return false
                }
            }
        } else {
            // 2. Active rep tracking
            repFrameCount++

            updateRelativePeak(elbowAngle)

            // Stagnation watchdog: abort zombie pre-peak rep if angle barely moves
            if (handleStagnationTracking(elbowAngle)) {
                return false
            }

            // 3. Rep END condition
            // End rep when arm is extended back to "down" position
            val isFullyExtended = phase == "down" && elbowAngle > 165.0 && downStabilityCount >= 3
            val isRelativeReturn = updateRelativeReturnStability(elbowAngle)

            val completionSource = when {
                reachedPeak && isFullyExtended -> "full extension"
                reachedPeak && isRelativeReturn -> "relative return"
                else -> null
            }

            if (completionSource != null) {
                repCount++
                repActive = false
                reachedPeak = false
                repDetected = true
                waitingForNextPeak = true

                // Reset counts for next rep
                upStabilityCount = 0
                downStabilityCount = 0
                relativeReturnStabilityCount = 0
                postCompletionReturnAngle = elbowAngle
                activationStartAngle = null
                localMinAngle = null

                Log.d(
                    "CurlRepDetector",
                    "Bicep Curl rep ended via $completionSource. Total Count: $repCount"
                )
            }
        }

        return repDetected
    }

    private fun updateRelativePeak(elbowAngle: Double) {
        val startAngle = activationStartAngle ?: return
        val currentMin = localMinAngle

        if (currentMin == null || elbowAngle < currentMin) {
            localMinAngle = elbowAngle
            Log.d("CurlRepDetector", "Local minimum updated: ${"%.2f".format(elbowAngle)}")
        }

        if (reachedPeak) {
            return
        }

        val minAngle = localMinAngle ?: return
        val meaningfulTravel = startAngle - minAngle
        val reversal = elbowAngle - minAngle

        if (meaningfulTravel >= MIN_PEAK_CONTRACTION && reversal >= MIN_PEAK_REVERSAL) {
            reachedPeak = true
            Log.d(
                "CurlRepDetector",
                "Relative peak confirmed: travel=${"%.2f".format(meaningfulTravel)} reversal=${"%.2f".format(reversal)}"
            )
        }
    }

    private fun updateRelativeReturnStability(elbowAngle: Double): Boolean {
        if (!reachedPeak) {
            relativeReturnStabilityCount = 0
            return false
        }

        val startAngle = activationStartAngle ?: return false
        val returnThreshold = startAngle - RELATIVE_COMPLETION_MARGIN

        if (elbowAngle >= returnThreshold) {
            relativeReturnStabilityCount++
            Log.d(
                "CurlRepDetector",
                "Relative completion stability: $relativeReturnStabilityCount/$REQUIRED_RELATIVE_RETURN_STABILITY"
            )
        } else {
            relativeReturnStabilityCount = 0
        }

        val isStableReturn = relativeReturnStabilityCount >= REQUIRED_RELATIVE_RETURN_STABILITY
        if (isStableReturn) {
            Log.d(
                "CurlRepDetector",
                "Relative completion success: angle=${"%.2f".format(elbowAngle)} threshold=${"%.2f".format(returnThreshold)}"
            )
        }
        return isStableReturn
    }

    /**
     * Stagnation watchdog: tracks angle range in a rolling window while the rep is
     * active but before the peak has been confirmed. If the elbow barely moves over
     * [STAGNATION_WINDOW_FRAMES] frames (range < [STAGNATION_RANGE_THRESHOLD] degrees)
     * the pre-peak active lifecycle is silently reset so the zombie rep is discarded.
     *
     * Returns true if a stagnation reset was triggered (caller should return false).
     */
    private fun handleStagnationTracking(elbowAngle: Double): Boolean {
        // Guard: only track when pre-peak
        if (reachedPeak) {
            return false
        }

        // Update window range
        if (elbowAngle < stagnationMinAngle) stagnationMinAngle = elbowAngle
        if (elbowAngle > stagnationMaxAngle) stagnationMaxAngle = elbowAngle
        stagnationFrameCount++

        if (stagnationFrameCount < STAGNATION_WINDOW_FRAMES) {
            return false
        }

        // Window complete — evaluate
        val range = stagnationMaxAngle - stagnationMinAngle
        Log.d("CurlRepDetector", "Stagnation window range: ${"%.2f".format(range)} degrees over $STAGNATION_WINDOW_FRAMES frames")

        // Always reset window regardless of outcome
        stagnationMinAngle = Double.MAX_VALUE
        stagnationMaxAngle = -Double.MAX_VALUE
        stagnationFrameCount = 0

        return if (range < STAGNATION_RANGE_THRESHOLD) {
            // Reset pre-peak active lifecycle only
            repActive = false
            reachedPeak = false
            repFrameCount = 0
            activationStartAngle = null
            localMinAngle = null
            relativeReturnStabilityCount = 0
            Log.d("CurlRepDetector", "Stagnation reset triggered: range=${"%.2f".format(range)} < $STAGNATION_RANGE_THRESHOLD")
            true
        } else {
            Log.d("CurlRepDetector", "Stagnation reset skipped: range=${"%.2f".format(range)} >= $STAGNATION_RANGE_THRESHOLD")
            false
        }
    }

    fun syncMovementStart(curlMovementStarted: Boolean) {
        if (!curlMovementStarted || !hasSeenInitialDown || repActive || waitingForNextPeak) {
            if (!curlMovementStarted || !hasSeenInitialDown) {
                activationStartAngle = null
                localMinAngle = null
                relativeReturnStabilityCount = 0
                preActivationDownFrames = 0
            }
            return
        }

        val startAngle = activationStartAngle
        if (startAngle == null) {
            activationStartAngle = latestElbowAngle
            preActivationDownFrames = 0
            return
        }

        val totalTravel = kotlin.math.abs(latestElbowAngle - startAngle)
        if (totalTravel < MIN_ACTIVATION_TRAVEL) {
            if (shouldResetPendingActivation(totalTravel)) {
                clearPendingActivation(
                    "extended/down state persisted before meaningful travel",
                    totalTravel
                )
                return
            }
            Log.d(
                "CurlRepDetector",
                "Synchronized activation blocked: travel=${"%.2f".format(totalTravel)}"
            )
            return
        }

        repActive = true
        reachedPeak = false
        repFrameCount = 1
        localMinAngle = latestElbowAngle
        relativeReturnStabilityCount = 0
        preActivationDownFrames = 0
        stagnationMinAngle = Double.MAX_VALUE
        stagnationMaxAngle = -Double.MAX_VALUE
        stagnationFrameCount = 0
        Log.d(
            "CurlRepDetector",
            "Synchronized activation accepted: travel=${"%.2f".format(totalTravel)}"
        )
    }

    private fun shouldResetPendingActivation(totalTravel: Double): Boolean {
        if (repActive || totalTravel >= MIN_ACTIVATION_TRAVEL) {
            return false
        }

        if (latestPhase == "down") {
            preActivationDownFrames++
        } else {
            preActivationDownFrames = 0
        }

        return preActivationDownFrames >= PRE_ACTIVATION_IDLE_RESET_FRAMES
    }

    private fun clearPendingActivation(reason: String, totalTravel: Double) {
        activationStartAngle = null
        localMinAngle = null
        relativeReturnStabilityCount = 0
        preActivationDownFrames = 0
        Log.d(
            "CurlRepDetector",
            "Pre-activation reset: travel=${"%.2f".format(totalTravel)}"
        )
        Log.d("CurlRepDetector", "Activation cancellation reason: $reason")
    }

    override fun isRepActive(): Boolean = repActive

    /**
     * Finalizes the session by counting an active rep if it was long enough.
     */
    override fun finalizeSession(): Int {
        if (repActive && repFrameCount >= 15) {
            repCount++
            Log.d("CurlRepDetector", "Final rep added at session end. Total: $repCount")
            repActive = false
            localMinAngle = null
            activationStartAngle = null
            relativeReturnStabilityCount = 0
        }
        return repCount
    }

    fun getRepCountOverride(): Int = repCount

    fun hasArmedInitialPosition(): Boolean = hasSeenInitialDown

    override fun reset() {
        super.reset()
        repCount = 0
        repActive = false
        reachedPeak = false
        repFrameCount = 0
        waitingForNextPeak = false
        upStabilityCount = 0
        downStabilityCount = 0
        hasSeenInitialDown = false
        activationStartAngle = null
        latestElbowAngle = 180.0
        localMinAngle = null
        relativeReturnStabilityCount = 0
        postCompletionReturnAngle = null
        latestPhase = "down"
        preActivationDownFrames = 0
        stagnationMinAngle = Double.MAX_VALUE
        stagnationMaxAngle = -Double.MAX_VALUE
        stagnationFrameCount = 0
        Log.d("CurlRepDetector", "State reset")
    }
}
