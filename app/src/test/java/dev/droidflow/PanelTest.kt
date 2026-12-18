package dev.droidflow

import android.graphics.*
import android.view.View
import android.widget.Button
import androidx.test.core.app.ApplicationProvider
import dev.droidflow.core.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.*
import java.io.File
import kotlin.math.sin

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[36],qualifiers="w412dp-h892dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PanelTest {
    @Test fun completedTaskKeepsSessionOverlayAttached() {
        val panel=FloatingPanel(ApplicationProvider.getApplicationContext(),{},{},{},{},{},{})
        fun advance()=org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper())
            .idleFor(10,java.util.concurrent.TimeUnit.SECONDS)
        val opened=Live(Phase.Completed,"Opened Calculator")
        try {
            for(voice in listOf(false,true)) {
                panel.show(opened,null,true,voice,true,false)
                advance()
                assertTrue("Missing session overlay, voice=$voice",panel.attached)
            }
            panel.show(opened,null,true,false,false,false)
            advance()
            assertFalse("One-off demo should dismiss",panel.attached)
        } finally { panel.hide() }
    }
    @Test fun grantBindsProviderAndPackages() {
        val store=Store(ApplicationProvider.getApplicationContext(),"grant")
        store.mode=Mode.Remote
        store.put("url","https://example.org/v1")
        store.put("remote","approved")
        val grant=Session(Mode.Remote,store.str("url"),store.str("remote"))
        val req=Request(LAB,"Lab","test",Mode.Remote)
        assertTrue(grant.permits(req,store))
        assertTrue(grant.permits(req.copy(pkg="other"),store))
        assertFalse(grant.permits(req.copy(pkg="com.android.settings"),store))
        store.put("remote","other")
        assertFalse(grant.permits(req,store))
        store.put("remote","approved")
        store.put("url","https://example.org/elsewhere")
        assertFalse(grant.permits(req,store))
        assertFalse(grant.copy(mode=Mode.Rules).permits(req,store))
    }
    @Test fun drawMotionAndCheckStop() {
        var stopped=false
        val capsule=Capsule(ApplicationProvider.getApplicationContext()) { stopped=true }
        val path=File("build/screens/motion").also { it.mkdirs() }
        val frame=Bitmap.createBitmap(804,174,Bitmap.Config.ARGB_8888)
        val canvas=Canvas(frame)
        for(i in 0 until 144) {
            val time=i/18f
            capsule.ball.previewTime=time
            capsule.ball.level=.47f+.37f*sin(time*5)
            val state=when(i) {
                in 0..13 -> Live(Phase.Listening,"Say a command")
                in 14..29 -> Live(Phase.Listening,"Open Calculator")
                in 30..44 -> Live(Phase.Listening,"Multiply five times five")
                in 45..60 -> Live(Phase.Observing,"Opening Calculator")
                in 61..74 -> Live(Phase.Executing,"Tap “5”")
                in 75..87 -> Live(Phase.Executing,"Tap “Multiply”",1)
                in 88..100 -> Live(Phase.Executing,"Tap “5”",2)
                in 101..113 -> Live(Phase.Executing,"Tap “Equals”",3)
                in 114..122 -> Live(Phase.Verifying,"Checking the result",3)
                else -> Live(Phase.Completed,"Verified “25”",4)
            }
            val running=state.phase !in listOf(Phase.Listening,Phase.Completed)
            capsule.bind(state,true,true,running,animate=false)
            capsule.measure(View.MeasureSpec.makeMeasureSpec(frame.width,View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(frame.height,View.MeasureSpec.AT_MOST))
            capsule.layout(0,0,frame.width,capsule.measuredHeight)
            frame.eraseColor(Color.TRANSPARENT)
            canvas.save()
            canvas.translate(0f,(frame.height-capsule.height)/2f)
            capsule.draw(canvas)
            canvas.restore()
            File(path,"%03d.png".format(i)).outputStream().use { frame.compress(Bitmap.CompressFormat.PNG,100,it) }
            assertTrue(capsule.caption.measuredWidth>0)
        }
        val emergency=capsule.getChildAt(2) as Button
        assertEquals(View.VISIBLE,emergency.visibility)
        emergency.performClick()
        assertTrue(stopped)
        frame.recycle()
    }
}
