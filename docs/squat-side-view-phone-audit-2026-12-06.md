# Squat phone audit — 6 December 2026

## Finding

The v0.15 zero-count side-view attempts used the pose engine's weak LEFT leg stream. The RIGHT leg was much more reliable. Replaying the same saved phone observations with the right leg recovers observed side-view cycles without changing the counter, model or quality thresholds. This establishes a selected-landmark tracking mismatch as the immediate cause in these recordings. It does not establish whether the owner's anatomical side interpretation or the pose engine's labels were wrong, nor validate automatic side switching.

The new squat screen does not call the Iteration 2 `RepDetector`. Its call path is `SquatCoachActivity` → `SquatCoachCapture` → `SquatCoachSession` → `SquatGeometry.measure` → `CurlCycleObserver(SquatCoachSettings.observer)`. The observer tracks bending/straightening of a supplied angle with squat-specific timing/travel settings. Training and live code use the selected hip–knee–ankle pixel angle. Classifier inference is separate and follows a completed observation. A front-view projected angle can produce counted cycles; that does not validate front-view depth assessment.

## Source and method

Owner export: `C:/Users/abdul/Downloads/REP_AI_squat_sets_1796547445405.zip` (5,450,672 bytes). Unmodified extracted files, detailed audit and diagnostic replays are under workspace `work/rep-ai/squat-phone-2026-12-06/1796547445405/`.

All three records identify `vivo V2438`, Android SDK35, v0.15, rear portrait camera, GPU with no fallback, and the expected loaded trained model. Geometry is upright 480×640 from 640×480/rotation90. Actual sampling is about 6.66–6.69 Hz, median150ms, maximum200ms. No general source-frame stall above the frozen400ms counter limit was found. All saved MP4s decode (204 / 58 / 102 frames). The side-view videos and front-view video were visually inspected through timestamped contact sheets.

No app code, trained parameters, frozen quality settings, original exports or recorded decisions were changed. Diagnostic helpers use the compiled v0.15 core and exported pose samples. For the originally selected left side, replay reproduced saved cycle statuses, clocks, count, input exclusions and output states; numeric checks tolerate 1e-8 cross-platform arithmetic differences.

## Results

| Recording suffix | Visually observed view | Selected-side result | Alternative RIGHT replay (offline hypothesis) |
| --- | --- | --- | --- |
| 6929491 | Mainly side; also turns, camera movement and different performers | LEFT: 0 reps; 2 interrupted observations | 5 observed cycles; 2 reference-depth, 3 unknown; also interrupted/unfinished observations |
| 6995344 | Side view; starts during a movement and camera is moved at end | LEFT: 0 reps; no usable counting frames | 2 complete cycles, both reference-depth under unchanged gates |
| 7110508 | Front view | LEFT: 8 counted; all 8 depth UNKNOWN | 8 counted; all 8 depth UNKNOWN |

The first mixed recording is not a clean single-person set or rep-count benchmark. The second recording contains two fully observed subsequent squat cycles; its leading partial movement is not promoted to a completed rep.

### Selected-leg evidence

Counting requires valid hip/knee/ankle coordinates and minimum visibility/presence0.5. Depth classification requires minimum0.8 and further sampling/coverage checks.

- First side recording, LEFT:115/411 usable counting observations, **0/411** depth-confident; median confidence0.402. RIGHT:281 usable,234 depth-confident. Missing poses and out-of-frame data also occur while the camera is moved.
- Second side recording, LEFT:**0/116** usable counting observations, maximum confidence0.495, median0.363. RIGHT:101/116 counting-usable and depth-confident, median0.929. The final camera movement accounts for additional missing/invalid frames.
- The engine's left knee is the principal visibility bottleneck in these side recordings. An anatomical side selection does not itself guarantee that the pose engine will label and track that side well.

### Why front view counted but depth was unknown

The front recording supplied all204 frames above counting confidence0.5. Its eight counted reps remained unknown: six failed stricter measurement quality (low reliable fraction, reliable-sample gaps and missing reliable bottom evidence), while two had valid features but fell inside the classifier's abstention margin (scores0.228 and0.266; reference requires≤0.2). Those quality gaps reflect low-confidence samples, despite timely incoming frames. The app did not automatically recognize a front view; its view checkbox only records the user's declaration. Front view remains outside this depth model's supported setup.

## Next microstep and product gap

Use v0.15, keep the same side-view position and facing direction, choose **Right side** (the reliable landmark stream in these recordings), wait standing for readiness, perform two normal squats, hold standing briefly, Finish and export. This is the next physical live acceptance check; the offline result is not a guarantee that the new phone set will pass.

The UI currently does not clearly show which leg landmarks it is using or provide a sustained pre-start selected-leg quality check. After confirming the two-rep test, add a clear selected-leg indicator and a readiness warning when that leg is unreliable, including an explicit user-confirmed alternative when appropriate. Pin the chosen side throughout a set. Do not silently swap legs or lower thresholds to produce counts. Further side-view depth/counter validation and the squat review/reference UI remain open.

Reproduce the data audit with `work/audit-squat-phone-export.py` (global Python3.10), and native replay with `work/replay-squat-phone-export.ps1`. The frozen training evaluation remains unchanged and must not be reported as new-person live accuracy.
