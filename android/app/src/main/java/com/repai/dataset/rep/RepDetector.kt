package com.repai.dataset.rep

import android.util.Log

/**
 * Detects exercise repetitions based on phase transitions.
 * Aligned with TECHNICAL_IMPLEMENTATION_MANUAL.md section ## 8. REP DETECTION ENGINE
 */
open class RepDetector {

    private var previousPhase: String = "up"
    private var repCount: Int = 0
    private var reachedDown: Boolean = false
    private var lastRepFrameProcessed: Boolean = false
    private var repActive: Boolean = false
    private var repFrameCount: Int = 0
    private var waitingForNextDown: Boolean = false
    
    // Continuity logic: Ignore small flickers unless they persist
    private var upStabilityCount: Int = 0
    private var downStabilityCount: Int = 0
    private var topHoldCount: Int = 0

    companion object {
        private const val REQUIRED_UP_STABILITY = 15
    }

    /**
     * Processes each frame's phase and returns true if a repetition was just completed.
     */
    open fun processFrame(
        phase: String,
        kneeAngle: Double,
        leftElbowAngle: Double,
        rightElbowAngle: Double
    ): Boolean {
        var repDetected = false

        // Track stable downward motion (applies to both idle and active states)
        if (phase == "down") {
            downStabilityCount++
        } else {
            downStabilityCount = 0
        }

        // 1. Rep START logic
        if (!repActive) {
            if (waitingForNextDown) {
                if (downStabilityCount >= 2) {
                    waitingForNextDown = false
                } else {
                    return false
                }
            }

            // Start rep only when DOWN is stable
            if (downStabilityCount >= 2) {
                repActive = true
                reachedDown = true
                repFrameCount = 1
                lastRepFrameProcessed = false
                upStabilityCount = 0
                Log.d("RepDetector", "Rep started (stable down)")
            }
        } else {
            // 2. While repActive is true, continue collecting frames
            repFrameCount++

            // Track how long we've been in the "up" phase
            if (phase == "up") {
                upStabilityCount++
            } else if (phase == "down") {
                // Stabilize DOWN phase during active rep to prevent fragmentation
                if (downStabilityCount >= 2) {
                    if (upStabilityCount >= 2) {
                        Log.d("RepDetector", "Rep merged due to continuity (phase flip back to down)")
                    }
                    reachedDown = true
                    upStabilityCount = 0
                } else {
                    Log.d("RepDetector", "Ignoring phase noise (up→down flicker)")
                }
            }

            // Track stable standing position at the top
            if (kneeAngle > 160.0 && phase == "up") {
                topHoldCount++
            } else {
                topHoldCount = 0
            }

            // 3. STRICT Rep END condition
            // Only end rep when user has reached down AND transitioned to "up" phase for a sustained period
            // OR if the user has returned to a clear standing position (knee > 170 and stable)
            val isSustainedUp = phase == "up" && upStabilityCount >= REQUIRED_UP_STABILITY
            val isAtTopPosition = phase == "up" && kneeAngle > 170.0 && upStabilityCount >= 5

            if (reachedDown && (isSustainedUp || isAtTopPosition)) {
                repCount++
                repActive = false
                reachedDown = false
                lastRepFrameProcessed = true
                repDetected = true

                upStabilityCount = 0
                downStabilityCount = 0
                topHoldCount = 0

                waitingForNextDown = true

                Log.d("RepDetector", "Rep ended. Waiting for real next descent")
            }
        }

        // Debug logging for state tracking
        Log.d("RepDetector", "Phase=$phase Active=$repActive ReachedDown=$reachedDown Count=$repFrameCount reps=$repCount")

        // 4. Update previousPhase AFTER the logic check
        previousPhase = phase
        
        return repDetected
    }

    open fun isRepActive(): Boolean = repActive

    /**
     * If user reached down and ended in up phase, but rep was not counted yet, count it now.
     * Prevents overcounting using lastRepFrameProcessed flag.
     */
    open fun finalizeSession(): Int {
        if (repActive && repFrameCount >= 20) {
            repCount++
            Log.d("RepDetector", "FINAL rep added safely at session end. Count: $repCount")

            repActive = false
            reachedDown = false
            lastRepFrameProcessed = true
        }
        return repCount
    }

    /**
     * Resets the detector state for a new session.
     */
    open fun reset() {
        previousPhase = "up"
        repCount = 0
        reachedDown = false
        lastRepFrameProcessed = false
        repActive = false
        repFrameCount = 0
        waitingForNextDown = false
        upStabilityCount = 0
        downStabilityCount = 0
        topHoldCount = 0
        Log.d("RepDetector", "State reset")
    }
}
