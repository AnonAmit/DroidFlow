package dev.droidflow

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.*
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DeviceTest {
    @get:Rule val ui = createAndroidComposeRule<MainActivity>()
    @Test fun setupIsReachable() {
        ui.onNodeWithContentDescription("Settings").performClick()
        ui.onNodeWithText("Access & setup").performScrollTo().performClick()
        ui.onNodeWithText("Run Flow Lab demo").assertExists()
    }
    @Test fun encryptedTokenIsBoundToEndpoint() {
        val store=Store(ui.activity,"droidflow-instrumentation")
        val url="https://example.invalid/v1/chat/completions"
        store.configure(url,"test","fixture-token")
        Assert.assertEquals("fixture-token",store.token(url))
        Assert.assertNotEquals("fixture-token",store.str("key"))
        Assert.assertTrue(runCatching { store.token("https://different.invalid") }.isFailure)
        store.reset()
    }
}
