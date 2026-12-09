# 🚀 DATASET COLLECTION TOOL — MASTER SPECIFICATION (ITERATION 2)

---

# 🧠 1. PURPOSE

This document defines the **complete, production-grade specification** for the Dataset Collection Tool used in Iteration 2.

The goal is to build a **high-quality, structured, and scalable human movement dataset** that enables:

* Real-time exercise correction
* Voice-based AI coaching
* Personalization
* Injury prevention

⚠️ This tool is the **foundation of the entire product**.
If this system is incorrect or inconsistent → model performance will fail.

---

# 🧠 2. CORE PRINCIPLES

1. **Consistency > Complexity**
2. **Data Quality > Quantity**
3. **Deterministic Logic > Heuristics**
4. **Structured Output > Raw Video Storage**
5. **Rep-level learning (NOT frame-level learning)**

---

# 🧠 3. SYSTEM PIPELINE

```
Camera Input
   ↓
Pose Detection (MediaPipe)
   ↓
Feature Extraction (Angles, Velocity, Phase)
   ↓
Rep Detection (Segmentation)
   ↓
Label Assignment
   ↓
JSON Storage
   ↓
Dataset
```

---

# 🧠 4. USER FLOW

## 4.1 Setup Screen

User selects:

* Exercise:

    * Squat
    * Bicep Curl
    * Shoulder Press

* Label (depends on exercise)

---

## 4.2 Recording Screen

UI Components:

* Live Camera Feed
* Skeleton Overlay (pose visualization)
* Start Button
* Stop Button

---

## 4.3 Post Recording Screen

* Display number of detected reps
* Options:

    * Save Session
    * Discard Session

---

# 🧠 5. EXERCISE CONFIGURATION

Each exercise must have **independent configuration logic**.

---

# 🔶 5.1 SQUAT CONFIGURATION

## Labels

* correct
* back_bent
* knee_forward
* shallow
* asymmetry

---

## Key Joints

* hip
* knee
* ankle
* shoulder

---

## Features

* knee_angle
* hip_angle
* back_angle
* hip_velocity
* phase

---

## Rep Detection

Primary Signal: **hip Y-position**

Rep = Down → Up cycle

---

## Threshold Rules

* back_bent → back_angle < 160°
* knee_forward → knee_x > toe_x
* shallow → hip_y > knee_y
* asymmetry → |left_angle - right_angle| > threshold

---

# 🔶 5.2 BICEP CURL CONFIGURATION

## Labels

* correct
* elbow_moving
* partial_range
* fast_swing

---

## Key Joints

* shoulder
* elbow
* wrist

---

## Features

* elbow_angle
* elbow_position_change
* velocity
* phase

---

## Rep Detection

Primary Signal: **elbow_angle**

Rep = Extend → Flex → Extend

---

## Threshold Rules

* elbow_moving → elbow displacement > threshold
* partial_range → max flexion not reached
* fast_swing → velocity > threshold

---

# 🔶 5.3 SHOULDER PRESS CONFIGURATION

## Labels

* correct
* back_arch
* incomplete_extension
* uneven_press

---

## Key Joints

* shoulder
* elbow
* wrist
* hip

---

## Features

* elbow_angle
* back_angle
* symmetry
* velocity

---

## Rep Detection

Primary Signal: **elbow vertical movement**

Rep = Down → Up → Down

---

## Threshold Rules

* back_arch → back_angle < threshold
* incomplete_extension → elbow_angle not near 180°
* uneven_press → left/right mismatch

---

# 🧠 6. FEATURE EXTRACTION STANDARD

Each frame must follow a **strict schema**:

```json
{
  "frame_id": int,
  "timestamp": float,
  "features": {
    "knee_angle": float,
    "hip_angle": float,
    "back_angle": float,
    "elbow_angle": float,
    "velocity": float,
    "phase": "up/down"
  }
}
```

Rules:

* Missing values are NOT allowed
* Same structure across all exercises
* Units must remain consistent

---

# 🧠 7. REP DETECTION ENGINE

## Logic

1. Track primary signal
2. Detect peaks and troughs
3. Identify full cycles

---

## Constraints

* Minimum frames per rep
* Ignore incomplete cycles
* Smooth noisy signals

---

## Output

```
session → [rep1, rep2, rep3...]
```

---

# 🧠 8. LABELING SYSTEM

## Phase 1 (Fast Labeling)

* Label selected before recording
* Applies to entire session

---

## Phase 2 (Refined Annotation)

* Review each rep
* Correct label if needed

---

## Rules

* Label per rep
* No subjective labels
* Must follow defined thresholds

---

# 🧠 9. JSON STORAGE SPECIFICATION

## Structure

```json
{
  "session_id": "string",
  "user_id": "string",
  "exercise": "string",
  "label": "string",
  "fps": 30,
  "reps": [
    {
      "rep_id": int,
      "frame_count": int,
      "frames": [...]
    }
  ]
}
```

---

## File Naming Convention

```
exercise_label_user_session.json
```

---

## Folder Structure

```
dataset/
  squat/
    correct/
    back_bent/
  bicep/
    correct/
  shoulder_press/
```

---

# 🧠 10. DATA QUALITY CONTROL

## Requirements

* Balanced dataset (equal reps per label)
* No missing frames
* No extreme noise
* Consistent structure

---

## Reject Samples If

* Pose not detected
* Rep incomplete
* Sudden spikes
* Incorrect labeling

---

# 🧠 11. MULTI-USER SUPPORT

## Requirements

* Minimum 3 users
* Ideal 5–8 users

---

## Stored Field

```json
"user_id": "user_01"
```

---

# 🧠 12. PERFORMANCE REQUIREMENTS

* 25–30 FPS processing
* Lightweight computation
* No heavy ML during collection

---

# 🧠 13. ERROR HANDLING

System must detect:

* Pose missing
* User out of frame
* Poor lighting

---

## User Feedback

* “Move back”
* “Full body not visible”
* “Tracking lost”

---

# 🧠 14. DATA COLLECTION STRATEGY

## Session Rules

* 8–12 reps per session
* 1 label per session

---

## Dataset Target

* 100–150 reps per label
* Balanced across users

---

# 🧠 15. DATA PIPELINE AFTER COLLECTION

```
JSON Files
   ↓
Extract Reps
   ↓
Convert to Fixed-Length Sequences (30 frames)
   ↓
Create X (features) and y (labels)
   ↓
Train/Test Split
   ↓
Model Training (TCN)
```

---

# 🧠 16. SUCCESS CRITERIA

System is correct if:

* Rep detection is accurate
* Labels are consistent
* Data is balanced
* JSON structure is uniform
* Multi-user data exists

---

# 🧠 17. CRITICAL RISKS

## Risk 1: Incorrect Labels

→ Mitigation: strict rules + review

## Risk 2: Noisy Data

→ Mitigation: filtering + rejection

## Risk 3: Inconsistent Format

→ Mitigation: enforced schema

---

# 🧠 18. FINAL PRODUCT ALIGNMENT

This dataset enables:

* Real-time feedback
* Voice coaching
* Personalized training
* Injury prevention

---

# 🧠 19. FINAL PRINCIPLE

> “We store sessions, but we learn from repetitions.”

---

# 🧠 20. FINAL NOTE (READ CAREFULLY)

This tool defines:

* Data quality
* Model performance
* Product success

If implemented correctly → scalable AI trainer
If implemented poorly → unusable dataset

---

# 🚀 END OF SPECIFICATION
