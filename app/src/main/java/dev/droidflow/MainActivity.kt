package dev.droidflow

import android.Manifest
import android.content.*
import android.content.pm.PackageManager
import android.os.*
import android.provider.Settings
import android.speech.*
import android.widget.Toast
import androidx.activity.*
import androidx.activity.compose.*
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.*
import androidx.compose.ui.unit.*
import androidx.lifecycle.compose.*
import dev.droidflow.core.*
import kotlinx.coroutines.*

class MainActivity : ComponentActivity() {
    var manageVoice by mutableStateOf(false)
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        manageVoice=intent.action=="dev.droidflow.MANAGE_VOICE"
    }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        manageVoice=intent.action=="dev.droidflow.MANAGE_VOICE"
        setContent { DroidFlow(this) }
    }
}
@Suppress("DEPRECATION")
fun Context.targets() = packageManager.queryIntentActivities(
    Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER),0
).map { TargetApp(it.activityInfo.packageName,it.loadLabel(packageManager).toString().take(60)) }
    .filter { Safety.allowedPackage(it.id) }.distinctBy { it.id }.sortedBy { it.label.lowercase() }

@Composable fun DroidFlow(activity: MainActivity) {
    val store=remember { Store(activity) }
    var page by remember { mutableStateOf(Page.Home) }
    var theme by remember { mutableStateOf(store.str("theme","Dark")) }
    var mode by remember { mutableStateOf(store.mode) }
    var command by remember { mutableStateOf("") }
    var apps by remember { mutableStateOf(emptyList<TargetApp>()) }
    var history by remember { mutableStateOf(store.history()) }
    var first by remember { mutableStateOf<String?>(null) }
    var pending by remember { mutableStateOf<Request?>(null) }
    var editFlow by remember { mutableStateOf<Int?>(null) }
    var draft by remember { mutableStateOf("") }
    var flows by remember { mutableStateOf(store.flows()) }
    var message by remember { mutableStateOf<String?>(null) }
    val service by ControlService.connection.collectAsStateWithLifecycle()
    val live by ControlService.status.collectAsStateWithLifecycle()
    val session by ControlService.session.collectAsStateWithLifecycle()
    val handsMic by ControlService.microphone.collectAsStateWithLifecycle()
    val scope=rememberCoroutineScope()
    val keyboard=LocalSoftwareKeyboardController.current
    LifecycleResumeEffect(Unit) {
        history=store.history()
        val job=scope.launch { apps=withContext(Dispatchers.IO) { activity.targets() } }
        onPauseOrDispose { job.cancel() }
    }
    fun start(text: String, forced: String?=null) {
        keyboard?.hide()
        val controller=service
        if(controller==null) { page=Page.Setup; return }
        val target=when(forced) {
            "@calculator" -> apps.singleOrNull { it.label.equals("Calculator",true) } ?: apps.singleOrNull { it.id.contains("calculator") }
            null -> null
            else -> apps.singleOrNull { it.id==forced }
        }
        if(forced!=null && target==null) { message="Check that the app is installed and has a unique name.";return }
        val instruction=if(target==null) text.trim() else if(text.equals("Open",true)) "Open "+target.label
            else "Open "+target.label+" then "+text
        if(instruction.isBlank()) { page=Page.Assistant;return }
        if(session!=null) { controller.submit(instruction);page=Page.Home;command="";return }
        if(forced==LAB && target!=null && text=="Tap Start then verify Started") {
            pending=Request(target.id,target.label,text,Mode.Rules)
            return
        }
        first=instruction
        page=Page.Assistant
    }
    fun navigate(next: Page) {
        keyboard?.hide()
        if(next==Page.Home || next==Page.Assistant) first=null
        page=next
    }
    LaunchedEffect(activity.manageVoice) {
        if(activity.manageVoice) { navigate(Page.Assistant); activity.manageVoice=false }
    }
    BackHandler(enabled=page!=Page.Home) { navigate(Page.Home) }
    val dark=theme=="Dark" || (theme!="Light" && isSystemInDarkTheme())
    LaunchedEffect(dark) {
        val style=if(dark) SystemBarStyle.dark(0) else SystemBarStyle.light(0,0)
        activity.enableEdgeToEdge(style,style)
    }
    FlowTheme(theme) {
        Surface(color=MaterialTheme.colorScheme.background,contentColor=Ink,modifier=Modifier.fillMaxSize()) {
            Column(Modifier.safeDrawingPadding().imePadding()) {
                key(page) {
                    val scroll=rememberScrollState()
                    Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(scroll)
                        .widthIn(max=560.dp).padding(horizontal=20.dp).padding(top=10.dp,bottom=22.dp)) {
                        if(page!=Page.Home) {
                            Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(16.dp)) {
                                Round(Glyph.Back,"Back") { navigate(Page.Home) }
                                Text(if(page==Page.Setup) "Device setup" else if(page==Page.Assistant) "Assistant" else page.name,fontFamily=Matrix,fontSize=33.sp)
                            }
                            Spacer(Modifier.height(24.dp))
                        }
                        when(page) {
                            Page.Home -> Home(mode,command,
                                {command=it},handsMic,{
                                if(handsMic) service?.endSession() else navigate(Page.Assistant)
                            },service!=null,session!=null,history,::navigate,{ text,pkg ->
                                start(text,pkg)
                            },live)
                            Page.Assistant -> Assistant(activity,store,service,session,handsMic,first,
                                { navigate(Page.Setup) },{ navigate(Page.Models) },{ command=""; navigate(Page.Home) },{ message=it })
                            Page.Setup -> Setup(service!=null,{
                                runCatching { activity.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
                                    .onFailure { message="Open Accessibility in Android Settings and select DroidFlow controls." }
                            },{ navigate(Page.Models) },{ start("Tap Start then verify Started",LAB) })
                            Page.Models -> {
                                if(session!=null) {
                                    Note("End the session to change models or providers.")
                                    Primary("End session") { service?.endSession() }
                                }
                                Models(store,mode,service?.busy==true || session!=null,{
                                store.mode=it; mode=it; navigate(Page.Home)
                            },{ message=it }) }
                            Page.Settings -> Preferences(store,theme,{ theme=it; store.put("theme",it) },::navigate,{
                                if(service?.busy==true) message="Stop the active run before clearing data."
                                else {
                                    service?.endSession(); store.reset(); history=emptyList(); flows=emptyList(); command=""
                                    theme="Dark"; mode=Mode.Rules; navigate(Page.Home)
                                }
                            },{ history=store.history() })
                            Page.History -> History(history,store) { history=store.history() }
                            Page.Flows -> Workflows(store,flows,apps,{ flows=it;store.save(it) },{
                                editFlow=it
                                val flow=flows.getOrNull(it)
                                val label=apps.firstOrNull { app -> app.id==flow?.app }?.label
                                draft=if(flow!=null && label!=null) "Open "+label+" then "+flow.command else ""
                            },{ start(it.command,it.app) },{message=it})
                        }
                    }
                }
                if (service?.busy==true) {
                    Row(Modifier.fillMaxWidth().padding(12.dp),verticalAlignment=Alignment.CenterVertically) {
                        Text(live.message,Modifier.weight(1f))
                        TextButton(onClick={service?.toggle()}) { Text(if(live.phase==Phase.Paused) "Resume" else "Pause") }
                        TextButton(onClick={service?.stop()}) { Text("Stop",color=Signal) }
                    }
                }
                if(page!=Page.Setup && page!=Page.Settings && page!=Page.Assistant) Navigation(page,::navigate)
            }
        }
        if(editFlow!=null) AlertDialog(onDismissRequest={editFlow=null},
            title={Text("Save a flow")},text={
                Column(verticalArrangement=Arrangement.spacedBy(12.dp)) {
                    Text("Commands are stored on this device. Keep private information out of saved flows.")
                    OutlinedTextField(draft,{draft=it.take(500)},label={Text("Command")},placeholder={Text("Open Flow Lab then Tap Start")})
                }
            },confirmButton={TextButton(enabled=draft.isNotBlank(),onClick={
                val named=route(draft,apps)
                if(named==null) message="Start with Open followed by an installed app’s name."
                else {
                    val value=Flow(named.app.id,named.command)
                    val index=editFlow!!
                    flows=flows.toMutableList().apply { if(index in indices) set(index,value) else add(0,value) }.take(50)
                    store.save(flows)
                    editFlow=null
                }
            }){Text("Save")}},dismissButton={TextButton(onClick={editFlow=null}){Text("Cancel")}})
        pending?.let { req ->
            val remote=req.mode==Mode.Remote
            AlertDialog(onDismissRequest={pending=null},title={Text("Run in ${req.title}?")},text={
                Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(12.dp)) {
                    Text(req.pkg,color=Muted)
                    Text(req.command)
                    Text(if(remote) "For this run, share the instruction and redacted control labels with ${store.str("url")} using ${store.str("remote")}. Labels can contain personal data."
                        else "On device · ${req.mode.label}. No screen data will be sent to a provider.")
                    Text(if(req.pkg==LAB) "The signed practice app can run steps without further prompts."
                        else "Review each change before it runs. Drag the panel by its label. Tap Stop to cancel.")
                }
            },confirmButton={TextButton(onClick={
                pending=null
                val current=service
                if(current==null) navigate(Page.Setup)
                else runCatching {
                    current.launchRequest(activity,req)
                    navigate(Page.Home)
                }.onFailure { message="Could not start. Check device access, app availability and model settings." }
            }){Text(if(remote) "Share and run once" else "Run once")}},
            dismissButton={TextButton(onClick={pending=null}){ Text("Cancel") }})
        }
        message?.let { AlertDialog(onDismissRequest={message=null},text={Text(it)},confirmButton={
            TextButton(onClick={message=null}){Text("OK")}
        }) }
    }
}
