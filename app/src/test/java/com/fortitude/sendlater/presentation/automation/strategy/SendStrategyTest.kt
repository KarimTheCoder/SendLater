package com.fortitude.sendlater.presentation.automation.strategy

import com.fortitude.sendlater.domain.model.Platform
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private class FakeUiNode(
    override val viewIdResourceName: String? = null,
    override val contentDescription: String? = null,
    override val text: String? = null,
    override val className: String? = null,
    override val isClickable: Boolean = false,
    override val isEditable: Boolean = false,
    override val isEnabled: Boolean = true,
    override val children: List<UiNode> = emptyList(),
) : UiNode {
    var clicked = false
    var setTextValue: String? = null

    override fun click(): Boolean {
        clicked = true
        return true
    }

    override fun setText(value: String): Boolean {
        setTextValue = value
        return true
    }
}

class SendStrategyTest {

    private val factory = SendStrategyFactory()

    @Test
    fun `whatsapp matches send button by resource id first`() {
        val sendBtn = FakeUiNode(viewIdResourceName = "com.whatsapp:id/send", isClickable = true)
        val root = FakeUiNode(children = listOf(FakeUiNode(text = "Chat"), sendBtn))

        val strategy = factory.forPlatform(Platform.WHATSAPP)
        assertFalse(strategy.requiresTextInjection)
        val found = strategy.findSendNode(root)
        assertEquals(sendBtn, found)
        assertTrue(found!!.click())
        assertTrue(sendBtn.clicked)
    }

    @Test
    fun `whatsapp business falls back to content description`() {
        val sendBtn = FakeUiNode(contentDescription = "Send", isClickable = true)
        val disabledBtn = FakeUiNode(viewIdResourceName = "com.whatsapp.w4b:id/send", isClickable = true, isEnabled = false)
        val root = FakeUiNode(children = listOf(disabledBtn, sendBtn))

        val found = factory.forPlatform(Platform.WHATSAPP_BUSINESS).findSendNode(root)
        assertEquals(sendBtn, found)
    }

    @Test
    fun `telegram finds chat_send_button`() {
        val sendBtn = FakeUiNode(viewIdResourceName = "org.telegram.messenger:id/chat_send_button", isClickable = true)
        val root = FakeUiNode(children = listOf(sendBtn))

        val strategy = factory.forPlatform(Platform.TELEGRAM)
        assertFalse(strategy.requiresTextInjection)
        assertEquals(sendBtn, strategy.findSendNode(root))
    }

    @Test
    fun `messenger requires text injection and locates input and send nodes`() {
        val input = FakeUiNode(className = "android.widget.EditText", isEditable = true)
        val send = FakeUiNode(contentDescription = "Send", isClickable = true)
        val root = FakeUiNode(children = listOf(input, send))

        val strategy = factory.forPlatform(Platform.MESSENGER)
        assertTrue(strategy.requiresTextInjection)
        val foundInput = strategy.findInputNode(root)
        assertNotNull(foundInput)
        assertTrue(foundInput!!.setText("Hey there"))
        assertEquals("Hey there", input.setTextValue)
        assertEquals(send, strategy.findSendNode(root))
    }

    @Test
    fun `returns null when no clickable send node exists`() {
        val root = FakeUiNode(children = listOf(FakeUiNode(text = "Send", isClickable = false)))
        assertNull(factory.forPlatform(Platform.WHATSAPP).findSendNode(root))
    }
}
