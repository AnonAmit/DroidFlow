package dev.droidflow

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.*
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[36],qualifiers="w412dp-h892dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AppTest {
    @get:Rule val ui = createAndroidComposeRule<MainActivity>()

    private fun capture(name: String) {
        ui.waitForIdle()
        ui.runOnIdle {
            val view=ui.activity.window.decorView
            val bitmap=Bitmap.createBitmap(view.width,view.height,Bitmap.Config.ARGB_8888)
            view.draw(Canvas(bitmap))
            val out=File("build/screens/$name.png")
            out.parentFile?.mkdirs()
            out.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG,100,it) }
            bitmap.recycle()
        }
    }

    @Test fun homeAndSetup() {
        ui.onNodeWithText("Standing by").assertIsDisplayed()
        capture("Home")
        ui.onNodeWithText("Floating assistant").performClick()
        ui.onNodeWithText("Hands-free voice").assertExists()
        ui.onNodeWithText("All supported apps").assertExists()
        ui.onNodeWithText("Choose apps").assertDoesNotExist()
        capture("Assistant")
        ui.onNodeWithContentDescription("Back").performClick()
        ui.onNodeWithContentDescription("Command").performTextInput("Tap Start")
        ui.onNodeWithContentDescription("Start agent").performClick()
        ui.onNodeWithText("Open Accessibility").assertExists()
        capture("Setup")
        ui.onNodeWithContentDescription("Back").performClick()
        ui.onNodeWithText("Tap Start").assertExists()
        ui.onNodeWithText("Models").performClick()
        ui.onNodeWithText("Local GGUF").assertExists()
        capture("Models")
        ui.onNodeWithText("OpenAI").performClick()
        ui.onNodeWithText("Automatic model selection").assertExists()
        ui.onNodeWithText("Save and use").assertIsNotEnabled()
        ui.onNodeWithText("Cancel").performClick()
        ui.onNodeWithText("Flows").performClick()
        ui.onNodeWithText("Create flow").assertExists()
        ui.onNodeWithText("History").performClick()
        ui.onNodeWithText("NO RUNS YET").assertExists()
        ui.onNodeWithText("Home").performClick()
        ui.onNodeWithContentDescription("Settings").performClick()
        ui.onNodeWithText("Light").performClick()
        ui.onNodeWithContentDescription("Back").performClick()
        ui.onNodeWithContentDescription("Command").performTextClearance()
        capture("Light")
    }

    @Test fun localStorageAndProviderBoundary() {
        val store=Store(ui.activity)
        store.save(listOf(Flow("test.app","Tap Start")))
        Assert.assertEquals("Tap Start",store.flows().single().command)
        Assert.assertTrue(runCatching { store.flows("""[{"app":"x"}]""") }.isFailure)
        Assert.assertTrue(runCatching { endpoint("http://example.com") }.isFailure)
        Assert.assertTrue(runCatching { endpoint("https://a:b@example.com") }.isFailure)
        Assert.assertEquals("example.com",endpoint("https://example.com/v1/chat/completions").host)
    }
}
