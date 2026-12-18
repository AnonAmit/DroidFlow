package dev.droidflow

import android.os.Build
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.*
import androidx.compose.ui.unit.*
import kotlin.math.*

val Signal = Color(0xFFFF403B)
val Ink @Composable get() = MaterialTheme.colorScheme.onBackground
val Muted @Composable get() = MaterialTheme.colorScheme.onSurfaceVariant
val Tile @Composable get() = MaterialTheme.colorScheme.surfaceContainer
val Raised @Composable get() = MaterialTheme.colorScheme.surfaceContainerHigh
val Matrix = FontFamily(Font(R.font.matrix))
val Mono = FontFamily.Monospace

@Composable fun FlowTheme(theme: String, content: @Composable () -> Unit) {
    val dark = theme=="Dark" || (theme!="Light" && isSystemInDarkTheme())
    val scheme = if (dark) darkColorScheme(background=Color(0xff090909),onBackground=Color(0xfff5f5f5),
        surface=Color(0xff101010),onSurface=Color(0xfff5f5f5),onSurfaceVariant=Color(0xffacacac),
        surfaceContainer=Color(0xff1b1b1b),surfaceContainerHigh=Color(0xff2b2b2b),primary=Color.White,
        onPrimary=Color.Black,outline=Color(0xff858585))
    else lightColorScheme(background=Color(0xfff3f3f3),onBackground=Color(0xff141414),surface=Color.White,
        onSurface=Color(0xff141414),onSurfaceVariant=Color(0xff606060),surfaceContainer=Color.White,
        surfaceContainerHigh=Color(0xffe9e9e9),primary=Color.Black,onPrimary=Color.White)
    val colors=if (theme=="Dynamic" && Build.VERSION.SDK_INT>=31) {
        if (dark) dynamicDarkColorScheme(LocalContext.current) else dynamicLightColorScheme(LocalContext.current)
    } else scheme
    MaterialTheme(colorScheme=colors, content=content)
}

enum class Glyph(val data: String) {
    Home("M3 10L12 3L21 10V19Q21 21 19 21H15V14H9V21H5Q3 21 3 19Z"),
    Flows("M7 6H16C22 6 22 12 16 12H8C2 12 2 18 8 18H17 M14 15L17 18L14 21 M7 6A2 2 0 1 1 3 6A2 2 0 1 1 7 6"),
    Models("M2 7L12 2L22 7L12 12Z M2 12L12 17L22 12 M2 17L12 22L22 17"),
    History("M3 4V10H9 M3.5 10A9 9 0 1 1 4 16 M12 7V12L15.5 14.5"),
    Settings("M9 4L10 2H14L15 4L17 5L19 5L21.5 9L20 11V13L21.5 15L19 19L17 19L15 20L14 22H10L9 20L7 19L5 19L2.5 15L4 13V11L2.5 9L5 5H7Z M15.5 12A3.5 3.5 0 1 1 8.5 12A3.5 3.5 0 1 1 15.5 12"),
    Mic("M9 6A3 3 0 1 1 15 6V12A3 3 0 1 1 9 12V6 M5 11V12A7 7 0 0 0 19 12V11 M12 19V22"),
    Up("M5 11L12 4L19 11 M12 4V21"),
    Down("M6 9L12 15L18 9"),
    Right("M9 6L15 12L9 18"),
    Back("M20 12H4 M11 5L4 12L11 19"),
    Arrow("M6 18L18 6 M7 6H18V17"),
    Play("M6 4L20 12L6 20Z"),
    Add("M4 12H20 M12 4V20"),
    Close("M5 5L19 19M19 5L5 19"),
    Delete("M3 6H21M9 6V3H15V6 M5 6L6 21H18L19 6 M10 10V17 M14 10V17"),
    Chip("M5 5H19V19H5Z M9 9H15V15H9Z M9 2V5M15 2V5M9 19V22M15 19V22M2 9H5M2 15H5M19 9H22M19 15H22"),
    Calc("M5 2H19V22H5Z M8.5 6H15.5 M9 11H9.2M15 11H15.2M9 15H9.2M15 15V18 M9 18H9.2"),
    Scan("M3 8V3H8 M16 3H21V8 M3 16V21H8 M16 21H21V16 M3 12H21"),
    Lab("M9 3H15 M10 3V10L4 19Q3 21 6 21H18Q21 21 20 19L14 10V3 M7 15H17"),
    Lock("M5 10H19V21H5Z M8 10V7A4 4 0 1 1 16 7V10 M12 14V17"),
    Check("M4 12L10 18L20 6"),
    Edit("M4 16L16 4L20 8L8 20H4Z M13 7L17 11"),
    Cloud("M7 18A5 5 0 0 1 6 8A6 6 0 0 1 18 10A4 4 0 0 1 18 18Z"),
    Folder("M3 5H10L12 8H21V20H3Z")
}
@Composable fun IconLine(icon: Glyph, size: Int=22, tint: Color=Ink, stroke: Float=1.7f) {
    val path=remember(icon) { PathParser().parsePathString(icon.data).toPath() }
    Canvas(Modifier.size(size.dp)) {
        scale(this.size.width/24, this.size.height/24, Offset.Zero) {
            drawPath(path,tint,style=Stroke(stroke,cap=StrokeCap.Round,join=StrokeJoin.Round))
        }
    }
}
@Composable fun Round(icon: Glyph, label: String, bg: Color=Tile, tint: Color=Ink, onClick: () -> Unit) {
    Box(Modifier.size(48.dp).clip(CircleShape).background(bg).clickable(role=Role.Button,onClick=onClick)
        .semantics { contentDescription=label },contentAlignment=Alignment.Center) {
        IconLine(icon,23,tint,if (icon==Glyph.Up) 2.2f else 1.7f)
    }
}
@Composable fun Brand() {
    val ink=Ink
    Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(9.dp)) {
        Canvas(Modifier.size(30.dp)) {
            val u=size.width/30f
            drawLine(ink,Offset(4*u,4*u),Offset(4*u,26*u),4.5f*u,StrokeCap.Round)
            drawLine(ink,Offset(4*u,4*u),Offset(15*u,4*u),4.5f*u,StrokeCap.Round)
            drawArc(ink,-90f,180f,false,Offset(4*u,4*u),Size(22*u,22*u),style=Stroke(4.5f*u,cap=StrokeCap.Round))
            drawCircle(Signal,3.1f*u)
        }
        Text("DroidFlow",fontSize=24.sp,letterSpacing=(-0.9).sp,fontWeight=FontWeight.Medium)
    }
}

/** Sample an undulating sphere in 3D. Screen-space shading is baked once per size. */
private data class Point(val x: Float, val y: Float, val size: Float, val alpha: Float, val red: Boolean)
private fun constellation(): List<Point> {
    val points=ArrayList<Point>()
    for (row in 1..52) {
        val v=PI*(row/53.0-0.5)
        val count=(108*cos(v)).roundToInt()
        for (j in 0 until count) {
            val u=2*PI*(j+0.45*(row%2))/count
            val w=v+0.24*sin(2.0*u+v*2.2)*cos(v)+0.08*sin(3*u-3*v)*cos(v)
            val r=0.95+0.048*cos(3*w+2*u)*cos(v)
            val x=r*cos(w)*sin(u)
            val y=r*sin(w)
            val z=r*cos(w)*cos(u)
            val sx=(x*0.91-y*0.415)
            val sy=(x*0.415+y*0.91)
            val band=0.5+0.5*cos(v*6-0.8)
            val light=(0.32+0.60*band-0.23*sy+0.13*sx).coerceIn(0.0,1.0)
            val front=z>0
            val red=row in 27..28 && front
            val a=if(front) (0.17+0.83*light)*(0.5+0.55*sqrt(z)) else 0.09*(1+z)
            points += Point(sx.toFloat(),sy.toFloat(),if(front) (0.007+0.013*light).toFloat() else 0.009f,
                if(red) (0.65+0.35*z).toFloat() else a.toFloat().coerceIn(0f,1f),red)
        }
    }
    return points
}
@Composable fun Orb(active: Boolean=false, modifier: Modifier=Modifier) {
    val dots=remember { constellation() }
    val ink=Ink
    val angle = if (active) rememberInfiniteTransition(label="Listening").animateFloat(
        0f,360f,infiniteRepeatable(tween(12000,easing=LinearEasing)),label="Turn") else null
    Canvas(modifier.fillMaxWidth()) {
        val r=min(size.height*0.45f,size.width*0.30f)
        val c=center
        for (i in 0..119) {
            val t=i*PI/60
            val x=cos(t).toFloat()
            val y=sin(t).toFloat()
            val major=i%10==0
            drawLine(ink.copy(alpha=if(major) 0.46f else 0.17f),
                c+Offset(x,y)*r*1.075f,c+Offset(x,y)*r*(if(major) 1.113f else 1.09f),0.8.dp.toPx())
        }
        rotate(angle?.value ?: 0f) {
            dots.forEach {
                drawCircle((if(it.red) Signal else ink).copy(alpha=it.alpha),it.size*r,
                    c+Offset(it.x*r,it.y*r))
            }
        }
        for (side in listOf(-1,1)) for (i in 0..10) {
            val x=c.x + side*(1.27f*r+6.dp.toPx()*i)
            drawCircle(ink.copy(alpha=(0.30f-i*0.025f)),0.8.dp.toPx(),Offset(x,c.y))
        }
    }
}

@Composable fun Section(text: String, trailing: String?=null, click: () -> Unit={}) {
    Row(Modifier.fillMaxWidth().heightIn(min=42.dp),verticalAlignment=Alignment.CenterVertically) {
        Text(text.uppercase(),fontFamily=Mono,fontSize=12.sp,color=Muted,letterSpacing=1.4.sp,modifier=Modifier.weight(1f))
        if (trailing!=null) TextButton(onClick=click) { Text(trailing) }
    }
}
@Composable fun Item(icon: Glyph, title: String, sub: String?=null, end: Glyph=Glyph.Right, click: () -> Unit) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Tile)
        .clickable(role=Role.Button,onClick=click).padding(16.dp,14.dp),
        verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(14.dp)) {
        IconLine(icon)
        Column(Modifier.weight(1f)) {
            Text(title,fontSize=16.sp)
            if(!sub.isNullOrBlank()) Text(sub,color=Muted,fontSize=13.sp,lineHeight=18.sp)
        }
        IconLine(end,18,Muted)
    }
}
@Composable fun Primary(text: String, enabled: Boolean=true, action: () -> Unit) {
    Button(onClick=action,enabled=enabled,modifier=Modifier.fillMaxWidth().heightIn(min=54.dp)) {
        Text(text,fontSize=16.sp)
    }
}
