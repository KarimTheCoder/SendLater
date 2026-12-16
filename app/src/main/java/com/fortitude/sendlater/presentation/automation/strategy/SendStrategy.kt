package com.fortitude.sendlater.presentation.automation.strategy

import com.fortitude.sendlater.domain.model.Platform
import javax.inject.Inject
import javax.inject.Singleton

/** Minimal node interface over AccessibilityNodeInfo so node matching is unit-testable on JVM. */
interface UiNode {
    val viewIdResourceName: String?
    val contentDescription: String?
    val text: String?
    val className: String?
    val isClickable: Boolean
    val isEditable: Boolean
    val isEnabled: Boolean
    val children: List<UiNode>

    fun click(): Boolean
    fun setText(value: String): Boolean
}

interface SendStrategy {
    /** True when the deep link cannot pre-fill text and Accessibility must insert it. */
    val requiresTextInjection: Boolean
    fun findInputNode(root: UiNode): UiNode?
    fun findSendNode(root: UiNode): UiNode?
}

@Singleton
class SendStrategyFactory @Inject constructor() {
    fun forPlatform(platform: Platform): SendStrategy = when (platform) {
        Platform.WHATSAPP, Platform.WHATSAPP_BUSINESS -> WhatsAppStrategy
        Platform.TELEGRAM -> TelegramStrategy
        Platform.MESSENGER -> MessengerStrategy
    }
}

object WhatsAppStrategy : SendStrategy {
    override val requiresTextInjection: Boolean = false

    private val sendIds = setOf("com.whatsapp:id/send", "com.whatsapp.w4b:id/send")
    private val inputIds = setOf("com.whatsapp:id/entry", "com.whatsapp.w4b:id/entry")

    override fun findInputNode(root: UiNode): UiNode? =
        findFirst(root) { it.isEditable && it.viewIdResourceName in inputIds }
            ?: findFirst(root) { it.isEditable }

    override fun findSendNode(root: UiNode): UiNode? =
        findFirst(root) { it.isEnabled && it.isClickable && it.viewIdResourceName in sendIds }
            ?: findBySendLabel(root)
}

object TelegramStrategy : SendStrategy {
    override val requiresTextInjection: Boolean = false

    override fun findInputNode(root: UiNode): UiNode? =
        findFirst(root) { it.isEditable }

    override fun findSendNode(root: UiNode): UiNode? =
        findFirst(root) {
            it.isEnabled && it.isClickable &&
                it.viewIdResourceName?.let { id ->
                    id.endsWith(":id/chat_send_button") || id.endsWith(":id/send_button")
                } == true
        } ?: findBySendLabel(root)
}

object MessengerStrategy : SendStrategy {
    override val requiresTextInjection: Boolean = true

    override fun findInputNode(root: UiNode): UiNode? =
        findFirst(root) {
            it.isEditable && it.className?.contains("EditText", ignoreCase = true) == true
        } ?: findFirst(root) { it.isEditable }

    override fun findSendNode(root: UiNode): UiNode? =
        findFirst(root) {
            it.isEnabled && it.isClickable &&
                it.viewIdResourceName?.contains("send", ignoreCase = true) == true
        } ?: findBySendLabel(root)
}

private fun findBySendLabel(root: UiNode): UiNode? =
    findFirst(root) {
        it.isEnabled && it.isClickable &&
            it.contentDescription?.trim()?.equals("send", ignoreCase = true) == true
    } ?: findFirst(root) {
        it.isEnabled && it.isClickable &&
            it.text?.trim()?.equals("send", ignoreCase = true) == true
    }

private const val MAX_NODES_VISITED = 400

private fun findFirst(root: UiNode, predicate: (UiNode) -> Boolean): UiNode? {
    val queue = ArrayDeque<UiNode>()
    queue.addLast(root)
    var visited = 0
    while (queue.isNotEmpty() && visited < MAX_NODES_VISITED) {
        val node = queue.removeFirst()
        visited++
        if (predicate(node)) return node
        node.children.forEach { queue.addLast(it) }
    }
    return null
}
