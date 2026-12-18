package dev.droidflow.core

import kotlinx.coroutines.*

interface Device {
    suspend fun read(): Screen
    suspend fun approve(step: Step, target: Element, screen: Screen): Boolean
    /** Must compare a freshly traversed window before dispatch, even after approval. */
    suspend fun dispatch(step: Step, expected: Screen): Boolean
    suspend fun awaitChange(previous: Screen): Screen
}

data class Live(val phase: Phase, val message: String, val count: Int = 0)
class Agent(private val port: Device, private val planner: Planner,
            private val scope: String, private val trustedLab: Boolean,
            private val update: (Live) -> Unit, private val limit: Int = 24,
            private val handsFree: Boolean = false) {
    suspend fun run(objective: String): List<Outcome> = withTimeout(if(handsFree) 180_000L else 120_000L) {
        val calculation=Calculation.parse(scope,objective)
        val usingModel=planner !is Commands && planner !is Calculation
        val expected=if (usingModel) Regex("""(?i)\bthen\s+(?:verify|check that)\s+(.+?)(?:\s+appears)?[.]?$""")
            .find(objective)?.groupValues?.get(1)?.trim()?.takeIf { it.length in 1..100 } else null
        val history = mutableListOf<Outcome>()
        fun state(phase: Phase, message: String) = update(Live(phase, message, history.size))
        fun validate(screen: Screen) = check(Safety.accepts(screen, scope)) { "Protected or unexpected screen" }
        var initial: Screen? = null
        val seen = mutableSetOf<Pair<Int, Step>>()
        while (history.size < limit) {
            ensureActive()
            state(Phase.Observing, "Reading visible controls")
            val before = port.read()
            validate(before)
            if (initial == null) initial = before
            state(Phase.Planning, "Selecting next action")
            val step = when {
                // A newly visible, explicitly requested result ends the turn even if the
                // model would repeat its last action. Recheck the entire window below.
                expected!=null && history.lastOrNull()?.verified==true &&
                    !initial.shows(expected) && before.shows(expected) -> Step(Verb.finish,evidence=expected)
                usingModel && calculation!=null -> {
                    // Constrain a calculator tap to the next key of this exact expression.
                    // Never let the model substitute another operation or a nearby digit.
                    val key=calculation.next(objective,before,history)
                    if(key.action==Verb.tap) {
                        val proposed=planner.next(objective,before,history)
                        check(proposed.action==Verb.tap) { "The calculator display is not verified" }
                    }
                    key
                }
                else -> planner.next(objective, before, history)
            }
            ensureActive()
            val target = before.nodes.firstOrNull { it.id == step.id }
            val label = step.describe(target)
            check(seen.add(before.hash to step)) { "Repeated action stopped" }
            when (val verdict = Safety.assess(step, before, scope, objective, trustedLab, handsFree)) {
                is Verdict.Block -> error(verdict.reason)
                Verdict.Confirm -> {
                    state(Phase.AwaitingConfirmation, label)
                    if (!port.approve(step, requireNotNull(target), before)) throw CancellationException("Declined")
                }
                Verdict.Allow -> Unit
            }
            ensureActive()
            check(before == port.read()) { "Screen changed. Start again" }
            if (step.action == Verb.inspect || step.action == Verb.finish) {
                if (step.action == Verb.finish) {
                    check(before.shows(step.evidence) && (expected==null || expected.equals(step.evidence,true))) { "Result could not be verified" }
                    if (calculation!=null) check(calculation.displayed(before)==step.evidence) {
                        "The calculator display does not match"
                    }
                    check(planner is Commands || history.any { it.verified } &&
                        (calculation!=null || !initial.shows(step.evidence))) {
                        "No verified work"
                    }
                } else check(planner is Commands) { "Model could not verify the result" }
                state(Phase.Completed, if (step.action == Verb.finish) "Verified “${Safety.redact(step.evidence)}”"
                    else if (history.isEmpty()) "Found ${before.nodes.size} elements" else "Verified ${history.size} actions")
                return@withTimeout history
            }
            state(Phase.Executing, label)
            val start = System.nanoTime()
            val accepted = port.dispatch(step, before)
            ensureActive()
            state(Phase.Verifying, "Checking the result")
            val after = if (accepted) port.awaitChange(before) else before
            validate(after)
            val verified = accepted && when (step.action) {
                Verb.type -> after.nodes.any { it.edit && it.path == target?.path && it.value == step.text }
                Verb.tap, Verb.scroll -> before.nodes != after.nodes
                else -> false
            }
            val error = when {
                !accepted -> "Android rejected the action"
                !verified -> "No verifiable screen change"
                else -> null
            }
            history += Outcome(step, accepted, verified, (System.nanoTime()-start)/1_000_000, after, error)
            if (!verified && (planner is Commands || calculation!=null || planner is Calculation || history.count { !it.verified } >= 2))
                error(error ?: "Verification failed")
        }
        error("Action limit reached")
    }
}
