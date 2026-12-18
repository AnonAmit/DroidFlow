package dev.droidflow

import android.Manifest
import android.os.Build
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.*
import androidx.compose.ui.viewinterop.AndroidView
import dev.droidflow.core.*

@Composable
fun Assistant(activity: ComponentActivity, store: Store, service: ControlService?, session: Session?,
              mic: Boolean, first: String?, setup: () -> Unit, models: () -> Unit,
              finish: () -> Unit, error: (String) -> Unit) {
    val supported=remember { HandsFreeSpeech.supported(activity) }
    var voice by remember { mutableStateOf(if(session!=null) mic else supported) }
    val remote=store.mode==Mode.Remote
    fun begin(useMic: Boolean) {
        val active=service ?: return setup()
        runCatching {
            active.startSession(activity,useMic,first)
            finish()
        }.onFailure { active.endSession(); error("Could not start. Unlock the phone and check Accessibility, microphone and notification access.") }
    }
    val permissions=rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        if(HandsFreeSpeech.available(activity)) begin(true)
        else { voice=false; error("Voice needs microphone and notification access. You can still use the ball to type commands.") }
    }
    Box(Modifier.fillMaxWidth().height(119.dp).clip(RoundedCornerShape(30.dp)).background(Tile),contentAlignment=Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val gap=12.dp.toPx()
            for(i in 0..(size.width/gap).toInt()) for(j in 0..(size.height/gap).toInt())
                drawCircle(androidx.compose.ui.graphics.Color.Gray.copy(alpha=.33f),.8.dp.toPx(),
                    androidx.compose.ui.geometry.Offset(i*gap+gap/2,j*gap+gap/2))
        }
        AndroidView(factory={ Capsule(it) {}.apply { importantForAccessibility=android.view.View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS } },
            modifier=Modifier.width(248.dp),update={
                it.bind(Live(Phase.Idle,"Drag to move the ball"),false,!remote,false)
                it.ball.phase=Phase.Planning
            })
    }
    Spacer(Modifier.height(14.dp))
    Text(if(session==null) "One session across apps" else "Your session is active",fontSize=23.sp,letterSpacing=(-.6).sp)
    if(first!=null) Note("First task · "+first)
    Note("Drag the ball to either edge. Tap to type, or tap during a task to pause or resume. Stop ends the session.")
    if(session!=null) {
        Primary("End session") { service?.endSession();finish() }
        Gap()
    }
    if(service==null) {
        Item(Glyph.Lock,"Set up device control","Enable DroidFlow in Accessibility",click=setup)
        Gap()
    }
    Item(Glyph.Models,store.mode.label,if(store.mode==Mode.Rules) "Fixed commands · Choose a model for AI" else
        if(remote) store.str("remote") else store.str("file"),click=models)
    Gap()
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Tile).padding(16.dp,12.dp),
        verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)) {
        IconLine(Glyph.Flows,22)
        Column(Modifier.weight(1f)) {
            Text("All supported apps",fontSize=16.sp)
            Text("Name an app or continue on the current screen",color=Muted,fontSize=13.sp,lineHeight=18.sp)
        }
        IconLine(Glyph.Check,18)
    }
    Gap()
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Tile).padding(16.dp,12.dp),
        verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)) {
        IconLine(Glyph.Mic,22,if(voice) Signal else Muted)
        Column(Modifier.weight(1f)) {
            Text("Hands-free voice",fontSize=16.sp)
            Text(if(supported) "On-device recognition" else "Requires Android 12+ and offline speech",color=Muted,fontSize=13.sp)
        }
        Switch(checked=voice,onCheckedChange={voice=it},enabled=supported)
    }
    if(voice) Note("Your mic stays on across apps. Anyone nearby can give commands. Speak to interrupt, or say “stop” to end. Locking the phone ends the session.")
    Note("During a task, DroidFlow can read labels, navigate, scroll and enter your words across supported apps. Routine actions run automatically. Sensitive or unclear actions wait for approval or stop.")
    if(remote) Note("For this session, share each AI instruction and redacted screen labels from any supported app you use in a task with "+store.str("url")+" using "+store.str("remote")+". Labels can include personal data.")
    Gap()
    Primary(when {
        service==null -> "Set up device control"
        remote -> "Share and start session"
        voice -> "Start hands-free"
        else -> "Start floating ball"
    },service?.busy!=true) {
        when {
            service==null -> setup()
            !voice -> begin(false)
            HandsFreeSpeech.available(activity) -> begin(true)
            else -> permissions.launch(if(Build.VERSION.SDK_INT>=33) arrayOf(Manifest.permission.RECORD_AUDIO,
                Manifest.permission.POST_NOTIFICATIONS) else arrayOf(Manifest.permission.RECORD_AUDIO))
        }
    }
    Note("Try “Open Calculator and multiply five times five” with a supported Calculator app.")
}
