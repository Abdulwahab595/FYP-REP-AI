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

/** Live squat capture with selectable direct-depth or reference-setup coaching. */
class SquatCoachActivity : ComponentActivity() {
    companion object {
        const val EXTRA_REFERENCE_FREE = "com.repai.dataset.armcheck.REFERENCE_FREE_SQUAT"
    }

    private var referenceFree=false
    private val fromExerciseSelection get()=intent.getBooleanExtra(ExerciseSelectionActivity.EXTRA_FROM_SELECTION,false)
    private val worker=Executors.newSingleThreadExecutor()
    private lateinit var capture: SquatCoachCapture
    private lateinit var preview: PreviewView
    private lateinit var sides: RadioGroup
    private lateinit var left: RadioButton
    private lateinit var right: RadioButton
    private lateinit var viewConfirmed: CheckBox
    private lateinit var start: Button
    private lateinit var finish: Button
    private lateinit var more: Button
    private lateinit var back: Button
    private lateinit var counter: TextView
    private lateinit var status: TextView
    private lateinit var feedback: TextView
    private lateinit var saved: TextView
    private lateinit var voiceStatus: TextView
    private lateinit var stage: TextView
    private var provider: ProcessCameraProvider?=null
    private var previewCase: Preview?=null
    private var analysisCase: ImageAnalysis?=null
    private var side: SquatSide?=null
    private var ready=false
    private var cameraBound=false
    private var recording=false
    private var saving=false
    private var retry=false
    private var exporting=false
    private var showingSummary=false
    private var returnAfterSave=false
    private var generation=0
    private var displayedCount=0
    private var lastRecord: SquatCoachRecord?=null
    private var activeId: String?=null
    private var summaryDialog: AlertDialog?=null
    private var movementDialog: CurlMovementDialog?=null
    private var speech: TextToSpeech?=null
    private var speechReady=false
    private var voice=true
    private var tone: ToneGenerator?=null
    private var speechPolicy=SquatReferenceSpeechPolicy()
    private val accent=Color.rgb(91,225,181)
    private val muted=Color.rgb(167,182,198)
    private val warning=Color.rgb(255,202,111)
    private fun ui(action: ()->Unit)=runOnUiThread { if(!isDestroyed) action() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        referenceFree=intent.getBooleanExtra(EXTRA_REFERENCE_FREE,false)
        speechPolicy=SquatReferenceSpeechPolicy(referenceFree)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        volumeControlStream=AudioManager.STREAM_MUSIC
        buildUi()
        tone=try { ToneGenerator(AudioManager.STREAM_MUSIC,70) } catch (_: RuntimeException) { null }
        speech=try { TextToSpeech(applicationContext) { result -> ui {
            val language=if(result==TextToSpeech.SUCCESS) speech?.setLanguage(Locale.US) else null
            speechReady=language!=null && language!=TextToSpeech.LANG_MISSING_DATA && language!=TextToSpeech.LANG_NOT_SUPPORTED
            speech?.setSpeechRate(.95f);updateVoice()
        } } } catch (_: RuntimeException) { null }
        capture=SquatCoachCapture(applicationContext,
            onReady={ ui { ready=true;controls() } },
            onLive={ live -> ui {
                if(recording && live.recording && !saving) {
                    if(activeId!=null && activeId!=live.sessionId) return@ui
                    activeId=live.sessionId
                    if(live.count>displayedCount) tone?.startTone(ToneGenerator.TONE_PROP_BEEP,100)
                    displayedCount=live.count;counter.text=SquatReferencePresentation.counter(live,referenceFree)
                    stage.text=SquatReferencePresentation.stage(live,referenceFree)
                    status.text=SquatReferencePresentation.status(live,referenceFree)
                    status.setTextColor(if(live.issue!=null || !live.legReady || live.depthReference?.snapshot?.status==SquatReferenceStatus.LOST) warning else accent)
                    val rep=live.latest
                    feedback.text=if(live.depthReference?.snapshot?.status==SquatReferenceStatus.COLLECTING)
                        "Reference setup is separate from your working-set count."
                        else rep?.let(SquatReferencePresentation::repLine) ?: if(referenceFree)
                            "Depth feedback appears after each completed rep." else "Target set · your working-set count starts at zero."
                    feedback.setTextColor(if(rep?.result?.state==SquatDepthState.REFERENCE_DEPTH) accent else muted)
                    saved.text=if(live.modelAvailable) "Selected ${live.trackedSide?.wireName ?: "?"} leg · "+
                        if(live.legReady) "tracking clear" else "tracking needs attention"
                        else "Depth feedback unavailable. Counting remains on."
                    speechPolicy.next(live,SystemClock.elapsedRealtime())?.let { speak(it,live) }
                } else if(!recording && !saving && !retry && !exporting && !showingSummary) {
                    status.text=if(side==null) "Choose the side nearest the camera." else
                        if(live.trackedSide!=side || !live.legReady) "${side!!.wireName.replaceFirstChar { it.uppercase() }} leg unclear. Check the selection and keep your full body visible."
                        else "${side!!.wireName.replaceFirstChar { it.uppercase() }} leg tracked · "+if(referenceFree)
                            "ready to start." else "set depth when ready."
                    status.setTextColor(muted)
                }
            } },
            onSaved={ record -> ui {
                recording=false;saving=false;retry=false;activeId=null;lastRecord=record
                showingSummary=true;counter.text="${record.detectedReps} / 8"
                stage.text="SET SAVED"
                saved.text="Set saved on this phone.";status.text="Set saved";status.setTextColor(accent)
                controls()
                if(returnAfterSave) finish()
                else if(lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) showSummary()
            } },
            onFailure={ message,canRetry,trackingReady -> ui {
                ready=trackingReady
                recording=false;saving=false;retry=canRetry;activeId=null
                status.text=message;status.setTextColor(warning);controls()
            } },referenceFree=referenceFree)
        sides.setOnCheckedChangeListener { _,id ->
            side=if(id==left.id) SquatSide.LEFT else if(id==right.id) SquatSide.RIGHT else null
            side?.let { selected -> worker.execute { capture.selectSide(selected) } }
            controls()
        }
        viewConfirmed.setOnCheckedChangeListener { _,_ -> controls() }
        start.setOnClickListener {
            val selected=side ?: return@setOnClickListener
            if(!viewConfirmed.isChecked) return@setOnClickListener
            generation++;showingSummary=false;recording=true;displayedCount=0;activeId=null
            speech?.stop();speechPolicy=SquatReferenceSpeechPolicy(referenceFree)
            counter.text=if(referenceFree) "0 / 8" else "0 / 2"
            stage.text=if(referenceFree) "YOUR SET · SQUAT DEPTH" else "SET DEPTH · TWO REFERENCE REPS"
            status.text=if(referenceFree) "Stand tall briefly. Wait for Ready, then begin your squats."
                else "Stand tall briefly. Wait for Ready, then perform two complete reference squats."
            feedback.text=if(referenceFree) "Squat and return to standing to complete each rep." else "Then your working set starts at 0 / 8."
            controls();worker.execute { capture.start(selected,true) }
        }
        finish.setOnClickListener { finishSet() }
        more.setOnClickListener { menu() }
        back.setOnClickListener { onBackPressedDispatcher.onBackPressed() }
        onBackPressedDispatcher.addCallback(this,object:OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                when {
                    saving -> Toast.makeText(this@SquatCoachActivity,"Saving your set…",Toast.LENGTH_SHORT).show()
                    retry -> Toast.makeText(this@SquatCoachActivity,"Tap Retry save before leaving.",Toast.LENGTH_SHORT).show()
                    recording -> AlertDialog.Builder(this@SquatCoachActivity).setTitle("Finish this set?")
                        .setMessage(if(fromExerciseSelection) "Save the current set and return to exercises."
                            else "Save the current set and return to curls.")
                        .setPositiveButton("Save and return") { _,_ -> returnAfterSave=true;finishSet() }
                        .setNegativeButton("Keep recording",null).show()
                    else -> finish()
                }
            }
        })
        val restoreGeneration=generation
        worker.execute {
            val record=files().sortedByDescending { it.lastModified() }.firstNotNullOfOrNull { file ->
                runCatching { SquatCoachJson.decode(file.readText()).also { require(it.sessionId==file.nameWithoutExtension) } }.getOrNull()
            }
            if(record!=null) ui {
                if(lastRecord==null && generation==restoreGeneration && !recording && !saving) {
                    lastRecord=record;saved.text="Previous squat set available · More → Last set summary";controls()
                }
            }
        }
        updateVoice();controls()
        if(ContextCompat.checkSelfPermission(this,Manifest.permission.CAMERA)==PackageManager.PERMISSION_GRANTED) bindCamera()
        else requestCamera.launch(Manifest.permission.CAMERA)
    }

    private fun buildUi() {
        val root=LinearLayout(this).apply {
            orientation=LinearLayout.VERTICAL;setBackgroundColor(Color.rgb(20,24,30))
            val pad=(12*resources.displayMetrics.density).toInt();setPadding(pad,pad,pad,pad)
        }
        fun text(value: String,size: Float=14f)=TextView(this).apply {
            text=value;textSize=size;setTextColor(muted);setPadding(0,4,0,4);root.addView(this)
        }
        val heading=LinearLayout(this).apply { orientation=LinearLayout.HORIZONTAL;gravity=Gravity.CENTER_VERTICAL }
        heading.addView(TextView(this).apply { text="REP-AI";textSize=24f;setTextColor(accent) },LinearLayout.LayoutParams(0,-2,1f))
        back=Button(this).apply { text=if(fromExerciseSelection) getString(R.string.back_to_exercises) else "Curls";isAllCaps=false }
        more=Button(this).apply { text="⋮";contentDescription="More squat options";isAllCaps=false }
        heading.addView(back);heading.addView(more,LinearLayout.LayoutParams((48*resources.displayMetrics.density).toInt(),-2));root.addView(heading)
        stage=text(if(referenceFree) "SQUAT DEPTH · DIRECT PREVIEW" else "SQUAT DEPTH · REFERENCE SETUP",13f)
        text("Side nearest the camera",14f)
        sides=RadioGroup(this).apply { orientation=RadioGroup.HORIZONTAL }
        left=RadioButton(this).apply { id=android.view.View.generateViewId();text="Left side";setTextColor(Color.WHITE) }
        right=RadioButton(this).apply { id=android.view.View.generateViewId();text="Right side";setTextColor(Color.WHITE) }
        sides.addView(left);sides.addView(right);root.addView(sides)
        viewConfirmed=CheckBox(this).apply { text="Phone fixed to one side · full body and feet visible";textSize=13f;setTextColor(muted) }
        root.addView(viewConfirmed)
        counter=text(if(referenceFree) "0 / 8" else "0 / 2",38f).apply { setTextColor(accent);gravity=Gravity.CENTER }
        preview=PreviewView(this).apply { scaleType=PreviewView.ScaleType.FIT_CENTER;setBackgroundColor(Color.BLACK) }
        root.addView(preview,LinearLayout.LayoutParams(-1,0,1f))
        status=text("Starting body tracking…",15f)
        feedback=text(if(referenceFree) "Aim for thighs roughly parallel to the floor, with control."
            else "Two complete reference reps, then your working set.",14f)
        saved=text("Depth check only · some reps may be unassessed",12f)
        val actions=LinearLayout(this).apply { orientation=LinearLayout.HORIZONTAL }
        start=Button(this).apply { text=if(referenceFree) "Start set" else "Set depth & start";isAllCaps=false;setBackgroundColor(accent) }
        finish=Button(this).apply { text="Finish";isAllCaps=false }
        actions.addView(start,LinearLayout.LayoutParams(0,-2,1f));actions.addView(finish,LinearLayout.LayoutParams(0,-2,1f));root.addView(actions)
        voiceStatus=text("Voice starting…",12f)
        setContentView(root)
    }

    private fun controls() {
        val busy=recording || saving || retry || exporting
        left.isEnabled=!busy;right.isEnabled=!busy;viewConfirmed.isEnabled=!busy
        start.isEnabled=ready && cameraBound && side!=null && viewConfirmed.isChecked && !busy
        finish.isEnabled=(recording || retry) && !saving && !exporting
        finish.text=if(retry) "Retry save" else "Finish"
        more.isEnabled=!busy;back.isEnabled=!saving && !exporting
    }

    private fun finishSet() {
        if(saving || exporting || (!recording && !retry)) return
        saving=true;speech?.stop();status.text="Saving set…";controls()
        worker.execute { capture.finish("manual_finish") }
    }

    private fun showSummary() {
        val record=lastRecord ?: return
        if(recording || saving || retry || exporting) return
        showingSummary=true
        val summary=SquatCoachPresentation.summary(record)
        val content=LinearLayout(this).apply { orientation=LinearLayout.VERTICAL;setPadding(30,10,30,25);setBackgroundColor(Color.rgb(20,24,30)) }
        fun line(value:String,size:Float,color:Int=muted) { content.addView(TextView(this).apply { text=value;textSize=size;setTextColor(color);setPadding(0,9,0,9) }) }
        line("${summary.count} / 8 working reps",27f,accent)
        line("${record.side.replaceFirstChar { it.uppercase() }} side",14f)
        if(record.schemaVersion=="squat-coach-v2") {
            val ref=record.depthReference
            line("${ref?.supportAttemptNumbers?.size ?: 0} / 2 reference reps accepted · separate from this count",13f)
            if(ref?.status==SquatReferenceStatus.COLLECTING)
                line("Depth setup was not completed.",16f,warning)
            if(ref?.status==SquatReferenceStatus.LOST)
                line("The depth target was lost. Earlier recorded checks are retained.",14f,warning)
        } else if(record.schemaVersion!="squat-coach-v3") line("Previous preview result · fixed trainer-depth model",13f)
        line(if(record.schemaVersion=="squat-coach-v2") "Depth against your reference" else "Squat depth",19f,Color.WHITE)
        line(if(summary.shallow>0) "${summary.shallow} reps need depth attention" else
            if(summary.assessed>0) if(record.schemaVersion=="squat-coach-v3") "Assessed reps reached the depth range"
                else "Assessed reps matched the reference-depth range" else "Depth could not be assessed",17f,
            if(summary.shallow>0 || summary.unknown>0) warning else accent)
        line("${summary.assessed} assessed · ${summary.unknown} could not be assessed",14f)
        line("For your next set",18f,Color.WHITE);line(summary.next,16f,Color.WHITE)
        if(record.schemaVersion in setOf("squat-coach-v2","squat-coach-v3") && record.reps.isNotEmpty()) {
            line("Your reps",18f,Color.WHITE)
            record.reps.forEach { rep -> line(SquatReferencePresentation.repLine(rep),14f,
                if(rep.result.state==SquatDepthState.SHALLOW) warning else muted) }
        }
        if(summary.unknown>0) line("Unassessed reps are not labelled correct. Tracking or the movement measurements were uncertain.",13f)
        if(record.observations.any { it.status!=CurlCycleObservationStatus.COMPLETED }) line("An interrupted or unfinished movement was left out of the count.",13f)
        line(if(record.schemaVersion=="squat-coach-v3") "This preview checks depth from a fixed side view. Keep the selected leg and feet visible."
            else "This preview checks depth only. Keep the same person, side and fixed camera. Reference tracking checks do not certify technique.",13f)
        line(if(record.video!=null) "Video and measurements saved on this phone." else "Measurements saved. Video was unavailable.",12f)
        val scroll=ScrollView(this).apply { addView(content) }
        summaryDialog=AlertDialog.Builder(this,android.R.style.Theme_Material_Dialog_Alert).setTitle("Your squat set")
            .setView(scroll).setPositiveButton("Close",null).setNeutralButton("Review movement") { _,_ -> showMovement(record) }.create()
        summaryDialog?.setOnDismissListener { showingSummary=false }
        summaryDialog?.show()
        summaryDialog?.getButton(AlertDialog.BUTTON_NEUTRAL)?.isEnabled=record.reps.isNotEmpty()
    }

    private fun showMovement(record: SquatCoachRecord) {
        showingSummary=true
        worker.execute {
            val review=SquatMovementReview.from(record)
            ui {
                if(!lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) { showingSummary=false;return@ui }
                if(review==null) { showingSummary=false;Toast.makeText(this,"No complete movement to review.",Toast.LENGTH_SHORT).show();return@ui }
                val dialog=CurlMovementDialog(this,review,"squat_checks")
                movementDialog=dialog
                dialog.setOnDismissListener { movementDialog=null;showingSummary=false }
                dialog.show();dialog.window?.setLayout(-1,-1)
            }
        }
    }

    private fun showTracking() {
        val record=lastRecord ?: return
        AlertDialog.Builder(this).setTitle("Saved tracking details").setMessage(SquatCoachPresentation.trackingDetails(record))
            .setPositiveButton("Close",null).show()
    }

    private fun menu() {
        PopupMenu(this,more).apply {
            menu.add(0,1,0,"Last set summary").isEnabled=lastRecord!=null
            menu.add(0,2,1,"Export squat sets ZIP").isEnabled=files().isNotEmpty()
            menu.add(0,3,2,if(voice) "Turn voice off" else "Turn voice on")
            menu.add(0,4,3,"Test voice").isEnabled=speechReady
            menu.add(0,5,4,"Tracking details").isEnabled=lastRecord!=null
            menu.add(0,6,5,"About squat preview")
            setOnMenuItemClickListener { item ->
                when(item.itemId) {
                    1 -> showSummary()
                    2 -> createZip.launch("REP_AI_squat_sets_${System.currentTimeMillis()}.zip")
                    3 -> { voice=!voice;if(!voice) speech?.stop();updateVoice() }
                    4 -> speech?.speak("REP-AI squat feedback is on.",TextToSpeech.QUEUE_FLUSH,null,"squat_voice_test")
                    5 -> showTracking()
                    6 -> AlertDialog.Builder(this@SquatCoachActivity).setTitle("Squat depth preview")
                        .setMessage(if(referenceFree)
                            "Start the set while standing tall, then perform eight squats. The preview checks your thigh position near the bottom of each completed rep and gives a short depth cue.\n\nAim for thighs roughly parallel to the floor, with control and within a comfortable range. Keep the phone fixed to one side, with your whole body and feet visible.\n\nThe direct preview uses a geometric depth check evaluated on recorded side-view examples. Unclear and borderline measurements remain unassessed. After eight counted reps, tap Finish to save your results and review a movement."
                            else "First set your target with two comfortable complete reference squats. These setup reps are separate from the eight working reps. Live feedback then compares working depth with that target using a classifier trained on recorded examples.\n\nUse a complete, controlled reference depth agreed with your trainer. Measurement/model consistency checks cannot certify all technique. Keep the same person, side and camera; finish and start again if the setup changes.\n\nUncertain measurements remain unassessed. This preview checks depth only; broader user validation is still needed. After eight confirmed working reps assessment stops; tap Finish to save.")
                        .setPositiveButton("Close",null).show()
                };true
            };show()
        }
    }

    private fun speak(cue:SquatVoiceCue,live:SquatCoachLive) {
        val id=live.sessionId ?: return
        val now=SystemClock.elapsedRealtime()
        val outcome=when {
            !recording || saving || !lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) -> "ui_inactive"
            !voice -> "voice_off"
            !speechReady -> "voice_unavailable"
            else -> if(try { speech?.speak(cue.text,TextToSpeech.QUEUE_FLUSH,null,"squat_${id}_$now")==TextToSpeech.SUCCESS }
                catch (_:RuntimeException) { false }) "queued_by_tts" else "tts_rejected"
        }
        worker.execute { capture.noteSpeech(SquatSpeechAttempt(id,cue.kind,cue.text,cue.repNumber ?: live.latest?.number,now,outcome)) }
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
                val analysis=ImageAnalysis.Builder().setTargetAspectRatio(AspectRatio.RATIO_4_3)
                    .setTargetRotation(Surface.ROTATION_0).setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888).build()
                analysisCase=analysis
                worker.execute { capture.initialize() }
                analysis.setAnalyzer(worker) { frame -> try { capture.process(frame) } finally { frame.close() } }
                camera.unbindAll();camera.bindToLifecycle(this,CameraSelector.DEFAULT_BACK_CAMERA,view,analysis)
                cameraBound=true;controls()
            } catch(error:Exception) { cameraBound=false;status.text="Camera unavailable: ${error.message}";controls() }
        },ContextCompat.getMainExecutor(this))
    }

    private val requestCamera=registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if(granted) bindCamera() else { status.text="Enable camera permission in app settings, then reopen.";controls() }
    }
    private fun files()=File(filesDir,"squat_checks").listFiles()?.filter { it.isFile && it.extension=="json" } ?: emptyList()
    private val createZip=registerForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if(uri!=null) {
            exporting=true;status.text="Exporting saved squat sets…";controls()
            worker.execute {
                try {
                    val records=files();check(records.isNotEmpty())
                    val output=contentResolver.openOutputStream(uri) ?: error("Cannot open destination")
                    ZipOutputStream(output).use { zip ->
                        for(json in records) {
                            val video=File(json.parentFile,json.nameWithoutExtension+".mp4")
                            for(file in listOf(json,video).filter { it.isFile }) {
                                zip.putNextEntry(ZipEntry(file.name));file.inputStream().use { it.copyTo(zip) };zip.closeEntry()
                            }
                        }
                    }
                    ui { exporting=false;saved.text="ZIP saved with ${records.size} squat sets.";controls() }
                } catch(error:Exception) { ui { exporting=false;status.text="ZIP export failed: ${error.message}";controls() } }
            }
        }
    }

    override fun onStop() {
        speech?.stop();summaryDialog?.dismiss();summaryDialog=null
        movementDialog?.dismiss();movementDialog=null
        if(recording && !saving) { saving=true;controls();worker.execute { capture.finish("app_backgrounded") } }
        super.onStop()
    }

    override fun onDestroy() {
        analysisCase?.clearAnalyzer()
        val owned=listOfNotNull(previewCase,analysisCase)
        if(owned.isNotEmpty()) provider?.unbind(*owned.toTypedArray())
        if(::capture.isInitialized) worker.execute { capture.close() }
        worker.shutdown();speech?.stop();speech?.shutdown();tone?.release()
        super.onDestroy()
    }
}
