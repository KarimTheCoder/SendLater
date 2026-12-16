package com.fortitude.sendlater.data.launcher

import android.content.Intent
import android.net.Uri
import androidx.core.net.toUri
import com.fortitude.sendlater.domain.model.Platform
import com.fortitude.sendlater.domain.model.Recipient
import com.fortitude.sendlater.presentation.automation.packageName
import javax.inject.Inject
import javax.inject.Singleton

/** Builds deep-link intents that open a target chat pre-filled where supported. */
@Singleton
class DeepLinkFactory @Inject constructor() {

    fun buildChatIntent(platform: Platform, recipient: Recipient, text: String): Intent {
        val uri = when (platform) {
            Platform.WHATSAPP, Platform.WHATSAPP_BUSINESS -> {
                val phone = Uri.encode(recipient.phoneDigits)
                val encodedText = Uri.encode(text)
                "https://api.whatsapp.com/send?phone=$phone&text=$encodedText".toUri()
            }
            Platform.TELEGRAM -> {
                val encodedText = Uri.encode(text)
                if (recipient.isPhoneNumber) {
                    "tg://msg?to=${Uri.encode(recipient.phoneDigits)}&text=$encodedText".toUri()
                } else {
                    "tg://resolve?domain=${Uri.encode(recipient.username)}&text=$encodedText".toUri()
                }
            }
            Platform.MESSENGER -> {
                "fb-messenger://user-thread/${Uri.encode(recipient.username)}".toUri()
            }
        }
        return Intent(Intent.ACTION_VIEW, uri).apply {
            setPackage(platform.packageName)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
    }
}
