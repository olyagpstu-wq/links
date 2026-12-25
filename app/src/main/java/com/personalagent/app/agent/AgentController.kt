package com.personalagent.app.agent

import com.personalagent.app.service.ScreenAgentAccessibilityService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * The agent loop described in the project spec:
 *   receive instruction -> observe screen -> plan next action -> execute -> observe
 *   result -> repeat until done, stopped, or a confirmation is needed.
 *
 * This is the ONLY place that decides to keep looping. The AI model never triggers
 * itself; it is called once per step and its action is the only thing executed.
 */
class AgentController(
    private val geminiClient: GeminiClient,
    private val onLog: (String) -> Unit,
    private val onNeedsConfirmation: (String, onYes: () -> Unit, onNo: () -> Unit) -> Unit,
    private val onFinished: (String) -> Unit
) {
    @Volatile private var stopRequested = false
    private val history = mutableListOf<String>()
    private val MAX_STEPS = 25 // hard safety cap so a stuck loop can't run forever

    fun stop() {
        stopRequested = true
        onLog("Stop requested by user — halting after current step.")
    }

    fun run(userGoal: String, scope: CoroutineScope) {
        stopRequested = false
        history.clear()
        scope.launch(Dispatchers.Default) {
            runLoop(userGoal)
        }
    }

    private suspend fun runLoop(userGoal: String) {
        var steps = 0
        onLog("Goal: $userGoal")

        while (steps < MAX_STEPS) {
            if (stopRequested) {
                onFinished("Stopped by user after $steps step(s).")
                return
            }
            steps++

            val service = ScreenAgentAccessibilityService.instance
            if (service == null) {
                onFinished(
                    "Accessibility permission is not enabled, so I can't see or control " +
                        "the screen. Enable it in Settings > Accessibility > Personal Agent, then try again."
                )
                return
            }

            val screen = service.dumpScreen()
            onLog("Step $steps: observed ${screen.size} screen elements.")

            val action = geminiClient.decideNextAction(userGoal, history, screen)

            when (action) {
                is AgentAction.Tap -> {
                    val ok = service.tap(action.nodeId)
                    history.add("Tapped element #${action.nodeId} -> ${if (ok) "ok" else "failed"}")
                    onLog(history.last())
                }
                is AgentAction.TypeText -> {
                    val ok = service.typeText(action.nodeId, action.text)
                    history.add("Typed into element #${action.nodeId} -> ${if (ok) "ok" else "failed"}")
                    onLog(history.last())
                }
                is AgentAction.Scroll -> {
                    val ok = service.scroll(action.direction)
                    history.add("Scrolled ${action.direction} -> ${if (ok) "ok" else "failed"}")
                    onLog(history.last())
                }
                is AgentAction.GoBack -> {
                    service.goBack()
                    history.add("Pressed back")
                    onLog(history.last())
                }
                is AgentAction.OpenApp -> {
                    history.add("Requested opening app: ${action.packageName} (open it manually in Stage 1)")
                    onLog(history.last())
                }
                is AgentAction.Say -> {
                    onLog("Agent says: ${action.message}")
                }
                is AgentAction.AskConfirmation -> {
                    onLog("Needs your confirmation: ${action.question}")
                    var answered = false
                    var approved = false
                                onNeedsConfirmation(
                action.question,
                { approved = true; answered = true },
                { approved = false; answered = true }
            )
                    while (!answered && !stopRequested) {
                        delay(200)
                    }
                    history.add(if (approved) "User confirmed: ${action.question}" else "User declined: ${action.question}")
                    if (!approved) {
                        onFinished("Stopped: you declined the confirmation step.")
                        return
                    }
                }
                is AgentAction.Done -> {
                    onFinished(action.summary)
                    return
                }
                is AgentAction.Failed -> {
                    onFinished("Stopped due to an error: ${action.reason}")
                    return
                }
            }

            delay(400) // let the UI settle before the next screen read
        }

        onFinished("Stopped: reached the $MAX_STEPS-step safety limit without finishing.")
    }
}
