package com.personalagent.app.service

import android.accessibilityservice.AccessibilityService
import android.graphics.Rect
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.personalagent.app.agent.ScreenElement

/**
 * This service is the only part of the app that touches the screen.
 * It does two things only:
 *   1. dumpScreen() -> a list of visible, interactable elements (for the AI to "see")
 *   2. tap()/typeText()/scroll()/goBack() -> perform ONE concrete action on ONE element
 *
 * It never decides what to do on its own. AgentController tells it what to do,
 * one step at a time, and this service reports back whether the action succeeded.
 *
 * SAFETY: it deliberately skips password fields (isPassword) so credentials are
 * never read into the node list sent to the AI.
 */
class ScreenAgentAccessibilityService : AccessibilityService() {

    private val nodeRegistry = mutableMapOf<Int, AccessibilityNodeInfo>()

    companion object {
        // Simple singleton handle so AgentController (running in the app UI) can reach
        // the live service instance. Fine for a personal, single-user MVP.
        var instance: ScreenAgentAccessibilityService? = null
            private set
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    override fun onDestroy() {
        super.onDestroy()
        instance = null
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Stage 1: no autonomous reaction to events. The agent only acts when the
        // user has explicitly issued a command via AgentController.
    }

    override fun onInterrupt() {}

    /** Reads the current screen and returns a flat list of elements the model can act on. */
    fun dumpScreen(): List<ScreenElement> {
        nodeRegistry.clear()
        val root = rootInActiveWindow ?: return emptyList()
        val results = mutableListOf<ScreenElement>()
        var idCounter = 0

        fun visit(node: AccessibilityNodeInfo) {
            if (node.isPassword) return // never expose password field contents

            val hasUsefulInfo = node.isClickable || node.isEditable ||
                !node.text.isNullOrBlank() || !node.contentDescription.isNullOrBlank()

            if (hasUsefulInfo) {
                val id = idCounter++
                nodeRegistry[id] = node
                val bounds = Rect().also { node.getBoundsInScreen(it) }
                results.add(
                    ScreenElement(
                        nodeId = id,
                        className = node.className?.toString(),
                        text = node.text?.toString(),
                        contentDescription = node.contentDescription?.toString(),
                        isClickable = node.isClickable,
                        isEditable = node.isEditable,
                        bounds = bounds.toShortString()
                    )
                )
            }

            for (i in 0 until node.childCount) {
                node.getChild(i)?.let { visit(it) }
            }
        }

        visit(root)
        return results
    }

    fun tap(nodeId: Int): Boolean {
        val node = nodeRegistry[nodeId] ?: return false
        return node.performAction(AccessibilityNodeInfo.ACTION_CLICK)
    }

    fun typeText(nodeId: Int, text: String): Boolean {
        val node = nodeRegistry[nodeId] ?: return false
        val arguments = android.os.Bundle()
        arguments.putCharSequence(
            AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE,
            text
        )
        return node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, arguments)
    }

    fun scroll(direction: String): Boolean {
        val root = rootInActiveWindow ?: return false
        val action = when (direction) {
            "down" -> AccessibilityNodeInfo.ACTION_SCROLL_FORWARD
            "up" -> AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD
            else -> AccessibilityNodeInfo.ACTION_SCROLL_FORWARD
        }
        // Find the first scrollable node and scroll it.
        var found = false
        fun visit(node: AccessibilityNodeInfo) {
            if (found) return
            if (node.isScrollable) {
                node.performAction(action)
                found = true
                return
            }
            for (i in 0 until node.childCount) {
                node.getChild(i)?.let { visit(it) }
            }
        }
        visit(root)
        return found
    }

    fun goBack(): Boolean {
        return performGlobalAction(GLOBAL_ACTION_BACK)
    }
}
