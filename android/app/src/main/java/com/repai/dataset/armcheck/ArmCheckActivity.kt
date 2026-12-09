package com.repai.dataset.armcheck

import android.Manifest
import android.app.AlertDialog
import android.content.pm.PackageManager
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.util.Log
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.speech.tts.TextToSpeech
import android.view.Surface
import android.view.Gravity
import android.view.WindowManager
import android.widget.Button
import android.widget.CheckBox
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.ProgressBar
import android.widget.PopupMenu
import android.widget.TextView
import android.widget.ScrollView
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.AspectRatio
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import com.repai.dataset.R
import java.io.File
import java.util.Locale
import java.util.concurrent.Executors
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class ArmCheckActivity : ComponentActivity() {
    private val worker = Executors.newSingleThreadExecutor()
    private val handler = Handler(Looper.getMainLooper())
    private lateinit var capture: ArmCheckCapture
    private lateinit var preview: PreviewView
    private lateinit var arms: RadioGroup
    private lateinit var left: RadioButton
    private lateinit var right: RadioButton
    private lateinit var start: Button
    private lateinit var finish: Button
    private lateinit var export: Button
    private var exercisesButton: Button? = null
    private lateinit var status: TextView
    private lateinit var counter: TextView
    private lateinit var signals: TextView
    private lateinit var saved: TextView
    private lateinit var progress: ProgressBar
    private lateinit var voiceStatus: TextView
    private lateinit var stage: TextView
    private var displayedCount = 0
    private var showingSummary = false
    private var lastRecord: CurlCoachRecord? = null
    private var movementDialog: CurlMovementDialog? = null
    private val accent = Color.rgb(91, 225, 181)
    private val muted = Color.rgb(167, 182, 198)
    private val warning = Color.rgb(255, 202, 111)
    private var provider: ProcessCameraProvider? = null
    private var boundPreview: Preview? = null
    private var boundAnalysis: ImageAnalysis? = null
    private var rebindAfterSquat = false
    private var selected: ActiveArm? = null
    private var modelReady = false
    private var cameraBound = false
    private var recording = false
    private var saving = false
    private var needsRetry = false
    private var exporting = false
    private var checkingVideo = false
    private var countdown = 0
    private var generation = 0
    private var tone: ToneGenerator? = null
    private var speech: TextToSpeech? = null
    private var speechReady = false
    private var voiceInitializing = true
    private var voiceEnabled = true
    private var setupDialog: AlertDialog? = null
    private var setupVoiceButton: Button? = null
    private var setupVoiceMessage: TextView? = null
    private var setup = CurlCoachSetup.COUNT_ONLY
    private var speechPolicy = CurlSpeechPolicy()

    private fun ui(action: () -> Unit) = runOnUiThread { if (!isDestroyed) action() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        volumeControlStream = AudioManager.STREAM_MUSIC
        buildUi()
        tone = try { ToneGenerator(AudioManager.STREAM_MUSIC, 70) } catch (_: RuntimeException) { null }
        speech = try { TextToSpeech(applicationContext) { result -> ui {
            voiceInitializing = false
            val language = if (result == TextToSpeech.SUCCESS) speech?.setLanguage(Locale.US) else null
            speechReady = language != null && language != TextToSpeech.LANG_MISSING_DATA && language != TextToSpeech.LANG_NOT_SUPPORTED
            speech?.setSpeechRate(0.95f)
            updateVoiceStatus()
        } } } catch (_: RuntimeException) { voiceInitializing = false; updateVoiceStatus(); null }
        capture = ArmCheckCapture(applicationContext,
            onReady = { ui { modelReady = true; status.text = "Choose your working arm. Use a side view."; controls() } },
            onLive = { live -> ui {
                if (live.side != selected) return@ui
                if (!showingSummary && !saving && !needsRetry) {
                    val arm = live.side?.wireName?.replaceFirstChar { it.uppercase() } ?: "Choose an"
                    signals.text = "$arm arm   ·   ${CurlDemoPresentation.time(live.elapsedMs)}"
                }
                if (recording && live.recording) {
                    if (live.count > displayedCount) tone?.startTone(ToneGenerator.TONE_PROP_BEEP, 100)
                    showCount(live.count)
                    if (live.issue != null) speech?.stop()
                    if (!saving) speechPolicy.next(live.sessionId, live.count, live.issue, live.latestAssessment,
                        live.elapsedMs, live.assessmentAtElapsedMs, SystemClock.elapsedRealtime())?.let {
                        speak(it, checkNotNull(live.sessionId))
                    }
                    saved.text = if (live.formCoachingUnavailable) "Form coaching unavailable. Rep counting is on."
                        else if (live.count >= 8 || (live.count > 0 && live.finishState == CurlFinishState.READY))
                        CurlCoachPresentation.finishGuidance(live.finishState)
                        else if (setup == CurlCoachSetup.USER_CONFIRMED_SIDE_VIEW) "Stay side-on · corrections can arrive as the next rep begins"
                        else "Count only · form coaching is off"
                }
                if (countdown == 0 && !saving && !needsRetry && !exporting && !checkingVideo && !showingSummary) {
                    val guidance = CurlCoachGuidance.live(live.side, live.issue, live.otherArmVisible,
                        recording && live.recording, live.armed, live.count, setup, live.formCoachingUnavailable,
                        live.finishState, live.latestAssessment, live.elapsedMs, live.assessmentAtElapsedMs)
                    status.text = guidance.text
                    status.setTextColor(if (guidance.needsAttention) warning else accent)
                }
            } },
            onSaved = { result -> ui {
                recording = false; saving = false; needsRetry = false; countdown = 0; generation++
                showingSummary = true
                showCount(result.record.detectedReps)
                speech?.stop()
                lastRecord = result.record
                saved.text = "Set saved on your phone. Ready for another set."
                status.text = if (result.record.detectedReps >= 8) "Eight-rep target reached." else "Set saved with ${result.record.detectedReps} detected reps."
                status.setTextColor(accent)
                tone?.startTone(ToneGenerator.TONE_PROP_ACK, 250)
                controls()
                if (lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) showSummary()
            } },
            onFailure = { message, retry -> ui {
                speech?.stop()
                recording = false; saving = false; countdown = 0; generation++; needsRetry = retry
                status.text = message
                status.setTextColor(warning)
                controls()
            } })
        arms.setOnCheckedChangeListener { _, id ->
            selected = when (id) { left.id -> ActiveArm.LEFT; right.id -> ActiveArm.RIGHT; else -> null }
            selected?.let { side -> worker.execute { capture.selectPreviewArm(side) } }
            if (!recording) {
                showingSummary = false; showCount(0)
                saved.text = "Side view · selected arm nearest the camera"
            }
            controls()
        }
        start.setOnClickListener { chooseSetup() }
        finish.setOnClickListener {
            if (countdown > 0) {
                generation++; countdown = 0; status.text = "Start cancelled."; controls()
            } else {
                saving = true; speech?.stop(); status.text = "Saving set…"; controls()
                worker.execute { capture.finish("manual_finish") }
            }
        }
        export.setOnClickListener { showMenu() }
        controls()
        val restoreGeneration = generation
        worker.execute {
            val record = CurlSavedSets.latest(File(filesDir, "arm_checks"))
            if (record != null) ui {
                if (lastRecord == null && generation == restoreGeneration && !recording && !saving) {
                    lastRecord = record
                    saved.text = "Previous set available · More options → Last set summary"
                    controls()
                }
            }
        }
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) bindCamera()
        else requestCamera.launch(Manifest.permission.CAMERA)
    }

    private fun buildUi() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val pad = (12 * resources.displayMetrics.density).toInt()
            setPadding(pad, pad, pad, pad)
            setBackgroundColor(Color.rgb(20, 24, 30))
        }
        fun text(value: String, size: Float = 14f) = TextView(this).apply {
            text = value; textSize = size; setTextColor(Color.WHITE); root.addView(this)
        }
        val heading = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        heading.addView(TextView(this).apply { text = "REP-AI"; textSize = 25f; setTextColor(accent); typeface = android.graphics.Typeface.DEFAULT_BOLD }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        if(intent.getBooleanExtra(ExerciseSelectionActivity.EXTRA_FROM_SELECTION,false)) {
            exercisesButton=Button(this).apply {
                setText(R.string.back_to_exercises)
                isAllCaps=false
                setOnClickListener { onBackPressedDispatcher.onBackPressed() }
            }
            heading.addView(exercisesButton)
        }
        export = Button(this).apply { text = "⋮"; textSize = 24f; contentDescription = "More options"; isAllCaps = false }
        heading.addView(export, LinearLayout.LayoutParams((48 * resources.displayMetrics.density).toInt(), LinearLayout.LayoutParams.WRAP_CONTENT))
        root.addView(heading)
        stage = text("BICEP CURL  ·  SET UP", 14f).apply { setTextColor(muted) }
        arms = RadioGroup(this).apply { orientation = RadioGroup.HORIZONTAL }
        left = RadioButton(this).apply { id = android.view.View.generateViewId(); text = "Left arm"; setTextColor(Color.WHITE) }
        right = RadioButton(this).apply { id = android.view.View.generateViewId(); text = "Right arm"; setTextColor(Color.WHITE) }
        left.buttonTintList = ColorStateList.valueOf(accent); right.buttonTintList = ColorStateList.valueOf(accent)
        arms.addView(left, RadioGroup.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        arms.addView(right, RadioGroup.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)); root.addView(arms)
        preview = PreviewView(this).apply { scaleType = PreviewView.ScaleType.FIT_CENTER }
        root.addView(preview, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        counter = text("0 / 8", 58f).apply { gravity = Gravity.CENTER; typeface = android.graphics.Typeface.DEFAULT_BOLD; setTextColor(accent) }
        progress = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 8; progress = 0; progressTintList = ColorStateList.valueOf(accent)
            progressBackgroundTintList = ColorStateList.valueOf(Color.rgb(48, 63, 76))
            contentDescription = "Eight-rep set progress"
        }
        root.addView(progress, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, (8 * resources.displayMetrics.density).toInt()))
        signals = text("Choose your working arm   ·   00:00", 14f).apply { gravity = Gravity.CENTER; setTextColor(muted) }
        status = text("Starting camera…", 16f).apply { minLines = 2; gravity = Gravity.CENTER_VERTICAL }
        saved = text("Side view · selected arm nearest the camera", 12f).apply { setTextColor(muted) }
        val buttons = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        start = Button(this).apply { text = "Set up"; isAllCaps = false; backgroundTintList = ColorStateList.valueOf(accent); setTextColor(Color.rgb(12, 35, 30)) }
        finish = Button(this).apply { text = "Finish"; isAllCaps = false }
        buttons.addView(start, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        buttons.addView(finish, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        root.addView(buttons)
        voiceStatus = text("Preparing voice…", 12f).apply { setTextColor(muted) }
        setContentView(root)
    }

    private fun showCount(count: Int) {
        displayedCount = count
        counter.text = "$count / 8"
        counter.contentDescription = "$count of 8 reps detected"
        progress.progress = count.coerceIn(0, 8)
    }

    private fun showSummary() {
        val record = lastRecord ?: return
        val review = CurlSetReview.from(record)
        val pad = (20 * resources.displayMetrics.density).toInt()
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad / 2, pad, pad)
        }
        fun line(parent: LinearLayout, value: String, size: Float, color: Int, bold: Boolean = false) {
            parent.addView(TextView(this).apply {
                text = value; textSize = size; setTextColor(color)
                if (bold) typeface = android.graphics.Typeface.DEFAULT_BOLD
                setPadding(0, pad / 4, 0, pad / 4)
            }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        }
        line(content, "${review.count} / ${review.target} reps counted", 28f, accent, true)
        line(content, review.details, 14f, muted)
        line(content, review.message, 16f, Color.WHITE)
        for (issue in review.issues) {
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(pad / 2, pad / 2, pad / 2, pad / 2)
                setBackgroundColor(Color.rgb(36, 43, 51))
            }
            content.addView(card, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = pad / 2 })
            line(card, issue.title, 18f, Color.WHITE, true)
            val color = if (issue.flagged > 0 || issue.unknown > 0) warning else accent
            line(card, issue.result, 16f, color)
            line(card, issue.coverage, 14f, muted)
        }
        line(content, "For your next set", 18f, Color.WHITE, true)
        line(content, review.nextSet, 16f, Color.WHITE)
        for (note in review.notes) line(content, note, 14f, muted)
        line(content, "Saved on this phone", 12f, muted)
        val scroll = ScrollView(this).apply {
            isFillViewport = true
            setBackgroundColor(Color.rgb(20, 24, 30))
            addView(content)
        }
        val builder = AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
            .setTitle("Your bicep curl set").setView(scroll)
            .setPositiveButton("Next set") { _, _ -> chooseSetup() }
            .setNegativeButton("Close", null)
        if (review.issues.isNotEmpty()) {
            builder.setNeutralButton("Review movement", null)
        }
        val dialog = builder.create()
        dialog.setOnShowListener {
            // Leave the setup confirmation/countdown in control of starting.
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).isEnabled = start.isEnabled
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setTextColor(accent)
            dialog.getButton(AlertDialog.BUTTON_NEGATIVE).setTextColor(muted)
            if (review.issues.isNotEmpty()) {
                dialog.getButton(AlertDialog.BUTTON_NEUTRAL).apply {
                    setTextColor(accent)
                    setOnClickListener {
                        val movement = CurlMovementReview.from(record)
                        if (movement == null) {
                            Toast.makeText(this@ArmCheckActivity,
                                "This set has too little tracked movement for replay.", Toast.LENGTH_SHORT).show()
                        } else {
                            dialog.dismiss()
                            showMovement(movement)
                        }
                    }
                }
            }
        }
        dialog.show()
    }

    private fun showMovement(review: CurlMovementReview) {
        val dialog = try {
            CurlMovementDialog(this, review)
        } catch (error: Exception) {
            Log.w("CurlMovementReview", "Movement review could not open", error)
            showSummary()
            Toast.makeText(this, "Movement review could not open.", Toast.LENGTH_SHORT).show()
            return
        }
        movementDialog = dialog
        dialog.setOnDismissListener {
            if (movementDialog === dialog) {
                movementDialog = null
                if (lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) showSummary()
            }
        }
        dialog.show()
        dialog.window?.setLayout(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.MATCH_PARENT)
    }

    private fun showMenu() {
        PopupMenu(this, export).apply {
            menu.add(0, 1, 0, "Last set summary").isEnabled = lastRecord != null &&
                !recording && countdown == 0 && !saving && !needsRetry && !exporting
            menu.add(0, 2, 1, "Export sets and videos ZIP").isEnabled =
                savedFiles().isNotEmpty() || diagnosticFiles().isNotEmpty()
            menu.add(0, 3, 2, "About this demo")
            menu.add(0, 4, 3, if (voiceEnabled) "Turn voice off" else "Turn voice on")
            menu.add(0, 5, 4, "Check video capture")
            menu.add(0, 8, 5, "Squat depth · direct preview")
            menu.add(0, 6, 6, "Squat depth · reference setup")
            menu.add(0, 7, 7, "Shoulder press")
            setOnMenuItemClickListener { item ->
                when (item.itemId) {
                    1 -> showSummary()
                    2 -> createZip.launch("REP_AI_curl_sets_${System.currentTimeMillis()}.zip")
                    3 -> AlertDialog.Builder(this@ArmCheckActivity).setTitle("REP-AI · Bicep curl prototype")
                        .setMessage("Live single-arm curl counting, short corrections and a set summary.\n\nChecks incomplete straightening and upper-arm movement. Choose a fixed side view with the working arm nearest the camera. The app relies on your setup confirmation; it cannot reliably detect a wrong view or body turning.\n\nEight is a target: finish lowering, hold, then tap Finish. Unclear or interrupted reps can remain unassessed.\n\nThis prototype combines checks trained using our Iteration 2 dataset with movement rules. Form corrections require agreement; uncertain checks remain unassessed. If the trained checks cannot load, only counting remains available. Voice depends on your phone's speech engine and media volume.")
                        .setPositiveButton("Close", null).show()
                    4 -> { voiceEnabled = !voiceEnabled; if (!voiceEnabled) speech?.stop(); updateVoiceStatus() }
                    5 -> checkVideo()
                    6 -> {
                        rebindAfterSquat = true
                        startActivity(Intent(this@ArmCheckActivity, SquatCoachActivity::class.java))
                    }
                    7 -> {
                        rebindAfterSquat = true
                        startActivity(Intent(this@ArmCheckActivity, ShoulderCoachActivity::class.java))
                    }
                    8 -> {
                        rebindAfterSquat = true
                        startActivity(Intent(this@ArmCheckActivity, SquatCoachActivity::class.java)
                            .putExtra(SquatCoachActivity.EXTRA_REFERENCE_FREE, true))
                    }
                }
                true
            }
            show()
        }
    }

    private fun checkVideo() {
        if (recording || countdown > 0 || saving || needsRetry || exporting || checkingVideo) return
        checkingVideo = true
        speech?.stop()
        status.text = "Checking video saving and playback…"
        saved.text = "This short check uses a built-in colour pattern."
        controls()
        worker.execute {
            try {
                val report = CurlVideoCheck.run(applicationContext)
                ui {
                    checkingVideo = false
                    status.text = if (report.passed) "Video check passed." else "Video check needs attention."
                    saved.text = "Video diagnostic report saved on this phone."
                    controls()
                    if (lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
                        AlertDialog.Builder(this)
                            .setTitle(if (report.passed) "Video check passed" else "Video check needs attention")
                            .setMessage("The diagnostic report is saved.\n\nUse More options → Export sets and videos ZIP, then share that file.")
                            .setPositiveButton("OK", null).show()
                    }
                }
            } catch (error: Exception) {
                Log.w("CurlVideoCheck", "Video diagnostic could not complete", error)
                ui {
                    checkingVideo = false
                    status.text = "Video check could not complete: " + error.message
                    controls()
                }
            }
        }
    }

    private fun controls() {
        val busy = recording || countdown > 0 || saving || needsRetry || exporting || checkingVideo
        left.isEnabled = !busy; right.isEnabled = !busy
        start.isEnabled = modelReady && cameraBound && selected != null && !busy
        start.text = if (lastRecord == null) "Set up" else "Next set"
        finish.isEnabled = !saving && !exporting && (recording || countdown > 0 || needsRetry)
        finish.text = if (needsRetry) "Retry save" else if (countdown > 0) "Cancel" else "Finish"
        export.isEnabled = !busy
        exercisesButton?.isEnabled = !busy
        stage.text = when {
            checkingVideo -> "BICEP CURL  ·  CHECKING VIDEO"
            exporting -> "BICEP CURL  ·  EXPORTING"
            saving || needsRetry -> "BICEP CURL  ·  SAVING"
            countdown > 0 -> "BICEP CURL  ·  GET READY"
            recording -> if (setup == CurlCoachSetup.COUNT_ONLY) "BICEP CURL  ·  COUNT ONLY" else "BICEP CURL  ·  LIVE COACH"
            showingSummary -> "BICEP CURL  ·  SET SAVED"
            else -> "BICEP CURL  ·  SET UP"
        }
    }

    private fun chooseSetup() {
        val side = selected ?: return
        if (!start.isEnabled || setupDialog?.isShowing == true ||
            !lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) return
        val pad = (20 * resources.displayMetrics.density).toInt()
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(pad, pad / 2, pad, pad)
        }
        fun instruction(value: String, color: Int = Color.WHITE) = TextView(this).apply {
            text = value; textSize = 16f; setTextColor(color); setPadding(0, pad / 3, 0, pad / 3)
            content.addView(this)
        }
        CurlCoachGuidance.setupSteps(side).forEach { instruction(it) }
        instruction("Coaching checks arm straightening and upper-arm movement. You confirm the side view; the app cannot verify it automatically.", muted)
        instruction("Your set video is saved on this phone for movement review.", muted)
        val voiceToggle = CheckBox(this).apply {
            text = "Spoken coaching"; textSize = 16f; setTextColor(Color.WHITE)
            buttonTintList = ColorStateList.valueOf(accent); isChecked = voiceEnabled
            setOnCheckedChangeListener { _, checked ->
                voiceEnabled = checked
                if (!checked) speech?.stop()
                updateVoiceStatus()
            }
        }
        content.addView(voiceToggle)
        setupVoiceButton = Button(this).apply {
            text = "Test voice"; isAllCaps = false
            setOnClickListener { testSetupVoice() }; content.addView(this)
        }
        setupVoiceMessage = instruction("", muted)
        instruction("Aim for 8 reps. Finish lowering, hold still, then tap Finish. Starting gives you 5 seconds to get into position.", muted)
        val scroll = ScrollView(this).apply {
            isFillViewport = true; setBackgroundColor(Color.rgb(20, 24, 30)); addView(content)
        }
        val dialog = AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
            .setTitle("Get ready · ${side.wireName} arm").setView(scroll)
            .setPositiveButton("Side view ready") { _, _ -> beginCountdown(CurlCoachSetup.USER_CONFIRMED_SIDE_VIEW) }
            .setNeutralButton("Count only") { _, _ -> beginCountdown(CurlCoachSetup.COUNT_ONLY) }
            .setNegativeButton("Cancel", null).create()
        setupDialog = dialog
        dialog.setOnShowListener { updateVoiceStatus() }
        dialog.setOnDismissListener {
            speech?.stop()
            setupDialog = null; setupVoiceButton = null; setupVoiceMessage = null
        }
        dialog.show()
    }

    /** An idle setup sample, never a form cue and never attached to a recorded set. */
    private fun testSetupVoice() {
        val busy = recording || countdown > 0 || saving || needsRetry || exporting || checkingVideo
        if (!CurlCoachGuidance.canTestVoice(voiceEnabled, voiceInitializing, speechReady, busy,
                lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) || setupDialog?.isShowing != true) return
        val result = try { speech?.speak("Voice check. You will hear short reminders during your set.",
            TextToSpeech.QUEUE_FLUSH, null, "curl_setup_voice_${SystemClock.elapsedRealtime()}") }
            catch (_: RuntimeException) { TextToSpeech.ERROR }
        setupVoiceMessage?.text = if (result == TextToSpeech.SUCCESS)
            "Voice check requested. If you cannot hear it, turn up your media volume."
            else "The voice check could not play. You can still use on-screen guidance."
    }

    private fun beginCountdown(chosenSetup: CurlCoachSetup) {
        val side = selected ?: return
        if (recording || countdown > 0 || !modelReady || !cameraBound || needsRetry || saving || exporting || checkingVideo ||
            !lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) return
        setup = chosenSetup
        speech?.stop()
        speechPolicy = CurlSpeechPolicy()
        val token = ++generation
        showingSummary = false; showCount(0); signals.text = "${side.wireName.replaceFirstChar { it.uppercase() }} arm   ·   00:00"
        saved.text = "Eight-rep target · hold at the end, then tap Finish"
        countdown = 5; status.setTextColor(accent); controls()
        fun tick() {
            if (generation != token || isDestroyed) return
            if (countdown > 0) {
                status.text = "Starting in $countdown… Show your ${side.wireName} side, then hold your arm down."
                // Keep the countdown active throughout the last second so
                // Cancel/backgrounding cannot accidentally start a recording.
                handler.postDelayed({
                    if (generation == token && !isDestroyed) { countdown--; tick() }
                }, 1000)
            } else {
                recording = true; showCount(0); status.text = "Hold your working arm down briefly to begin."
                controls(); tone?.startTone(ToneGenerator.TONE_PROP_BEEP, 150)
                worker.execute { capture.start(side, chosenSetup) }
                handler.postDelayed({
                    if (recording && generation == token) { saving = true; controls(); worker.execute { capture.finish("time_limit") } }
                }, 180_000)
            }
        }
        tick()
    }

    private fun bindCamera() {
        val future = ProcessCameraProvider.getInstance(this)
        future.addListener({
            if (isDestroyed) return@addListener
            try {
                val cameraProvider = future.get()
                provider = cameraProvider
                val view = Preview.Builder().setTargetAspectRatio(AspectRatio.RATIO_4_3).setTargetRotation(Surface.ROTATION_0).build()
                boundPreview = view
                view.setSurfaceProvider(preview.surfaceProvider)
                val analysis = ImageAnalysis.Builder().setTargetAspectRatio(AspectRatio.RATIO_4_3)
                    .setTargetRotation(Surface.ROTATION_0)
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888).build()
                boundAnalysis = analysis
                worker.execute { capture.initialize() }
                analysis.setAnalyzer(worker) { frame ->
                    try { capture.process(frame) } finally { frame.close() }
                }
                cameraProvider.unbindAll()
                cameraProvider.bindToLifecycle(this, CameraSelector.DEFAULT_BACK_CAMERA, view, analysis)
                cameraBound = true; controls()
            } catch (error: Exception) {
                cameraBound = false; status.text = "Camera unavailable: ${error.message}"; controls()
            }
        }, ContextCompat.getMainExecutor(this))
    }

    private val requestCamera = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) bindCamera() else status.text = "Camera permission is needed. Enable it in app settings, then reopen the app."
    }

    private fun savedFiles(): List<File> = File(filesDir, "arm_checks").listFiles()?.filter { it.extension == "json" }?.sortedBy { it.name } ?: emptyList()

    private fun diagnosticFiles(): List<File> = listOf(CurlVideoCheck.reportFile(applicationContext),
        CurlVideoData.reportFile(applicationContext)).filter { it.isFile }

    private val createZip = registerForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if (uri != null) {
            exporting = true; controls()
            status.text = "Exporting saved sets…"
            saved.text = "Keep the app open until ZIP saved appears."
            worker.execute {
                try {
                    val files = savedFiles()
                    val diagnostics = diagnosticFiles()
                    check(files.isNotEmpty() || diagnostics.isNotEmpty()) { "No saved checks." }
                    val exportFiles = files.flatMap { json ->
                        val video = File(json.parentFile, json.nameWithoutExtension + ".mp4")
                        if (video.isFile) listOf(json, video) else listOf(json)
                    } + diagnostics
                    val output = contentResolver.openOutputStream(uri) ?: error("Cannot open the chosen destination.")
                    ZipOutputStream(output).use { zip ->
                        for (file in exportFiles) {
                            zip.putNextEntry(ZipEntry(file.name))
                            file.inputStream().use { it.copyTo(zip) }
                            zip.closeEntry()
                        }
                    }
                    ui { exporting = false; saved.text = "ZIP saved with ${files.size} sets. Wait for copying to finish before sharing."; controls() }
                } catch (error: Exception) {
                    ui { exporting = false; status.text = "ZIP export failed: ${error.message}. Try another destination."; controls() }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        if (rebindAfterSquat && ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
            rebindAfterSquat = false
            cameraBound = false
            bindCamera()
        }
    }

    override fun onStop() {
        speech?.stop()
        setupDialog?.dismiss()
        val review = movementDialog
        movementDialog = null
        review?.dismiss()
        if (::capture.isInitialized && (recording || countdown > 0)) {
            generation++; countdown = 0
            if (recording) { saving = true; worker.execute { capture.finish("app_backgrounded") } }
            else status.text = "Start cancelled. Tap Start when ready."
            controls()
        }
        super.onStop()
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        boundAnalysis?.clearAnalyzer()
        val owned = listOfNotNull(boundPreview, boundAnalysis)
        if (owned.isNotEmpty()) provider?.unbind(*owned.toTypedArray())
        if (::capture.isInitialized) worker.execute { capture.close() }
        worker.shutdown()
        tone?.release(); tone = null
        speech?.stop(); speech?.shutdown(); speech = null
        super.onDestroy()
    }

    private fun speak(cue: CurlVoiceCue, sessionId: String) {
        val now = SystemClock.elapsedRealtime()
        var result: Int? = null
        val outcome = when {
            !recording || saving || !lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) -> "ui_inactive"
            !voiceEnabled -> "voice_off"
            !speechReady || speech == null -> "voice_unavailable"
            else -> {
                result = try { speech?.speak(cue.text, TextToSpeech.QUEUE_FLUSH, null, "curl_${sessionId}_$now") }
                    catch (_: RuntimeException) { TextToSpeech.ERROR }
                if (result == TextToSpeech.SUCCESS) "queued_by_tts" else "tts_rejected"
            }
        }
        val attempt = CurlSpeechAttempt(sessionId, cue, now, outcome, result)
        worker.execute { capture.logSpeechAttempt(attempt) }
    }

    private fun updateVoiceStatus() {
        val message = CurlCoachGuidance.voiceStatus(voiceEnabled, voiceInitializing, speechReady)
        voiceStatus.text = message
        setupVoiceMessage?.text = message
        setupVoiceButton?.isEnabled = CurlCoachGuidance.canTestVoice(voiceEnabled, voiceInitializing, speechReady,
            recording || countdown > 0 || saving || needsRetry || exporting || checkingVideo,
            lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))
    }
}
