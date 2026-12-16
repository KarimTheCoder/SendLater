package com.fortitude.sendlater.presentation.automation.strategy

import android.os.Bundle
import android.view.accessibility.AccessibilityNodeInfo

/** Wraps a live [AccessibilityNodeInfo] for [SendStrategy]. */
class AccessibilityNodeWrapper(private val info: AccessibilityNodeInfo) : UiNode {
    override val viewIdResourceName: String? get() = info.viewIdResourceName
    override val contentDescription: String? get() = info.contentDescription?.toString()
    override val text: String? get() = info.text?.toString()
    override val className: String? get() = info.className?.toString()
    override val isClickable: Boolean get() = info.isClickable
    override val isEditable: Boolean get() = info.isEditable
    override val isEnabled: Boolean get() = info.isEnabled

    override val children: List<UiNode>
        get() = (0 until info.childCount).mapNotNull { i ->
            info.getChild(i)?.let(::AccessibilityNodeWrapper)
        }

    override fun click(): Boolean = info.performAction(AccessibilityNodeInfo.ACTION_CLICK)

    override fun setText(value: String): Boolean {
        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, value)
        }
        return info.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
    }
}
