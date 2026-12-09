# 🚀 TECHNICAL IMPLEMENTATION MANUAL

## Dataset Collection App (Iteration 2)

---

# 🧠 1. TECH STACK (FIXED — DO NOT CHANGE)

* Language: **Kotlin**
* Platform: **Android (Native)**
* Camera: **CameraX**
* Pose Detection: **MediaPipe Pose Landmarker**
* Storage: **Local JSON (Internal Storage)**
* Concurrency: **Kotlin Coroutines**
* Architecture: **MVVM (simplified)**

---

# 🧠 2. PROJECT STRUCTURE

```text
app/
 ├── ui/
 │    ├── MainActivity.kt
 │    ├── SetupFragment.kt
 │    ├── RecordingFragment.kt
 │    └── ResultFragment.kt
 │
 ├── camera/
 │    └── CameraManager.kt
 │
 ├── pose/
 │    └── PoseEstimator.kt
 │
 ├── features/
 │    └── FeatureExtractor.kt
 │
 ├── rep/
 │    └── RepDetector.kt
 │
 ├── storage/
 │    └── JsonManager.kt
 │
 ├── model/
 │    ├── FrameData.kt
 │    ├── RepData.kt
 │    └── SessionData.kt
 │
 └── utils/
      └── MathUtils.kt
```

---

# 🧠 3. DATA FLOW (STRICT)

```text
Camera Frame
   ↓
PoseEstimator
   ↓
FeatureExtractor
   ↓
Frame Buffer
   ↓
RepDetector
   ↓
Session Builder
   ↓
JsonManager
```

---

# 🧠 4. CORE DATA MODELS

---

## FrameData.kt

```kotlin
data class FrameData(
    val frameId: Int,
    val timestamp: Double,
    val kneeAngle: Double?,
    val hipAngle: Double?,
    val backAngle: Double?,
    val elbowAngle: Double?,
    val velocity: Double,
    val phase: String
)
```

---

## RepData.kt

```kotlin
data class RepData(
    val repId: Int,
    val frames: List<FrameData>
)
```

---

## SessionData.kt

```kotlin
data class SessionData(
    val sessionId: String,
    val userId: String,
    val exercise: String,
    val label: String,
    val fps: Int,
    val reps: List<RepData>
)
```

---

# 🧠 5. CAMERA MODULE

## CameraManager.kt

Responsibilities:

* Initialize CameraX
* Provide frame stream
* Send frames to PoseEstimator

---

### Core Function

```kotlin
fun startCamera(frameCallback: (ImageProxy) -> Unit)
```

---

# 🧠 6. POSE ESTIMATION

## PoseEstimator.kt

Use MediaPipe to extract:

* shoulder
* hip
* knee
* ankle
* elbow
* wrist

---

### Output

```kotlin
data class PoseLandmarks(
    val joints: Map<String, Pair<Float, Float>>
)
```

---

# 🧠 7. FEATURE EXTRACTION

## FeatureExtractor.kt

---

## 🔹 Angle Calculation (CRITICAL)

Use vector math:

```kotlin
fun calculateAngle(a: PointF, b: PointF, c: PointF): Double {
    val ab = PointF(a.x - b.x, a.y - b.y)
    val cb = PointF(c.x - b.x, c.y - b.y)

    val dot = (ab.x * cb.x + ab.y * cb.y)
    val magAB = sqrt(ab.x * ab.x + ab.y * ab.y)
    val magCB = sqrt(cb.x * cb.x + cb.y * cb.y)

    return Math.toDegrees(acos(dot / (magAB * magCB)))
}
```

---

## 🔹 Velocity

```kotlin
velocity = (currentPosition - previousPosition) / deltaTime
```

---

## 🔹 Phase Detection

```kotlin
if (velocity > 0) phase = "up" else "down"
```

---

## 🔹 Output

Returns `FrameData`

---

# 🧠 8. REP DETECTION ENGINE

## RepDetector.kt

---

## 🔹 Internal State

```kotlin
var currentRepFrames = mutableListOf<FrameData>()
var reps = mutableListOf<RepData>()
var phaseState = "idle"
```

---

## 🔹 Logic (Generic)

```kotlin
if (phase == "down") state = "descending"
if (phase == "up" && state == "descending") {
    state = "ascending"
}

if (state == "ascending" && reachedTop) {
    finalizeRep()
}
```

---

## 🔹 finalizeRep()

```kotlin
fun finalizeRep() {
    if (currentRepFrames.size > MIN_FRAMES) {
        reps.add(RepData(repId++, currentRepFrames))
    }
    currentRepFrames = mutableListOf()
}
```

---

# 🧠 9. SESSION MANAGEMENT

---

## Recording State

```kotlin
enum class RecordingState {
    IDLE, RECORDING, PROCESSING
}
```

---

## Flow

* Start → clear buffers
* Recording → collect frames
* Stop → run rep detection
* Save → JSON

---

# 🧠 10. JSON STORAGE

## JsonManager.kt

---

## Save Function

```kotlin
fun saveSession(session: SessionData) {
    val json = Gson().toJson(session)
    file.writeText(json)
}
```

---

## Path

```text
/storage/emulated/0/Android/data/<app>/files/dataset/
```

---

# 🧠 11. UI IMPLEMENTATION

---

## SetupFragment

* Dropdown: Exercise
* Dropdown: Label
* Button: Start

---

## RecordingFragment

* Camera Preview
* Overlay Skeleton
* Stop Button

---

## ResultFragment

* Show reps count
* Save / Discard

---

# 🧠 12. ERROR HANDLING

---

## Cases

### Pose not detected

```kotlin
if (landmarks == null) skip frame
```

---

### Low confidence

* discard frame
* show warning

---

### Rep too short

```kotlin
if (frames < threshold) ignore
```

---

# 🧠 13. PERFORMANCE RULES

* Run pose detection on background thread
* UI must not block
* Buffer size limited

---

# 🧠 14. CONFIGURATION CONSTANTS

---

```kotlin
const val MIN_FRAMES_PER_REP = 20
const val MAX_FRAMES_PER_REP = 60
const val FPS = 30
```

---

# 🧠 15. FINAL EXECUTION FLOW

```text
Start Recording
   ↓
Capture Frames
   ↓
Extract Pose
   ↓
Compute Features
   ↓
Detect Reps
   ↓
Build Session
   ↓
Save JSON
```

---

# 🧠 16. TESTING CHECKLIST

✔ Angles correct
✔ Velocity stable
✔ Reps detected correctly
✔ JSON valid
✔ Labels attached

---

# 🧠 17. FINAL ENGINEERING RULE

> “No step should rely on guesswork — every value must be computed or defined.”

---

# 🚀 END OF TECHNICAL MANUAL
