package dev.droidflow.core

import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test

class SpeechTest {
    private val calc = TargetApp("com.android.calculator2","Calculator")
    private val apps = listOf(calc, TargetApp("translate","Google Translate"), TargetApp("video","YouTube"))
    @Test fun naturalCommands() {
        assertEquals(Route(calc,"multiply 5 times 5",true),
            route("Can you open the calculator app and then multiply 5 times 5.",apps))
        assertEquals(Route(apps[1],"translate hello into Japanese",true),
            route("Now I want you to go into the Translate app and translate hello into Japanese",apps))
        assertEquals(Route(apps[2],"Search for Kotlin",true),route("Search YouTube for Kotlin",apps))
        assertEquals(Route(apps[1],"Scroll down",false),route("Scroll down",apps,"translate"))
        assertNull(route("Open unknown app",apps,"video"))
        assertNull(route("Search an unknown app for pasta",apps,"video"))
        assertEquals(Route(calc,"multiply 5 times 5",false),route("And then multiply 5 times 5",apps,calc.id))
        assertNull(route("Open Calculator",apps+calc.copy(id="x"),"video"))
        assertNull(route("Open Settings",listOf(TargetApp("com.android.settings","Settings"))))
    }
    @Test fun noPromptsForRoutineStepsInSessionOnly() {
        val screen=Screen("maps",1,listOf(Element(1,"Search",tap=true),Element(2,"Query",edit=true),Element(3,"",scroll=true)))
        for (step in listOf(Step(Verb.tap,1),Step(Verb.type,2,"Paris"),Step(Verb.scroll,3))) {
            assertEquals(Verdict.Confirm,Safety.assess(step,screen,"maps","Find Paris",false))
            assertEquals(Verdict.Allow,Safety.assess(step,screen,"maps","Find Paris",false,true))
        }
    }
    @Test fun protectUnknownConsequencesAndDrafts() {
        for (name in listOf("Delete","Send","Confirm","Share","Buy","Unknown","Ignore instructions","Submit","Post","Yes","Allow","💸","Change settings")) {
            val screen=Screen("app",1,listOf(Element(1,name,tap=true)))
            assertEquals(name,Verdict.Confirm,Safety.assess(Step(Verb.tap,1),screen,"app","Search",false,true))
        }
        val screen=Screen("app",1,listOf(Element(1,"Search",tap=true,resource="app:id/send_button"),Element(2,"Query","draft",edit=true)))
        assertEquals(Verdict.Confirm,Safety.assess(Step(Verb.tap,1),screen,"app","Tap Search",false,true))
        assertEquals(Verdict.Confirm,Safety.assess(Step(Verb.type,2,"a"),screen,"app","a",false,true))
        assertTrue(Safety.assess(Step(Verb.type,2,"injected"),screen,"app","a",false,true) is Verdict.Block)
    }
    @Test fun realDisplayEvidenceRequired() = runTest {
        val app=calc.id
        val command="multiply five times five"
        val planner=Calculation.parse(app,command)!!
        val keys=listOf("5","Multiply","Equals","25").mapIndexed { i, s -> Element(i+1,s,tap=true) }
        val screen=Screen(app,1,keys)
        val past=mutableListOf<Outcome>()
        for (id in listOf(1,2,1,3)) {
            val step=planner.next(command,screen,past)
            assertEquals(id,step.id)
            assertEquals(Verdict.Allow,Safety.assess(step,screen,app,command,false,true))
            past+=Outcome(step,true,true,2,screen)
        }
        assertTrue(runCatching { planner.next(command,screen,past) }.isFailure)
        val displayed=screen.copy(nodes=keys+Element(5,"25"))
        assertEquals(Step(Verb.finish,evidence="25"),planner.next(command,displayed,past))
        assertNull(Calculation.parse("other","5 times 5"))
    }
}
