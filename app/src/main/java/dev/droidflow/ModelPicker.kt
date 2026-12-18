package dev.droidflow

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.*
import androidx.compose.ui.unit.*
import kotlinx.coroutines.*

@Composable
fun ProviderPicker(store:Store,disabled:Boolean,choose:(Preset)->Unit,custom:()->Unit) {
    Section("Cloud providers")
    Text("Choose a provider and enter its API key.",fontSize=14.sp,color=Muted)
    Gap()
    val configured=store.str("url")
    providers.chunked(2).forEach { pair ->
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            pair.forEach { provider ->
                val saved=configured.startsWith(provider.base+"/")
                Row(Modifier.weight(1f).heightIn(min=55.dp).clip(RoundedCornerShape(22.dp))
                    .background(Tile).clickable(enabled=!disabled,role=Role.Button){choose(provider)}
                    .padding(horizontal=14.dp,vertical=13.dp),verticalAlignment=Alignment.CenterVertically) {
                    Text(provider.name,Modifier.weight(1f),fontSize=15.sp)
                    IconLine(if(saved) Glyph.Check else Glyph.Arrow,16,if(saved) Signal else Muted)
                }
            }
        }
        Spacer(Modifier.height(8.dp))
    }
    Item(Glyph.Settings,"Custom endpoint","OpenAI-compatible · HTTPS") { if(!disabled) custom() }
}

@Composable
fun ProviderSetup(preset:Preset,store:Store,dismiss:()->Unit,connected:()->Unit) {
    var key by remember { mutableStateOf("") }
    var search by remember { mutableStateOf("") }
    var available by remember { mutableStateOf(emptyList<String>()) }
    var override by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var browse by remember { mutableStateOf(false) }
    var job by remember { mutableStateOf<Job?>(null) }
    val scope=rememberCoroutineScope()
    fun cancel() { job?.cancel();key="";dismiss() }
    fun connect(showList:Boolean) {
        job=scope.launch {
            busy=true
            error=""
            try {
                val token=key.trim()
                val options=when {
                    available.isNotEmpty() -> available
                    override.isNotBlank() && !showList -> listOf(override)
                    else -> withContext(Dispatchers.IO) { discover(preset,token) }
                }
                available=options
                if(showList) { browse=true;return@launch }
                val model=override.trim().ifBlank { options.firstOrNull() ?: preset.defaults.first() }
                val url=endpoint(preset.url(model)).toString()
                check(ControlService.session.value==null && ControlService.connection.value?.busy!=true)
                store.configure(url,model,token)
                key=""
                connected()
            } catch(e:CancellationException) { throw e }
            catch(e:Exception) {
                error=if(e is IllegalStateException && e.message?.startsWith("Provider returned HTTP")==true)
                    e.message.orEmpty()+". Check the key and model access."
                    else "Couldn’t connect. Check your key or specify a model ID under Models."
                browse=true
            } finally { busy=false }
        }
    }
    androidx.activity.compose.BackHandler(onBack=::cancel)
    Column(Modifier.fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(12.dp)) {
        Text(preset.name,fontSize=26.sp)

        Text("API key",fontSize=13.sp,color=Muted,fontFamily=Mono)
        OutlinedTextField(modifier=Modifier.fillMaxWidth(),value=key,onValueChange={key=it;available=emptyList();override="";error=""},enabled=!busy,
            label={Text("Provider key")},visualTransformation=PasswordVisualTransformation(),singleLine=true,
            keyboardOptions=androidx.compose.foundation.text.KeyboardOptions(keyboardType=KeyboardType.Password))
        Text(if(override.isBlank()) "Automatic model selection" else override,fontSize=15.sp)
        TextButton(enabled=!busy && key.isNotBlank(),onClick={connect(true)}) { Text("Browse models") }
        if(browse) {
            OutlinedTextField(override,{override=it.take(180)},singleLine=true,enabled=!busy,label={Text("Model ID · optional")})
            if(available.isNotEmpty()) {
                OutlinedTextField(search,{search=it},singleLine=true,enabled=!busy,label={Text("Filter models")})
                LazyColumn(Modifier.heightIn(max=150.dp)) {
                    items(available.filter { it.contains(search,true) }) { id ->
                        TextButton(enabled=!busy,onClick={override=id;browse=false}) { Text(id,fontSize=13.sp) }
                    }
                }
            }
        }
        if(error.isNotBlank()) Text(error,color=Signal,fontSize=14.sp)
        Note("Uses "+endpoint(preset.base).host+" to list models. Saving replaces your previous key. No screen content is sent during setup. Provider fees may apply.")
        Primary(if(busy) "Connecting…" else "Save and use",!busy && key.isNotBlank()) { connect(false) }
        TextButton(onClick=::cancel){Text("Cancel")}
    }
}

@Composable
fun LocalRecommendation(store:Store, disabled:Boolean, setBusy:(Boolean)->Unit, select:(Mode)->Unit) {
    val ctx=LocalContext.current
    val scope=rememberCoroutineScope()
    var capacity by remember { mutableStateOf(Capacity.read(ctx)) }
    val best=capacity.recommend { it.partial(store).length() }
    var bytes by remember { mutableLongStateOf(0L) }
    var job by remember { mutableStateOf<Job?>(null) }
    var error by remember { mutableStateOf("") }
    val downloading=job!=null
    Section("On this device")
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(Tile).padding(17.dp)) {
        Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(9.dp)) {
            IconLine(Glyph.Chip,18,Signal)
            Text(if(best==null) "LOCAL AI" else "RECOMMENDED",fontSize=12.sp,fontFamily=Mono,letterSpacing=1.3.sp,color=Muted)
        }
        Gap()
        Text(best?.name ?: "On-device models",fontSize=22.sp,letterSpacing=(-.5).sp)
        if(best==null) {
            Note(if(!capacity.native) "Local AI needs the ARM64 or x86-64 native runtime."
                else "Free more memory or storage to fit a local model.")
            TextButton(onClick={capacity=Capacity.read(ctx)}){ Text("Check again") }
        } else {
            val installed=store.model.isFile && store.str("digest")==best.sha256
            val remaining=best.bytes-best.partial(store).length().coerceAtMost(best.bytes)
            Text((best.bytes/MIB).toString()+" MiB · Q4_K_M · Apache 2.0",fontSize=13.sp,color=Muted)
            Note("Selected for your available memory and storage. Downloads from Hugging Face and replaces the active GGUF after verification.")
            if(downloading) {
                LinearProgressIndicator(progress={ (bytes.toFloat()/best.bytes).coerceIn(0f,1f) },modifier=Modifier.fillMaxWidth())
                Row(verticalAlignment=Alignment.CenterVertically) {
                    Text(if(bytes>=best.bytes) "Verifying SHA-256…" else (bytes/MIB).toString()+" / "+(best.bytes/MIB)+" MiB",
                        modifier=Modifier.weight(1f),fontSize=14.sp)
                    TextButton(onClick={job?.cancel()}) { Text("Cancel") }
                }
            } else {
                Primary(if(installed) "Use installed model" else if(remaining<best.bytes) "Resume and use" else "Download and use",!disabled) {
                    if(installed) select(Mode.Local)
                    else {
                        setBusy(true)
                        error=""
                        bytes=best.partial(store).length()
                        job=scope.launch {
                            try {
                                installModel(ctx,store,best) { bytes=it }
                                select(Mode.Local)
                            } catch(e:CancellationException) { throw e }
                            catch(e:Exception) {
                                error=if(e is IllegalStateException) e.message.orEmpty() else "Download interrupted. Check your connection and resume."
                            } finally {
                                job=null
                                setBusy(false)
                            }
                        }
                    }
                }
            }
            if(error.isNotBlank()) Note(error)
        }
    }
    Gap()
}
