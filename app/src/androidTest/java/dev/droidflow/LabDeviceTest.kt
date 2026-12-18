package dev.droidflow

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dev.droidflow.core.Commands
import dev.droidflow.core.TargetApp
import dev.droidflow.core.LAB
import dev.droidflow.core.Phase
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.*
import org.junit.runner.RunWith

/** Runs only when explicitly selected on a disposable device with manually granted access. */
@RunWith(AndroidJUnit4::class)
class LabDeviceTest {
    @get:Rule val ui = createAndroidComposeRule<MainActivity>()
    @Test fun formOnRealDevice() {
        Assume.assumeTrue(InstrumentationRegistry.getArguments().getString("flowLab") == "yes")
        val service = runBlocking { withTimeout(10_000) { ControlService.connection.first { it != null }!! } }
        val instruction = "Tap Start then Type Ada into Name then Tap Preview then verify Hello, Ada"
        ui.activityRule.scenario.onActivity { activity ->
            check(activity.packageManager.checkSignatures(activity.packageName, LAB) ==
                android.content.pm.PackageManager.SIGNATURE_MATCH)
            service.begin(activity, Request(LAB, "Flow Lab", instruction, Mode.Rules), Commands())
        }
        val outcome = runBlocking {
            withTimeout(32_000) {
                ControlService.status.first { it.phase in listOf(Phase.Completed, Phase.Failed, Phase.Cancelled) }
            }
        }
        Assert.assertEquals(outcome.message, Phase.Completed, outcome.phase)
        Assert.assertEquals(3, outcome.count)
    }

    @Test fun floatingSessionFollowsUpAndStops() {
        Assume.assumeTrue(InstrumentationRegistry.getArguments().getString("flowLab") == "yes")
        val service=runBlocking { withTimeout(10_000) { ControlService.connection.first { it!=null }!! } }
        val scenario=ui.activityRule.scenario
        try {
            scenario.onActivity { activity ->
                check(activity.packageManager.checkSignatures(activity.packageName,LAB)==android.content.pm.PackageManager.SIGNATURE_MATCH)
                check(Store(activity).mode==Mode.Rules)
                service.startSession(activity,false)
                service.submit("Open Flow Lab and tap Start then verify Started")
            }
            fun waitFor(phase: Phase) {
                val state=runBlocking { withTimeout(25_000) {
                    ControlService.status.first { it.phase==phase || it.phase==Phase.Failed }
                } }
                Assert.assertEquals(state.message,phase,state.phase)
            }
            waitFor(Phase.Completed)
            InstrumentationRegistry.getInstrumentation().runOnMainSync { service.submit("Tap Delete") }
            waitFor(Phase.AwaitingConfirmation)
            InstrumentationRegistry.getInstrumentation().runOnMainSync { service.submit("Stop") }
            Assert.assertNull(ControlService.session.value)
        } finally {
            InstrumentationRegistry.getInstrumentation().runOnMainSync { service.endSession() }
        }
    }

    @Test fun persistentTwoAppSession() {
        Assume.assumeTrue(InstrumentationRegistry.getArguments().getString("crossApp")=="yes")
        val device=InstrumentationRegistry.getInstrumentation()
        val service=runBlocking { withTimeout(10_000) { ControlService.connection.first { it!=null }!! } }
        fun awaitMessage(needle:String) {
            val live=runBlocking { withTimeout(45_000) {
                ControlService.status.first { (it.phase==Phase.Completed && it.message.contains(needle)) ||
                    it.phase==Phase.Failed || it.phase==Phase.AwaitingConfirmation }
            } }
            Assert.assertEquals(live.message,Phase.Completed,live.phase)
            Assert.assertNotNull(ControlService.session.value)
        }
        try {
            ui.activityRule.scenario.onActivity { activity ->
                check(Store(activity).mode==Mode.Rules)
                for(pkg in listOf(LAB,"dev.droidflow.calculator"))
                    check(activity.packageManager.checkSignatures(activity.packageName,pkg)==android.content.pm.PackageManager.SIGNATURE_MATCH)
                service.startSession(activity,false,"Open Flow Calculator")
            }
            awaitMessage("Opened Flow Calculator")
            // The old one-off result panel expired after eight seconds.
            Thread.sleep(9000)
            Assert.assertNotNull(ControlService.session.value)
            device.runOnMainSync {
                Assert.assertTrue("The ball must still be attached",service.overlayVisible)
                service.submit("Multiply five by five")
            }
            awaitMessage("25")
            device.runOnMainSync {
                service.submit("Open Flow Calculator and multiply six by seven then open Flow Lab and type the result into Name then tap Preview then verify Hello, 42")
            }
            awaitMessage("Hello, 42")
        } finally {
            device.runOnMainSync { service.endSession() }
        }
    }
}
