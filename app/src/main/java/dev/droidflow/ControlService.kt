package dev.droidflow

import android.accessibilityservice.AccessibilityService
import android.app.KeyguardManager
import android.content.*
import android.content.pm.PackageManager
import android.os.*
import android.view.accessibility.AccessibilityEvent
import dev.droidflow.core.*
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow

data class Request(val pkg: String, val title: String, val command: String, val mode: Mode)
data class Session(val mode: Mode, val endpoint: String, val model: String) {
    fun permits(request: Request, store: Store) = Safety.allowedPackage(request.pkg) &&
        (request.mode==Mode.Rules || (store.mode==mode && request.mode==mode &&
            (mode!=Mode.Remote || (endpoint==store.str("url") && model==store.str("remote")))))
}
class ControlService : AccessibilityService() {
    companion object {
        val connection = MutableStateFlow<ControlService?>(null)
        val status = MutableStateFlow(Live(Phase.Idle,""))
        val session = MutableStateFlow<Session?>(null)
        val microphone = MutableStateFlow(false)
    }
    private val scope = CoroutineScope(SupervisorJob()+Dispatchers.Main.immediate)
    private val changes = Channel<Unit>(Channel.CONFLATED)
    private lateinit var panel: FloatingPanel
    val overlayVisible get()=::panel.isInitialized && panel.attached
    private var task: Job? = null
    private var routing: Job? = null
    private var activePackage: String? = null
    private var last = Live(Phase.Idle,"")
    @Volatile private var resume: CompletableDeferred<Unit>? = null
    private var approval: CompletableDeferred<Boolean>? = null
    private var question: String? = null
    private var local = true
    @Volatile private var hidden = false
    private var restoring: Job? = null
    private var queued: String? = null
    private var previousAnswer: String? = null
    private var lastPackage: String? = null
    val recordingAllowed get() = micRequested && !hidden && !locked
    private var voiceGate: ((Boolean) -> Unit)?=null
    fun onVoiceGate(gate: ((Boolean) -> Unit)?) { voiceGate=gate }
    private val store by lazy { Store(this) }
    private val locked get() = getSystemService(KeyguardManager::class.java).isDeviceLocked ||
        !getSystemService(PowerManager::class.java).isInteractive
    var micRequested=false
        private set
    val busy get() = task?.isCompleted==false
    private val receiver=object : BroadcastReceiver() {
        override fun onReceive(context: Context?,intent: Intent?) { endSession() }
    }
    override fun onServiceConnected() {
        panel = FloatingPanel(this,::toggle,::endSession,{ approval?.complete(true) },::submit,{
            if(micRequested) {
                mute()
                if(!busy) standby()
            } else {
                startActivity(Intent(this,MainActivity::class.java).setAction("dev.droidflow.MANAGE_VOICE").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
        },::endSession)
        val filter=IntentFilter(Intent.ACTION_SCREEN_OFF)
        if(Build.VERSION.SDK_INT>=33) registerReceiver(receiver,filter,Context.RECEIVER_NOT_EXPORTED)
        else registerReceiver(receiver,filter)
        connection.value = this
    }
    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if(event==null || !::panel.isInitialized) return
        if(event.eventType==AccessibilityEvent.TYPE_WINDOWS_CHANGED && hidden && session.value!=null)
            checkForeground()
        if(event.eventType==AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            val pkg=event.packageName?.toString() ?: return
            if(pkg==packageName && event.className?.toString()!=MainActivity::class.java.name) return
            if(locked) { endSession(); return }
            if(pkg!=packageName && !Safety.allowedPackage(pkg)) {
                // A transient system window may briefly appear on every app launch.
                // Suspend the overlay and recognizer without revoking the session.
                if(!hidden) {
                    hidden=true
                    panel.hide()
                    voiceGate?.invoke(false)
                    microphone.value=false
                    if(activePackage!=null) task?.cancel()
                }
                if(session.value!=null) checkForeground()
                return
            }
            if(hidden && pkg!=inputMethod()) restore()
            if(!busy && session.value==null) panel.hide()
            if(activePackage!=null && pkg!=activePackage && pkg!=inputMethod()) task?.cancel()
        }
        if(busy && event.packageName?.toString()!=packageName) changes.trySend(Unit)
    }
    private fun checkForeground() {
        if(restoring?.isActive==true) return
        restoring=scope.launch {
            delay(300)
            val pkg=foreground() ?: return@launch
            if(hidden && !locked && pkg!=inputMethod() && (pkg==packageName || Safety.allowedPackage(pkg))) restore()
        }
    }
    private fun restore() {
        hidden=false
        if(session.value==null) return
        if(micRequested) voiceGate?.invoke(true)
        if(!busy) standby()
    }
    private fun inputMethod()=android.provider.Settings.Secure.getString(contentResolver,
        android.provider.Settings.Secure.DEFAULT_INPUT_METHOD)?.substringBefore('/')
    override fun onInterrupt() {
        routing?.cancel()
        task?.cancel()
        if(session.value!=null && !hidden && !locked && !busy) standby()
    }
    override fun onDestroy() {
        endSession()
        runCatching { unregisterReceiver(receiver) }
        if(connection.value===this) connection.value=null
        scope.cancel()
        super.onDestroy()
    }
    fun startSession(activity: Context, voice: Boolean, first: String?=null) {
        check(!busy && !locked)
        hidden=false
        routing?.cancel()
        previousAnswer=null; lastPackage=null
        queued=first?.takeIf { it.isNotBlank() }
        session.value=Session(store.mode,store.str("url"),store.str("remote"))
        if(voice && !micRequested) {
            check(HandsFreeSpeech.available(activity))
            micRequested=true
            runCatching { activity.startForegroundService(Intent(activity,HandsFreeSpeech::class.java)) }
                .onFailure { voiceFailed(); return }
        } else if(!voice) mute()
        standby()
        if(!voice || microphone.value) runQueued()
    }
    private fun runQueued() {
        val phrase=queued ?: return
        queued=null
        submit(phrase)
    }
    private fun mute() {
        microphone.value=false
        if(micRequested) {
            micRequested=false
            stopService(Intent(this,HandsFreeSpeech::class.java))
        }
    }
    fun voiceFailed() {
        mute()
        if(session.value!=null && !busy) feedback(Phase.Failed,"Voice unavailable · Tap to type")
    }
    fun readyForVoice() {
        if(!micRequested) return
        if(!microphone.value && !busy) {
            microphone.value=true
            standby()
        } else microphone.value=true
        runQueued()
    }
    fun silence() {
        if(micRequested && !busy && status.value.phase==Phase.Listening) standby()
    }
    fun level(value: Float) { panel.level(value) }
    fun partial(text: String) {
        if(micRequested && !busy) feedback(Phase.Listening,Safety.redact(text).takeLast(80))
    }
    private fun standby() {
        if(session.value==null) return
        if(microphone.value) feedback(Phase.Listening,"Say a command")
        else feedback(Phase.Idle,if(micRequested) "Starting voice…" else "Tap to give a command")
    }
    private fun feedback(phase: Phase, text: String) {
        val state=Live(phase,text)
        status.value=state
        if(!hidden && session.value!=null) runCatching {
            panel.show(state,null,session.value?.mode!=Mode.Remote,micRequested,true,false)
        }.onFailure { endSession() }
    }
    fun endSession() {
        session.value=null
        restoring?.cancel()
        previousAnswer=null
        queued=null
        lastPackage=null
        routing?.cancel()
        mute()
        task?.cancel()
        approval?.cancel()
        resume?.cancel()
        if(::panel.isInitialized) panel.hide()
        if(!busy) status.value=Live(Phase.Idle,"")
    }
    fun stop() = endSession()
    fun toggle() {
        if (!busy || approval != null) return
        resume?.let { resume=null; it.complete(Unit) } ?: run { resume=CompletableDeferred() }
        show(last)
    }
    private fun show(live: Live) {
        last = live
        val current = if (resume != null) live.copy(phase=Phase.Paused,message="Tap to resume") else live
        status.value = current
        check(!hidden && !locked) { "Device unavailable" }
        // Keep the last concrete action visible through its verification rather than
        // flashing every internal state for a fraction of a frame.
        if(current.phase!=Phase.Verifying || panel.isPaused)
            panel.show(current,question,local,micRequested,session.value!=null,true)
    }
    @Suppress("DEPRECATION")
    private fun foreground(): String? {
        val root=rootInActiveWindow ?: return null
        return try { root.packageName?.toString() } finally { if(Build.VERSION.SDK_INT<33) root.recycle() }
    }
    fun submit(phrase: String) {
        val grant=session.value ?: return
        if(locked) { endSession(); return }
        val intent=phrase.trim().trimEnd('.','!').lowercase()
        when(intent) {
            "stop","stop listening","end session","stop droidflow" -> { endSession(); return }
            "cancel","cancel task" -> { routing?.cancel(); task?.cancel(); if(!busy) standby(); return }
            "pause","pause task" -> { if(resume==null) toggle(); return }
            "resume","resume task" -> { if(resume!=null) toggle(); return }
        }
        if(hidden || approval!=null || panel.editing && micRequested) return // An utterance cannot approve a sensitive step.
        routing?.cancel()
        routing=scope.launch {
            task?.cancelAndJoin()
            delay(160) // Give Android focus back after the overlay editor closes.
            if(session.value!==grant || hidden || locked) return@launch
            try {
                val apps=withContext(Dispatchers.IO) { targets() }
                val current=foreground()
                if(intent in listOf("home","go home","back","go back")) {
                    check(apps.any { it.id==current }) { "Open a supported app first" }
                    val pkg=requireNotNull(current)
                    val reader=Perception(this@ControlService,pkg)
                    val before=reader.collect().first
                    check(Safety.accepts(before,pkg)) { "Protected screen" }
                    check(before.nodes.none { it.edit && it.value.isNotEmpty() }) { "Finish editing first" }
                    val home=intent.endsWith("home")
                    check(!hidden && !locked && foreground()==pkg) { "App changed" }
                    check(performGlobalAction(if(home) GLOBAL_ACTION_HOME else GLOBAL_ACTION_BACK)) { "Navigation unavailable" }
                    delay(420)
                    val after=reader.collect().first
                    val changed=!after.blocked && after.pkg.isNotEmpty() && after!=before
                    feedback(if(changed) Phase.Completed else Phase.Failed,
                        if(changed) "Screen changed" else "Navigation unverified")
                    return@launch
                }
                val source=if(current==packageName) lastPackage else current
                val stages=withContext(Dispatchers.Default) { itinerary(phrase,apps,source) }
                var answer=previousAnswer
                previousAnswer=null
                for(stage in stages) {
                    ensureActive()
                    if(session.value!==grant || hidden || locked) return@launch
                    val next=stage.withAnswer(answer)
                    val req=Request(next.app.id,next.app.label,next.command,grant.mode)
                    check(grant.permits(req,store)) { "Restart the session after changing models" }
                    val launch=next.launch || current==packageName
                    if(!launch) check(foreground()==req.pkg) { "App changed. Repeat your command" }
                    launchRequest(this@ControlService,req,launch,true)
                    val running=requireNotNull(task)
                    running.join()
                    if(running.isCancelled || lastOutcome!=Phase.Completed) return@launch
                    lastPackage=req.pkg
                    answer=Calculation.parse(req.pkg,req.command)?.answer
                    previousAnswer=answer
                }
            } catch(e: CancellationException) { throw e }
            catch(e: Exception) {
                feedback(Phase.Failed,if(e is IllegalStateException) e.message.orEmpty().take(80) else "Could not start the task")
            }
        }
    }
    private var lastOutcome=Phase.Idle
    fun launchRequest(context: Context, request: Request, launch: Boolean=true, handsFree: Boolean=false) {
        if(handsFree) check(session.value?.permits(request,store)==true)
        // A connected AI always plans substantive tasks, including calculations.
        val fast=if(request.command.lowercase() in listOf("open","inspect","scroll","scroll down"))
            Commands() else if(request.mode==Mode.Rules) Calculation.parse(request.pkg,request.command) else null
        val planner=fast ?: when(request.mode) {
            Mode.Rules -> Commands()
            Mode.Local -> LocalPlanner(this,store)
            Mode.Remote -> RemotePlanner(store)
        }
        begin(context,if(fast!=null) request.copy(mode=Mode.Rules) else request,planner,launch,handsFree)
    }
    fun begin(context: Context, request: Request, planner: Planner, launchApp: Boolean=true, handsFree: Boolean=false) {
        check(!busy && !locked && Safety.allowedPackage(request.pkg))
        if(handsFree) check(session.value?.permits(request,store)==true)
        val lab = request.pkg == LAB &&
            packageManager.checkSignatures(packageName, LAB) == PackageManager.SIGNATURE_MATCH
        lastOutcome=Phase.Idle
        if(launchApp) {
            val intent=packageManager.getLaunchIntentForPackage(request.pkg) ?: error("App unavailable")
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if(lab && foreground()!=LAB) intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK)
            context.startActivity(intent)
        }
        hidden=false
        local = request.mode != Mode.Remote
        val reader = Perception(this,request.pkg)
        val start = android.os.SystemClock.elapsedRealtime()
        task = scope.launch(start=CoroutineStart.LAZY) {
            var final = Live(Phase.Cancelled,"Run stopped")
            try {
                show(Live(Phase.Observing,if(!launchApp) "Reading "+request.title else "Opening ${request.title}"))
                val initial = withTimeoutOrNull(6500) {
                    var screen: Screen
                    do {
                        withTimeoutOrNull(350) { changes.receive() }
                        delay(120)
                        screen = if(hidden) Screen("",-1,emptyList()) else reader.collect().first
                    } while (screen.pkg != request.pkg || screen.nodes.isEmpty() && !screen.blocked)
                    screen
                } ?: error("Could not open the selected app")
                check(Safety.accepts(initial,request.pkg)) { "Screen protected or unavailable" }
                activePackage = request.pkg
                val port = object : Device {
                    override suspend fun read(): Screen {
                        resume?.await()
                        currentCoroutineContext().ensureActive()
                        check(!hidden && !locked) { "Protected screen" }
                        return reader.collect().first
                    }
                    override suspend fun approve(step: Step, target: Element, screen: Screen): Boolean {
                        resume?.await()
                        val gate = CompletableDeferred<Boolean>()
                        approval = gate
                        question = request.title+" · "+request.pkg+"\n"+step.describe(target)+when (step.action) {
                            Verb.type -> " with “${step.text}”. This replaces the current value."
                            Verb.tap -> ". "+Safety.consequence(target)

                            else -> " in this app."
                        }
                        return try { show(last); gate.await() } finally { approval=null; question=null }
                    }
                    override suspend fun dispatch(step: Step, expected: Screen): Boolean {
                        resume?.await()
                        changes.tryReceive()
                        return reader.collect(expected,step) { !hidden && resume == null && task?.isActive == true }.second
                    }
                    override suspend fun awaitChange(previous: Screen): Screen {
                        withTimeoutOrNull(1300) { changes.receive() }
                        delay(310)
                        var fresh = read()
                        if (fresh == previous || fresh.nodes.isEmpty()) {
                            withTimeoutOrNull(900) { changes.receive() }
                            delay(130)
                            fresh = read()
                        }
                        return fresh
                    }
                }
                val history = Agent(port,planner,request.pkg,lab,::show,handsFree=handsFree).run(request.command)
                if(request.command.equals("Open",true)) show(Live(Phase.Completed,"Opened "+request.title))
                final = last
                if (history.isEmpty() && request.command.equals("inspect",true)) {
                    val tree = port.read()
                    if (Safety.accepts(tree,request.pkg)) {
                        val list = tree.nodes.filter { it.tap || it.edit || it.scroll }.take(6)
                            .joinToString("\n") { "#${it.id}  ${Safety.redact(it.name).ifBlank { "Scroll" }.take(28)}" }
                        if (list.isNotBlank()) final = last.copy(message=list)
                    }
                }
            } catch (_: TimeoutCancellationException) {
                final = Live(Phase.Failed,"Time limit reached",last.count)
            } catch (_: CancellationException) {
                final = Live(Phase.Cancelled,"Run stopped",last.count)
            } catch (e: Exception) {
                final = Live(Phase.Failed,when (e) {
                    is IllegalStateException -> if(request.mode==Mode.Rules && e.message?.startsWith("Try Tap")==true)
                        "Choose an AI in Models for this task" else e.message?.take(110) ?: "Action unavailable"
                    is java.io.IOException -> "Check your endpoint and connection"
                    else -> "Could not complete this step safely"
                },last.count)
            } finally {
                resume=null
                approval=null
                question=null
                store.record(request.title,final,android.os.SystemClock.elapsedRealtime()-start)
                lastOutcome=final.phase
                status.value = final
                if (planner is LocalPlanner) planner.close()
                val onTarget = activePackage != null && runCatching {
                    val root = rootInActiveWindow
                    val matches = root?.packageName?.toString() == activePackage
                    @Suppress("DEPRECATION")
                    if (android.os.Build.VERSION.SDK_INT < 33) root?.recycle()
                    matches
                }.getOrDefault(false)
                activePackage=null
                if (hidden || locked || (session.value==null && (final.phase == Phase.Cancelled || !onTarget))) panel.hide()
                else runCatching { panel.show(final,null,local,micRequested,session.value!=null,false) }
                    .onFailure { endSession() }
            }
        }
        task?.start()
    }
}
