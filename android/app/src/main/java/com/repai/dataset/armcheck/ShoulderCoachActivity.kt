package com.repai.dataset.armcheck

import android.Manifest
import android.app.AlertDialog
import android.content.pm.PackageManager
import android.graphics.Color
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Bundle
import android.os.SystemClock
import android.speech.tts.TextToSpeech
import android.view.Gravity
import android.view.Surface
import android.view.WindowManager
import android.widget.*
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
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

class ShoulderCoachActivity : ComponentActivity() {
    private val fromExerciseSelection get()=intent.getBooleanExtra(ExerciseSelectionActivity.EXTRA_FROM_SELECTION,false)
    private val worker=Executors.newSingleThreadExecutor()
    private lateinit var capture: ShoulderCoachCapture
    private lateinit var screen: CoachScreenLayout
    private lateinit var preview: PreviewView
    private lateinit var viewConfirmed: CheckBox
    private lateinit var start: Button
    private lateinit var finishSetButton: Button
    private lateinit var more: Button
    private lateinit var back: Button
    private lateinit var counter: TextView
    private lateinit var status: TextView
    private lateinit var feedback: TextView
    private lateinit var saved: TextView
    private lateinit var voiceStatus: TextView
    private var provider: ProcessCameraProvider?=null
    private var previewCase: Preview?=null
    private var analysisCase: ImageAnalysis?=null
    private var ready=false
    private var cameraBound=false
    private var recording=false
    private var saving=false
    private var retry=false
    private var exporting=false
    private var preparingReview=false
    private var showingSummary=false
    private var returnAfterSave=false
    private var displayedCount=0
    private var generation=0
    private var activeId: String?=null
    private var lastRecord: ShoulderCoachRecord?=null
    private var summaryDialog: CoachSetSummaryDialog?=null
    private var movementDialog: CurlMovementDialog?=null
    private var speech: TextToSpeech?=null
    private var speechReady=false
    private var voice=true
    private var tone: ToneGenerator?=null
    private var speechPolicy=ShoulderSpeechPolicy()
    private val accent=Color.rgb(91,225,181)
    private val muted=Color.rgb(167,182,198)
    private val warning=Color.rgb(255,202,111)
    private fun ui(action: ()->Unit)=runOnUiThread { if(!isDestroyed) action() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        volumeControlStream=AudioManager.STREAM_MUSIC
        buildUi()
        tone=try { ToneGenerator(AudioManager.STREAM_MUSIC,70) } catch(_: RuntimeException) { null }
        speech=try { TextToSpeech(applicationContext) { result -> ui {
            val language=if(result==TextToSpeech.SUCCESS) speech?.setLanguage(Locale.US) else null
            speechReady=language!=null && language!=TextToSpeech.LANG_MISSING_DATA && language!=TextToSpeech.LANG_NOT_SUPPORTED
            speech?.setSpeechRate(.95f);updateVoice()
        } } } catch(_: RuntimeException) { null }
        capture=ShoulderCoachCapture(applicationContext,onReady={ ui { ready=true;controls() } },
            onLive={ live -> ui {
                if(recording && live.recording && !saving) {
                    if(activeId!=null && activeId!=live.sessionId) return@ui
                    activeId=live.sessionId
                    if(live.count>displayedCount) tone?.startTone(ToneGenerator.TONE_PROP_BEEP,100)
                    displayedCount=live.count;counter.text="${live.count} / 8"
                    screen.progress.progress=live.count.coerceIn(0,8)
                    screen.stage.text=if(live.count>=8) "Set complete" else "Live set"
                    screen.metadata.visibility=android.view.View.VISIBLE
                    screen.metadata.text="Both arms\n${CurlDemoPresentation.time(live.elapsedMs)}"
                    status.text=ShoulderCoachPresentation.status(live)
                    status.setTextColor(if(live.issue!=null || !live.trackingReady) warning else accent)
                    feedback.text=live.latest?.let(ShoulderCoachPresentation::repLine) ?: "Form feedback appears after each completed press."
                    feedback.setTextColor(when {
                        live.latest?.let(ShoulderCoachPresentation::correction)!=null -> warning
                        live.latest?.result?.state==ShoulderExtensionState.REFERENCE_EXTENSION &&
                            live.latest.uneven?.result?.state==ShoulderUnevenState.NO_UNEVEN_PRESS -> accent
                        else -> muted
                    })
                    saved.text=when {
                        live.modelAvailable && live.unevenModelAvailable -> "${live.elapsedMs/1000}s · extension and uneven-press checks"
                        live.modelAvailable -> "Counting on · uneven-press feedback unavailable"
                        live.unevenModelAvailable -> "Counting on · extension feedback unavailable"
                        else -> "Counting on · form feedback unavailable"
                    }
                    speechPolicy.next(live,SystemClock.elapsedRealtime())?.let { speak(it,live) }
                } else if(!recording && !saving && !retry && !exporting && !showingSummary && !preparingReview) {
                    status.text=if(live.trackingReady) "Both arms tracked · start when ready." else "Face the camera. Keep your hands, head and hips in view."
                    status.setTextColor(muted)
                }
            } },onSaved={ record -> ui {
                recording=false;saving=false;retry=false;activeId=null;lastRecord=record;showingSummary=true
                counter.text="${record.detectedReps} / 8";saved.text="Set saved on this phone."
                screen.stage.text="Set saved";screen.progress.progress=record.detectedReps.coerceIn(0,8)
                status.text="Set saved";status.setTextColor(accent);controls()
                if(returnAfterSave) finish() else if(lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) showSummary()
            } },onFailure={ message,canRetry,trackingReady -> ui {
                ready=trackingReady;recording=false;saving=false;retry=canRetry;activeId=null
                status.text=message;status.setTextColor(warning);controls()
            } })
        viewConfirmed.setOnCheckedChangeListener { _,_ -> controls() }
        start.setOnClickListener {
            if(!viewConfirmed.isChecked) return@setOnClickListener
            generation++;showingSummary=false;recording=true;displayedCount=0;activeId=null
            speech?.stop();speechPolicy=ShoulderSpeechPolicy();counter.text="0 / 8"
            screen.progress.progress=0;screen.stage.text="Get ready";screen.metadata.text="Both arms\n00:00"
            status.text="Hold the bent-arm starting position briefly."
            feedback.text="Press and return with control.";controls();worker.execute { capture.start(true) }
        }
        finishSetButton.setOnClickListener { finishSet() }
        more.setOnClickListener { menu() }
        back.setOnClickListener { onBackPressedDispatcher.onBackPressed() }
        onBackPressedDispatcher.addCallback(this,object: OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                when {
                    saving -> Toast.makeText(this@ShoulderCoachActivity,"Saving your set…",Toast.LENGTH_SHORT).show()
                    retry -> Toast.makeText(this@ShoulderCoachActivity,"Tap Retry save before leaving.",Toast.LENGTH_SHORT).show()
                    recording -> AlertDialog.Builder(this@ShoulderCoachActivity).setTitle("Finish this set?")
                        .setMessage(if(fromExerciseSelection) "Save this set and return to exercises."
                            else "Save this set and return to curls.")
                        .setPositiveButton("Save and return") { _,_ -> returnAfterSave=true;finishSet() }
                        .setNegativeButton("Keep recording",null).show()
                    else -> finish()
                }
            }
        })
        val restoreGeneration=generation
        worker.execute {
            val record=files().sortedByDescending { it.lastModified() }.firstNotNullOfOrNull { file ->
                runCatching { ShoulderCoachJson.decode(file.readText()).also { require(it.sessionId==file.nameWithoutExtension) } }.getOrNull()
            }
            if(record!=null) ui { if(lastRecord==null && generation==restoreGeneration && !recording && !saving) {
                lastRecord=record;saved.text="Previous set available · tap Review last set";controls()
            } }
        }
        if(ContextCompat.checkSelfPermission(this,Manifest.permission.CAMERA)==PackageManager.PERMISSION_GRANTED) bindCamera()
        else requestCamera.launch(Manifest.permission.CAMERA)
    }

    private fun buildUi() {
        screen=CoachScreenLayout(this,"Shoulder press",if(fromExerciseSelection) getString(R.string.back_to_exercises) else "Curls")
        back=screen.back
        more=screen.more
        counter=screen.counter
        preview=screen.preview
        status=screen.status
        feedback=screen.feedback
        saved=screen.detail
        voiceStatus=screen.voice
        start=screen.start
        finishSetButton=screen.finish
        viewConfirmed=CheckBox(this).apply {
            text="Fixed front view, hands and hips visible";textSize=13f;setTextColor(muted)
            buttonTintList=android.content.res.ColorStateList.valueOf(accent)
        }
        screen.setup.addView(viewConfirmed)
        feedback.text="Press and return with control."
        saved.text="Extension and uneven-press feedback follow each completed rep."
        screen.review.setOnClickListener { lastRecord?.let(::showMovement) }
        setContentView(screen.root)
        controls()
    }

    private fun controls() {
        val busy=recording || saving || retry || exporting || preparingReview
        start.isEnabled=ready && cameraBound && !busy && viewConfirmed.isChecked
        start.text=if(lastRecord==null) "Start set" else "Next set"
        viewConfirmed.isEnabled=!busy;more.isEnabled=!busy;back.isEnabled=!saving && !exporting
        finishSetButton.isEnabled=!saving && !exporting && (recording || retry)
        finishSetButton.text=if(saving) "Saving…" else if(retry) "Retry save" else "Finish"
        screen.updateSessionUi(recording || saving || retry,busy,lastRecord?.reps?.isNotEmpty()==true)
    }
    private fun finishSet() {
        if(saving || (!recording && !retry)) return
        saving=true;speech?.stop();status.text="Saving set…";screen.stage.text="Saving set";controls()
        worker.execute { capture.finish("manual_finish") }
    }
    private fun showSummary() {
        val record=lastRecord ?: return
        if(recording || saving || retry || exporting || preparingReview || summaryDialog?.isShowing==true) return
        showingSummary=true
        val dialog=CoachSetSummaryDialog(this,CoachSetSummary.from(record),
            record.reps.isNotEmpty() && record.frames.size>=2) {
            val summary=summaryDialog
            summaryDialog=null
            summary?.dismiss()
            showMovement(record)
        }
        summaryDialog=dialog
        dialog.setOnDismissListener {
            if(summaryDialog===dialog) {
                summaryDialog=null;showingSummary=false;controls()
            }
        }
        controls()
        dialog.show()
        dialog.window?.setLayout(LinearLayout.LayoutParams.MATCH_PARENT,LinearLayout.LayoutParams.MATCH_PARENT)
    }

    private fun showMovement(record: ShoulderCoachRecord) {
        if(recording || saving || retry || exporting || preparingReview || movementDialog!=null) return
        preparingReview=true;showingSummary=true
        status.text="Opening your last set…";controls()
        worker.execute {
            val review=runCatching { ShoulderMovementReview.from(record) }.getOrNull()
            ui {
                preparingReview=false;controls()
                if(!lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) { showingSummary=false;return@ui }
                if(review==null) { showingSummary=false;showSummary();Toast.makeText(this,"No complete movement to review.",Toast.LENGTH_SHORT).show();return@ui }
                val dialog=CurlMovementDialog(this,review,"shoulder_checks")
                movementDialog=dialog
                dialog.setOnDismissListener {
                    if(movementDialog===dialog) {
                        movementDialog=null;showingSummary=false
                        if(lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) showSummary()
                    }
                }
                dialog.show();dialog.window?.setLayout(-1,-1)
            }
        }
    }
    private fun menu() {
        PopupMenu(this,more).apply {
            menu.add(0,1,0,"Last set summary").isEnabled=lastRecord!=null
            menu.add(0,2,1,"Export shoulder sets and videos ZIP").isEnabled=files().isNotEmpty()
            menu.add(0,3,2,if(voice) "Turn voice off" else "Turn voice on")
            menu.add(0,4,3,"Test voice").isEnabled=speechReady
            menu.add(0,5,4,"About shoulder coaching")
            setOnMenuItemClickListener { item ->
                when(item.itemId) {
                    1 -> showSummary()
                    2 -> { exporting=true;controls();createZip.launch("REP_AI_shoulder_sets_${System.currentTimeMillis()}.zip") }
                    3 -> { voice=!voice;if(!voice) speech?.stop();updateVoice() }
                    4 -> speech?.speak("REP-AI shoulder press feedback is on.",TextToSpeech.QUEUE_FLUSH,null,"press_voice_test")
                    5 -> AlertDialog.Builder(this@ShoulderCoachActivity).setTitle("Shoulder press")
                        .setMessage("Checks incomplete upward extension and uneven press after a completed press and return. A rep can have both issues. Use a fixed front view, with both arms, hands and hips visible.\n\nThese checks do not assess every shoulder-press mistake. Uncertain measurements stay unassessed. After eight counted reps, tap Finish. Your video and pose stay on this phone unless you export them.")
                        .setPositiveButton("Close",null).show()
                };true
            };show()
        }
    }
    private fun speak(cue: ShoulderVoiceCue,live: ShoulderCoachLive) {
        val id=live.sessionId ?: return
        val now=SystemClock.elapsedRealtime()
        val outcome=when {
            !recording || saving || !lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) -> "ui_inactive"
            !voice -> "voice_off"
            !speechReady -> "voice_unavailable"
            else -> if(try { speech?.speak(cue.text,TextToSpeech.QUEUE_FLUSH,null,"press_${id}_$now")==TextToSpeech.SUCCESS }
                catch(_: RuntimeException) { false }) "queued_by_tts" else "tts_rejected"
        }
        worker.execute { capture.noteSpeech(ShoulderSpeechAttempt(id,cue.kind,cue.text,cue.repNumber,now,outcome)) }
    }
    private fun updateVoice() { voiceStatus.text=if(!voice) "Voice off" else if(speechReady) "Voice on · adjust media volume" else "Voice unavailable or starting" }
    private fun bindCamera() {
        val future=ProcessCameraProvider.getInstance(this)
        future.addListener({
            if(isDestroyed) return@addListener
            try {
                val camera=future.get();provider=camera
                val view=Preview.Builder().setTargetAspectRatio(AspectRatio.RATIO_4_3).setTargetRotation(Surface.ROTATION_0).build()
                previewCase=view;view.setSurfaceProvider(preview.surfaceProvider)
                val analysis=ImageAnalysis.Builder().setTargetAspectRatio(AspectRatio.RATIO_4_3).setTargetRotation(Surface.ROTATION_0)
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST).setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888).build()
                analysisCase=analysis;worker.execute { capture.initialize() }
                analysis.setAnalyzer(worker) { frame -> try { capture.process(frame) } finally { frame.close() } }
                camera.unbindAll();camera.bindToLifecycle(this,CameraSelector.DEFAULT_BACK_CAMERA,view,analysis)
                cameraBound=true;controls()
            } catch(error: Exception) { cameraBound=false;status.text="Camera unavailable: ${error.message}";controls() }
        },ContextCompat.getMainExecutor(this))
    }
    private val requestCamera=registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if(granted) bindCamera() else { status.text="Enable camera permission in app settings, then reopen.";controls() }
    }
    private fun files()=File(filesDir,"shoulder_checks").listFiles()?.filter { it.isFile && it.extension=="json" } ?: emptyList()
    private val createZip=registerForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if(uri==null) { exporting=false;controls() }
        else {
            exporting=true;controls()
            worker.execute {
                try {
                    val records=files();check(records.isNotEmpty())
                    val output=contentResolver.openOutputStream(uri) ?: error("Cannot open destination")
                    ZipOutputStream(output).use { zip -> for(json in records) {
                        val video=File(json.parentFile,json.nameWithoutExtension+".mp4")
                        for(file in listOf(json,video).filter { it.isFile }) {
                            zip.putNextEntry(ZipEntry(file.name));file.inputStream().use { it.copyTo(zip) };zip.closeEntry()
                        }
                    } }
                    ui { exporting=false;saved.text="ZIP saved with ${records.size} shoulder sets.";controls() }
                } catch(error: Exception) { ui { exporting=false;status.text="ZIP export failed: ${error.message}";controls() } }
            }
        }
    }
    override fun onStop() {
        speech?.stop()
        val summary=summaryDialog;summaryDialog=null;summary?.dismiss()
        val movement=movementDialog;movementDialog=null;movement?.dismiss()
        showingSummary=false
        if(recording && !saving) { saving=true;controls();worker.execute { capture.finish("app_backgrounded") } }
        super.onStop()
    }
    override fun onDestroy() {
        analysisCase?.clearAnalyzer()
        val owned=listOfNotNull(previewCase,analysisCase)
        if(owned.isNotEmpty()) provider?.unbind(*owned.toTypedArray())
        if(::capture.isInitialized) worker.execute { capture.close() }
        worker.shutdown();speech?.stop();speech?.shutdown();tone?.release();super.onDestroy()
    }
}
