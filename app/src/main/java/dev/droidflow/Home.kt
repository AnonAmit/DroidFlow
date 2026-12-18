package dev.droidflow

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.*
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.*
import dev.droidflow.core.*

enum class Page(val glyph: Glyph) {
    Home(Glyph.Home), Flows(Glyph.Flows), History(Glyph.History), Models(Glyph.Models),
    Settings(Glyph.Settings), Setup(Glyph.Lock), Assistant(Glyph.Mic)
}
@Composable fun Navigation(page: Page, select: (Page) -> Unit) {
    Column {
        HorizontalDivider(color=Ink.copy(alpha=0.09f),thickness=1.dp)
        Row(Modifier.fillMaxWidth().padding(horizontal=12.dp,vertical=8.dp)) {
            Page.entries.take(4).forEach { tab ->
                val active=page==tab
                val tint=if(active) Ink else Muted
                Column(Modifier.weight(1f).clip(CircleShape).clickable(role=Role.Tab){ select(tab) }
                    .semantics { selected=active }.padding(vertical=7.dp),
                    horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(5.dp)) {
                    Box {
                        IconLine(tab.glyph,23,tint)
                        if(active) Box(Modifier.align(Alignment.TopEnd).offset(x=6.dp).size(6.dp).background(Signal,CircleShape))
                    }
                    Text(tab.name,color=tint,fontSize=12.sp,lineHeight=15.sp)
                }
            }
        }
    }
}

@Composable fun Home(
    mode: Mode, command: String, edit: (String) -> Unit, listening: Boolean, mic: () -> Unit,
    connected: Boolean, floating: Boolean, history: List<Entry>, select: (Page) -> Unit,
    run: (String,String?) -> Unit, live: Live
) {
    val height=LocalConfiguration.current.screenHeightDp
    val hero=(height*0.242f).coerceIn(162f,245f)
    Row(Modifier.fillMaxWidth().padding(top=6.dp),verticalAlignment=Alignment.CenterVertically) {
        Brand()
        Spacer(Modifier.weight(1f))
        Row(Modifier.heightIn(min=48.dp).clip(CircleShape).clickable { select(Page.Models) }
            .padding(horizontal=10.dp),verticalAlignment=Alignment.CenterVertically,
            horizontalArrangement=Arrangement.spacedBy(5.dp)) {
            val remote=mode==Mode.Remote
            IconLine(if (remote) Glyph.Cloud else Glyph.Lock,14,if(remote) Signal else Muted)
            Text(if(remote) "Cloud" else "Local",fontFamily=Mono,color=if(remote) Signal else Muted,fontSize=13.sp)
        }
        Round(Glyph.Settings,"Settings") { select(Page.Settings) }
    }
    Spacer(Modifier.height((hero*0.072f).dp))
    Orb(active=listening, modifier=Modifier.height(hero.dp))
    Text(if(listening) "Listening" else if(floating) "Ready" else "Standing by",fontFamily=Matrix,fontSize=36.sp,
        lineHeight=42.sp,letterSpacing=(-1).sp,modifier=Modifier.fillMaxWidth().padding(top=10.dp),
        textAlign=androidx.compose.ui.text.style.TextAlign.Center)
    Spacer(Modifier.height(22.dp))
    val submit={ run(command,null) }
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(30.dp)).background(Tile)
        .border(1.dp,Ink.copy(alpha=.06f),RoundedCornerShape(30.dp)).padding(14.dp)) {
        BasicTextField(command,{ if(it.length<=500) edit(it) },modifier=Modifier.fillMaxWidth()
            .heightIn(min=60.dp).padding(start=7.dp,top=6.dp,end=7.dp)
            .semantics { contentDescription="Command" },
            textStyle=TextStyle(fontSize=20.sp,lineHeight=26.sp,color=Ink,letterSpacing=(-0.35).sp),
            maxLines=4,cursorBrush=SolidColor(Signal),keyboardOptions=KeyboardOptions(imeAction=ImeAction.Send),
            keyboardActions=KeyboardActions(onSend={ submit() }),
            decorationBox={ inner ->
                Box { if(command.isEmpty()) Text("What should I do?",fontSize=20.sp,color=Muted,letterSpacing=(-0.35).sp)
                    inner() }
            })
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
            Row(Modifier.heightIn(min=48.dp).clip(CircleShape).clickable { select(Page.Models) }
                .background(Raised).padding(horizontal=14.dp,vertical=8.dp),
                verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                IconLine(if(mode==Mode.Remote) Glyph.Cloud else Glyph.Chip,17)
                Text(mode.label,fontSize=13.sp)
                IconLine(Glyph.Down,14)
            }
            Spacer(Modifier.weight(1f))
            Round(Glyph.Mic,if(listening) "Stop listening" else "Voice input",if(listening) Signal else Raised,onClick=mic)
            Spacer(Modifier.width(8.dp))
            Round(Glyph.Up,"Start agent",Signal,Color.White,submit)
        }
    }
    Spacer(Modifier.height(14.dp))
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Tile)
        .clickable(role=Role.Button) { select(Page.Assistant) }.padding(14.dp,12.dp),
        verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(14.dp)) {
        Box(Modifier.size(42.dp).background(if(floating) Signal else Raised,CircleShape),contentAlignment=Alignment.Center) {
            IconLine(Glyph.Mic,20,if(floating) Color.White else Signal)
        }
        Column(Modifier.weight(1f)) {
            Text("Floating assistant",fontSize=16.sp)
            Text(if(floating) "Session active · Manage" else "Voice and text across apps",fontSize=13.sp,color=Muted)
        }
        IconLine(Glyph.Right,18,Muted)
    }
    Spacer(Modifier.height(10.dp))
    Section("Quick actions")
    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(9.dp)) {
        @Composable fun RowScope.quick(icon: Glyph, name: String, click: () -> Unit) {
            Column(Modifier.weight(1f).clip(RoundedCornerShape(23.dp)).background(Tile)
                .clickable(role=Role.Button,onClick=click).padding(14.dp),
                verticalArrangement=Arrangement.spacedBy(19.dp)) {
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) {
                    IconLine(icon,24)
                    IconLine(Glyph.Arrow,15,Muted)
                }
                Text(name,fontSize=14.sp,lineHeight=18.sp,letterSpacing=(-0.2).sp)
            }
        }
        quick(Glyph.Lab,"Run demo") { run("Tap Start then verify Started",LAB) }
        quick(Glyph.Calc,"Calculator") { run("Open","@calculator") }
        quick(Glyph.Scan,"Assistant") { select(Page.Assistant) }
    }
    Spacer(Modifier.height(18.dp))
    if(!connected) Item(Glyph.Lock,"Set up device control","Review access and try Flow Lab") { select(Page.Setup) }
    if(live.phase==Phase.Failed) {
        Spacer(Modifier.height(12.dp))
        Text(live.message,color=Muted)
    }
    if(history.isNotEmpty()) {
        Section("Recent tasks","See all") { select(Page.History) }
        history.take(3).forEach { EntryRow(it) }
    }
}

@Composable fun EntryRow(entry: Entry) {
    Row(Modifier.fillMaxWidth().padding(vertical=12.dp),verticalAlignment=Alignment.CenterVertically,
        horizontalArrangement=Arrangement.spacedBy(14.dp)) {
        Box(Modifier.size(42.dp).background(Tile,CircleShape),contentAlignment=Alignment.Center) {
            IconLine(if(entry.result=="Completed") Glyph.Check else Glyph.Close,19,if(entry.result=="Failed") Signal else Ink)
        }
        Column(Modifier.weight(1f)) {
            Text(entry.app,fontSize=16.sp)
            Text("${entry.result} · ${entry.steps} actions · ${entry.ms} ms",fontSize=12.sp,color=Muted)
        }
        Text(android.text.format.DateFormat.format("MMM d",entry.time).toString(),fontFamily=Mono,fontSize=12.sp,color=Muted)
    }
}
