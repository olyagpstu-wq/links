package com.personalagent.app.agent

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * Calls Google's Gemini API (has a free usage tier, unlike GPT-4o/Claude/etc. which
 * require paid billing from the first call). Swap BASE_URL/model name and the request
 * body shape if you later move to a paid provider.
 *
 * Get a free key at: https://aistudio.google.com/app/apikey
 */
class GeminiClient(private val apiKey: String) {

    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    private val model = "gemini-2.0-flash" // fast + within the free tier as of writing

    /**
     * Sends the user's goal, the running history, and the current screen elements.
     * Returns exactly one JSON action object (see ActionSchema.fromJson).
     */
    fun decideNextAction(
        userGoal: String,
        history: List<String>,
        screenElements: List<ScreenElement>
    ): AgentAction {
        val systemInstructions = """
            You control an Android phone on behalf of its owner, one step at a time.
            You may ONLY respond with a single JSON object, no other text, matching one
            of these shapes exactly:
              {"action":"tap","nodeId":<int>}
              {"action":"type_text","nodeId":<int>,"text":"<string>"}
              {"action":"scroll","direction":"up|down|left|right"}
              {"action":"go_back"}
              {"action":"open_app","packageName":"<string>"}
              {"action":"say","message":"<string>"}
              {"action":"ask_confirmation","question":"<string>"}
              {"action":"done","summary":"<string>"}

            Rules:
            - Before sending any message, email, payment, or deleting anything, you MUST
              send "ask_confirmation" first and wait for the next turn's answer.
            - If the goal is accomplished, respond with "done".
            - If you cannot proceed safely or the goal is unclear, respond with "say"
              explaining what's blocking you, do not guess.
            - Only reference nodeId values that appear in the current screen elements list.
        """.trimIndent()

        val screenJson = JSONArray()
        screenElements.forEach { el ->
            screenJson.put(
                JSONObject()
                    .put("nodeId", el.nodeId)
                    .put("class", el.className)
                    .put("text", el.text)
                    .put("desc", el.contentDescription)
                    .put("clickable", el.isClickable)
                    .put("editable", el.isEditable)
            )
        }

        val prompt = buildString {
            append("GOAL: $userGoal\n\n")
            if (history.isNotEmpty()) {
                append("STEPS SO FAR:\n")
                history.forEach { append("- $it\n") }
                append("\n")
            }
            append("CURRENT SCREEN ELEMENTS (JSON):\n")
            append(screenJson.toString())
        }

        val requestBody = JSONObject()
            .put(
                "contents", JSONArray().put(
                    JSONObject().put(
                        "parts", JSONArray().put(JSONObject().put("text", prompt))
                    )
                )
            )
            .put(
                "systemInstruction", JSONObject().put(
                    "parts", JSONArray().put(JSONObject().put("text", systemInstructions))
                )
            )
            .put(
                "generationConfig", JSONObject()
                    .put("temperature", 0)
                    .put("responseMimeType", "application/json")
            )

        val url = "https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent?key=$apiKey"
        val request = Request.Builder()
            .url(url)
            .post(requestBody.toString().toRequestBody("application/json".toMediaType()))
            .build()

        client.newCall(request).execute().use { response ->
            val bodyStr = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                return AgentAction.Failed("API error ${response.code}: $bodyStr")
            }
            return try {
                val root = JSONObject(bodyStr)
                val text = root.getJSONArray("candidates")
                    .getJSONObject(0)
                    .getJSONObject("content")
                    .getJSONArray("parts")
                    .getJSONObject(0)
                    .getString("text")
                AgentAction.fromJson(JSONObject(text))
            } catch (e: Exception) {
                AgentAction.Failed("Could not parse API response: ${e.message}")
            }
        }
    }
}
