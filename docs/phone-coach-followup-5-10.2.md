# Phone follow-up — 5-10.2.zip

The eight entries already present in 5-10.1.zip are byte-identical. Two new right-selected v0.4 sessions were added at 16:13:21 and 16:16:27 Pakistan time on 5 October. Both have eight observed cycles, seven assessed reps with neither targeted error flagged, and one unassessed final rep. The owner confirms the newest set was eight normal physical reps and Finish was pressed after the short audio. Earlier new set's physical count/intent is not separately confirmed.

## Latest recording, 16:16:27

426 frames over 45.767 seconds. All frames through the eighth count pass counting-quality checks. Tracking first fails 1.100 seconds after that count (`selected_arm_not_visible`), which invalidates the pending final return. There are 50 quality-failed samples after the eighth count. Manual Finish occurs 8.571 seconds after the count. Thus the final unknown is due to lost tracking before Finish, not the stability failure seen in the earlier ZIP. JSON does not establish whether the user moved, the phone moved, or pose tracking failed.

## Earlier new recording, 16:13:21

416 frames; no recorded counting-quality failures. The final 400 ms window has only 1.707256 degrees of smoothed variation, but its final angle (173.852015 degrees) is 4.644778 degrees below the pending peak (178.496793 degrees). The 3-degree peak-distance condition fails despite a fresh frame and stable recent window. This repeated final-rep uncertainty is an app usability/ending-policy concern to investigate; do not call the eighth rep incorrect or loosen rules solely to fit these recordings.

## Owner clarification and next decision

The owner has no tripod available and confirms the heard speech was approximately “8 reps completed/reached.” This supports target-announcement playback, not mistake-correction playback. A securely supported stationary phone on a shelf/table with a clear side view is an acceptable way to test without buying a tripod. Merely lacking a tripod does not prove these new recordings were handheld.

The owner confirms the latest set was eight normal reps and Finish was pressed after the short audio; whether there was movement/phone handoff before Finish was not explicitly established. Do not infer a particular cause from the tracking loss. Avoid repeatedly requesting full identical normal sets: count/normal-form behavior has useful evidence, while final-return handling and fault-detection tests remain outstanding. Use a securely stationary phone support for the next targeted test. If a finish-handling test is needed, a short set can isolate it.

Audit includes source hashes and exact measurement-window consistency checks. No APK, source code, thresholds or original data changed. Full evidence: phone-coach-followup-5-10.2.json.
