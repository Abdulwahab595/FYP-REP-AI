# REP-AI code walkthrough

Open `REP-AI.code-workspace` from the project root in VS Code. The Explorer labels this folder **REP-AI**. This is the current project source used for the v0.26 build.

## Step 1 The main folders

```text
REP-AI
├── android
│   └── app/src
│       ├── main/java      Phone application code in Kotlin
│       ├── main/assets    Pose task, classifier parameters and review interface
│       └── test           Automated application logic checks
├── ml
│   ├── src               Python feature and model logic
│   ├── tools             Preparation, training, evaluation and export entry points
│   ├── config            Versioned experiment settings
│   └── models            Versioned trained artifacts and evaluation evidence
└── docs                  Code guides and implementation evidence
```

**`android/` is what runs on the phone.** It opens the camera, obtains pose landmarks, follows the movement, counts reps, produces the relevant assessment, speaks guidance and saves the set for review.

**`ml/` is where we prepare features and fit/evaluate custom classifiers.** A training run produces learned parameters. Android reads the exported parameters to calculate a result during exercise. Training and using a trained model are different operations.

**`docs/` explains the implementation and its verification.** Start with this short walkthrough. Use [CODE_REVIEW_GUIDE.md](CODE_REVIEW_GUIDE.md) when a reviewer asks to see a particular part of the logic.

## Two things to understand first

**The code separates counting from form assessment.** A shallow squat can still be a completed repetition. An unreliable measurement can remain unassessed rather than being labelled correct.

**A model JSON and a saved-session JSON serve different purposes.** A classifier asset contains learned values such as means, scales, coefficients and an intercept. A saved-session record contains the person's observed movement, rep boundaries, results and feedback. Creating a session JSON is not model training.

The generic MediaPipe pose task estimates body landmarks. The exercise checks then use selected landmarks and biomechanical movement measurements. Curls and shoulder press use the trained custom classifiers in their current coaching paths. The current home-card squat coach uses depth geometry and its movement safeguard; the newer general trained squat candidate is separate.

## The first source file to open

[ExerciseSelectionActivity.kt](../android/app/src/main/java/com/repai/dataset/armcheck/ExerciseSelectionActivity.kt) defines the exercise-selection screen and selects the correct coach when a card is tapped.

Its `coachIntent` function routes:

- **Bicep curl** to `ArmCheckActivity`.
- **Squat** to `SquatCoachActivity` in direct mode.
- **Shoulder press** to `ShoulderCoachActivity`.

This is the current launcher. Earlier collection-screen code is retained elsewhere in the project as development history.

## Walkthrough order

We will cover one stage at a time: exercise selection and camera capture; landmarks and rep counting; features and assessment; voice and saved results; recorded-person review; then evaluation evidence. At each stage, the corresponding presentation explanation should use the same terms and match the active code path.

For this first step, remember: **Android runs the coaching app, ML prepares and trains the custom models, and Docs explains the implementation and evidence.**
