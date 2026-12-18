package dev.droidflow
import dev.droidflow.core.TargetApp

import android.content.Context
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.*
import dev.droidflow.core.LAB
import kotlinx.coroutines.*

@Composable fun Note(value: String) {
    Text(value,color=Muted,fontSize=15.sp,lineHeight=22.sp,modifier=Modifier.padding(vertical=6.dp))
}
@Composable fun Gap() = Spacer(Modifier.height(10.dp))
@Composable fun Setup(connected: Boolean, settings: () -> Unit, models: () -> Unit, demo: () -> Unit) {
    Text("Your device. Your models.\nYour flow.",fontSize=27.sp,lineHeight=33.sp,letterSpacing=(-0.7).sp)
    Gap()
    Note("DroidFlow uses Android Accessibility to read visible text, control labels and app names. It can open the app you choose, tap controls, scroll and replace text during a run.")
    Note("Android grants broad access across apps. DroidFlow reads a screen only during a run you start. Device rules work offline. Cloud runs share selected labels only after you agree.")
    Note("Return to Home → Floating assistant to start hands-free control. Stop ends the session. Disable DroidFlow in Accessibility at any time.")
    Gap()
    Item(Glyph.Chip,"Choose a planner","Device rules, local GGUF or cloud",click=models)
    Gap()
    Item(if(connected) Glyph.Check else Glyph.Lock,if(connected) "Service connected" else "Open Accessibility",
        "Select DroidFlow controls in Android Settings",click=settings)
    Gap()
    Note("Install the separate Flow Lab APK to try the demo. It taps Start and checks for “Started”.")
    Primary("Run Flow Lab demo",connected,demo)
    Section("Manual commands")
    Note("Open Calculator\nInspect\nTap Start then verify Started\nType Ada into Name then tap Preview then verify Hello, Ada\nScroll down")
}

@Composable fun Models(store: Store, mode: Mode, running: Boolean, select: (Mode) -> Unit, alert: (String) -> Unit) {
    val ctx=LocalContext.current
    val scope=rememberCoroutineScope()
    var digest by remember { mutableStateOf("") }
    var progress by remember { mutableLongStateOf(-1L) }
    var loaded by remember { mutableStateOf(store.str("file")) }
    var url by remember { mutableStateOf(store.str("url","https://api.openai.com/v1/chat/completions")) }
    var model by remember { mutableStateOf(store.str("remote")) }
    var token by remember { mutableStateOf("") }
    var configuring by remember { mutableStateOf(false) }
    var chosen by remember { mutableStateOf<Preset?>(null) }
    val preset=chosen
    if(preset!=null) {
        ProviderSetup(preset,store,{chosen=null}) { chosen=null;select(Mode.Remote) }
        return
    }
    var threads by remember { mutableIntStateOf(store.prefs.getInt("threads",2)) }
    var context by remember { mutableIntStateOf(store.prefs.getInt("context",2048)) }
    var getting by remember { mutableStateOf(false) }
    val disabled=running || progress>=0 || getting
    val picker=rememberLauncherForActivityResult(OpenDocument()) { uri ->
        if(uri!=null) scope.launch {
            progress=0
            try {
                importModel(ctx,uri,store,digest) { progress=it }
                loaded=store.str("file")
                alert("Imported. Choose Local GGUF to use the model.")
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) { alert("Import failed. Check the GGUF header, checksum and available space.") }
            finally { progress=-1 }
        }
    }
    fun end(m: Mode)=if(m==mode) Glyph.Check else Glyph.Right
    Item(if(mode==Mode.Remote) Glyph.Cloud else Glyph.Chip,"Active · "+mode.label,
        when(mode) {
            Mode.Rules -> "Basic commands only · Choose AI below"
            Mode.Local -> loaded
            Mode.Remote -> store.str("remote")
        },Glyph.Check) {
            if(!disabled) alert(when(mode) {
                Mode.Rules -> "Device rules handle explicit commands. Select a local model or cloud provider for AI planning."
                Mode.Local -> "Local inference runs on the CPU with the installed GGUF."
                Mode.Remote -> "Active provider · "+endpoint(store.str("url")).host
            })
        }
    LocalRecommendation(store,disabled,{getting=it},select)
    ProviderPicker(store,disabled,{chosen=it}) { configuring=true }
    Section("Other options")
    Item(Glyph.Models,"Local GGUF",loaded.ifBlank { "Import your own instruction model" },end(Mode.Local)) {
        if(!disabled) when {
            !Native.available -> alert("This build has no compatible native runtime.")
            !store.model.isFile -> alert("Choose a trusted GGUF file below first.")
            else -> select(Mode.Local)
        }
    }
    Gap()
    if(store.str("remote").isNotBlank()) {
        Item(Glyph.Cloud,"Saved provider",store.str("remote"),end(Mode.Remote)) { if(!disabled) select(Mode.Remote) }
        Gap()
    }
    Item(Glyph.Chip,"Device rules","Offline · fixed commands only",end(Mode.Rules)) { if(!disabled) select(Mode.Rules) }
    Gap()
    if (loaded.isNotEmpty()) {
        val mb=store.model.length()/1048576
        Note("$loaded\n$mb MiB stored · allow at least ${mb+512} MiB free RAM\nSHA-256 ${store.str("digest")}")
        if(store.str("speed").isNotEmpty()) Note("Last request · ${store.str("speed")} tokens/s including setup")
    }
    Note("Use a trusted chat GGUF with an embedded template. Check its license and source. Importing replaces the current file.")
    OutlinedTextField(digest,{digest=it.take(64)},label={Text("Expected SHA-256 (optional)")},
        singleLine=true,modifier=Modifier.fillMaxWidth())
    Gap()
    Primary(if(progress<0) "Import GGUF" else "Importing · ${progress/1048576} MiB",!disabled && Native.available) {
        picker.launch(arrayOf("*/*"))
    }
    Row {
        TextButton(onClick={ threads=if(threads>=4) 1 else threads+1;store.prefs.edit().putInt("threads",threads).apply() }) { Text("$threads threads") }
        TextButton(onClick={ context=if(context>=4096) 1024 else context*2;store.prefs.edit().putInt("context",context).apply() }) { Text("$context context") }
    }
    if(configuring) AlertDialog(onDismissRequest={configuring=false;token=""},title={Text("Cloud API")},text={
        Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)) {
            Note("Enter the full HTTPS chat completions URL. Saving replaces the stored key. No request is made until you approve a run.")
            OutlinedTextField(url,{url=it},label={Text("HTTPS endpoint")})
            OutlinedTextField(model,{model=it},label={Text("Model ID")},singleLine=true)
            OutlinedTextField(token,{token=it},label={Text("API key")},singleLine=true,visualTransformation=PasswordVisualTransformation())
        }
    },confirmButton={TextButton(enabled=model.isNotBlank(),onClick={
        runCatching {
            store.configure(endpoint(url).toString(),model.trim(),token.trim())
            token="";configuring=false;select(Mode.Remote)
        }.onFailure { alert("Check the HTTPS URL and Android Keystore. Avoid credentials or query parameters in URLs.") }
    }) {Text("Save and select")}},dismissButton={TextButton(onClick={token="";configuring=false}) { Text("Cancel") }})
}

@Composable private fun ExportButton(name: String, raw: String) {
    val ctx=LocalContext.current
    val save=rememberLauncherForActivityResult(CreateDocument("application/json")) { uri ->
        if(uri!=null) runCatching { requireNotNull(ctx.contentResolver.openOutputStream(uri)).bufferedWriter().use { it.write(raw) } }
            .onFailure { android.widget.Toast.makeText(ctx,"Could not write file",android.widget.Toast.LENGTH_SHORT).show() }
    }
    TextButton(onClick={save.launch("droidflow-$name.json")}) { Text("Export") }
}
@Composable fun History(entries: List<Entry>,store: Store,refresh: () -> Unit) {
    var clear by remember { mutableStateOf(false) }
    if(entries.isEmpty()) {
        Section("No runs yet")
        Note("When a run ends, its app, outcome, duration and action count appear here. Commands and screen contents stay out of history.")
    } else {
        Row { ExportButton("history",store.str("runs","[]")); TextButton(onClick={clear=true}) { Text("Clear history") } }
        entries.forEach { EntryRow(it) }
    }
    if(clear) Confirm("Clear all run summaries?",{clear=false}) { store.put("runs","[]");refresh();clear=false }
}
@Composable fun Workflows(store: Store, flows: List<Flow>, apps: List<TargetApp>, update: (List<Flow>) -> Unit,
                         edit: (Int) -> Unit, run: (Flow) -> Unit, alert: (String) -> Unit) {
    val ctx=LocalContext.current
    val load=rememberLauncherForActivityResult(OpenDocument()) { uri ->
        if(uri!=null) runCatching {
            val raw=requireNotNull(ctx.contentResolver.openInputStream(uri)).use { input ->
                val bytes=ByteArray(65537)
                var at=0
                while(at<bytes.size) {
                    val n=input.read(bytes,at,bytes.size-at)
                    if(n<=0) break
                    at+=n
                }
                require(at<bytes.size)
                bytes.decodeToString(0,at)
            }
            val combined=(store.flows(raw)+flows).distinct()
            require(combined.size<=50)
            update(combined)
        }.onFailure { alert("Invalid flow file or too many flows. Limit 50 flows and 64 KiB.") }
    }
    Primary("Create flow",flows.size<50) { edit(-1) }
    Row {
        TextButton(onClick={load.launch(arrayOf("application/json","text/plain"))}){Text("Import")}
        ExportButton("flows",store.str("flows","[]"))
    }
    if(flows.isEmpty()) {
        Section("Try in Flow Lab")
        Item(Glyph.Lab,"Preview a name","Type Ada into Name then tap Preview then verify Hello, Ada",Glyph.Play) {
            run(Flow(LAB,"Type Ada into Name then tap Preview then verify Hello, Ada"))
        }
    }
    flows.forEachIndexed { index,item ->
        Gap()
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Tile).padding(16.dp)) {
            Text(apps.firstOrNull { it.id==item.app }?.label ?: item.app,fontFamily=Mono,color=Muted)
            Note(item.command)
            Row {
                Round(Glyph.Edit,"Edit flow"){edit(index)}
                Round(Glyph.Delete,"Remove flow"){update(flows.filterIndexed { i,_-> i!=index })}
                Spacer(Modifier.weight(1f))
                Round(Glyph.Play,"Run flow",Signal,Color.White){run(item)}
            }
        }
    }
}
@Composable fun Confirm(label: String, dismiss: () -> Unit, yes: () -> Unit) {
    AlertDialog(onDismissRequest=dismiss,text={Text(label)},confirmButton={TextButton(onClick=yes){ Text("Delete",color=Signal) }},
        dismissButton={TextButton(onClick=dismiss){ Text("Cancel") }})
}
@Composable fun Preferences(store: Store,theme: String,setTheme: (String)->Unit,navigate:(Page)->Unit,
                            reset: ()->Unit,refresh: ()->Unit) {
    var confirm by remember { mutableStateOf(false) }
    var keep by remember { mutableStateOf(store.prefs.getInt("limit",20)>0) }
    var license by remember { mutableIntStateOf(0) }
    val ctx=LocalContext.current
    Section("Appearance")
    val themes=if(Build.VERSION.SDK_INT>=31) listOf("Dark","Light","System","Dynamic") else listOf("Dark","Light","System")
    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) {
        themes.forEach { FilterChip(theme==it,{setTheme(it)},label={Text(it,fontSize=12.sp)}) }
    }
    Section("Device")
    Item(Glyph.Lock,"Access & setup","Service status and practice task"){navigate(Page.Setup)}
    Gap()
    Item(Glyph.Mic,"Floating assistant","Voice and text across apps"){navigate(Page.Assistant)}
    Gap()
    Item(Glyph.Models,"Models & providers"){navigate(Page.Models)}
    Section("Privacy")
    Row(verticalAlignment=Alignment.CenterVertically) {
        Text("Keep last 20 run summaries",Modifier.weight(1f))
        Switch(keep,{keep=it;store.prefs.edit().putInt("limit",if(it)20 else 0).apply()
            if(!it) {store.put("runs","[]");refresh()} })
    }
    Note("Turning off history clears existing summaries. No analytics or screenshots. Hands-free voice listens across apps only during an active voice session.")
    TextButton(onClick={confirm=true}) { Text("Delete local data",color=Signal) }
    if(confirm) Confirm("Delete the imported model, API key, flows, history and settings?",{confirm=false}) { confirm=false;reset() }
    Section("DroidFlow 0.3.0")
    listOf("Apache License 2.0" to R.raw.apache_license,"Doto · SIL OFL" to R.raw.doto_license,
        "llama.cpp · MIT" to R.raw.llama_license).forEach { (label,res) ->
        TextButton(onClick={license=res}){Text(label)}
    }
    if(license!=0) AlertDialog(onDismissRequest={license=0},text={
        val text=remember(license) { ctx.resources.openRawResource(license).bufferedReader().use { it.readText() } }
        Text(text,Modifier.verticalScroll(rememberScrollState()),fontSize=12.sp)
    },confirmButton={TextButton(onClick={license=0}){ Text("Close") }})
}
