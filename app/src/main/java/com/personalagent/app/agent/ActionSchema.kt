package com.personalagent.app.agent

/**
 * Structured actions the AI is allowed to request. The model NEVER sends code or
 * free-form commands — only one of these fixed action types with fixed fields.
 * This is what "structured action schema instead of arbitrary code execution" means
 * in practice: ScreenAgentAccessibilityService.kt only knows how to execute these.
 */
sealed class AgentAction {
    data class Tap(val nodeId: Int) : AgentAction()
    data class TypeText(val nodeId: Int, val text: String) : AgentAction()
    data class Scroll(val direction: String) : AgentAction() // "up" | "down" | "left" | "right"
    data class GoBack(val unused: Boolean = true) : AgentAction()
    data class OpenApp(val packageName: String) : AgentAction()
    data class Say(val message: String) : AgentAction() // speak to the user, no screen action
    data class AskConfirmation(val question: String) : AgentAction() // e.g. before send/pay/delete
    data class Done(val summary: String) : AgentAction()
    data class Failed(val reason: String) : AgentAction()

    companion object {
        /** Parses the one JSON object the model is allowed to return. Anything else -> Failed. */
        fun fromJson(json: org.json.JSONObject): AgentAction {
            return try {
                when (json.getString("action")) {
                    "tap" -> Tap(json.getInt("nodeId"))
                    "type_text" -> TypeText(json.getInt("nodeId"), json.getString("text"))
                    "scroll" -> Scroll(json.getString("direction"))
                    "go_back" -> GoBack()
                    "open_app" -> OpenApp(json.getString("packageName"))
                    "say" -> Say(json.getString("message"))
                    "ask_confirmation" -> AskConfirmation(json.getString("question"))
                    "done" -> Done(json.optString("summary", "Task complete."))
                    else -> Failed("Model returned unknown action: ${json.optString("action")}")
                }
            } catch (e: Exception) {
                Failed("Could not parse model response: ${e.message}")
            }
        }
    }
}

/** One element the agent can see and act on, read from the accessibility node tree. */
data class ScreenElement(
    val nodeId: Int,
    val className: String?,
    val text: String?,
    val contentDescription: String?,
    val isClickable: Boolean,
    val isEditable: Boolean,
    val bounds: String
)
