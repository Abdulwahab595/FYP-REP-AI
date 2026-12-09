# v0.4 phone trial — latest recording in 5-10.1.zip

Started 5 October 2026 at 15:29:44 Pakistan time. Right arm selected; vivo V2438; app 0.4-curl-coach-preview. The owner confirms eight normal physical reps, another person holding the phone and pressing Finish, and hearing a voice without understanding the words at distance.

| Check | Finding |
|---|---|
| Physical / app count | 8 reported / 8 detected |
| Recorded samples | 306 over 43.401 seconds (about 7 samples/sec) |
| Tracking | No recorded selected-arm quality failures; maximum sample gap 200 ms |
| Incomplete extension | 0 flagged, 7 assessed, 1 unknown |
| Upper-arm movement | 0 flagged, 7 assessed, 1 unknown |
| End | Manual Finish; no unfinished movement added |

Rep 8 was counted but unassessed. Its retained endpoint window spanned 500 ms with 3.399774 degrees of smoothed-angle variation, exceeding the 3-degree tolerance. The final angle was 3.995033 degrees below the pending peak, also exceeding that tolerance. The final frame was fresh (256 ms before Finish), so this was not a lost/stale-camera failure. Finish came 2.406 seconds after the eighth count. The code's `return_not_settled` result matches both checks.

Independent recomputation matches all eight saved observer endpoints. All seven resolved measurement windows match the original frames through their resolved return timestamp. No app source, threshold, APK or original recording was changed during this audit.

The result supports counting and the saved assessment pipeline on this one normal set. The setup was handheld despite the app's side-view declaration, so it does not complete fixed-tripod validation. JSON cannot distinguish physical motion, camera variation and tracking noise or verify full exercise form. Spoken words were not confirmed. Error detection on deliberate fault sets remains untested in this phone checkpoint.

Next microstep: repeat one normal eight-rep set with the phone fixed on a tripod. Keep the phone fixed while another person taps Finish, turn up media volume, and export the recording. Investigate/tune the final-return gate only after checking this controlled setup; do not loosen it solely to make this example pass.

Source entry: `coach_right_1791196184341_b9d97c66-e456-45f8-b0c1-699f64b734f6.json`. Full provenance, per-rep results and numeric evidence: `phone-coach-last-recording-2026-10-05.json`.
