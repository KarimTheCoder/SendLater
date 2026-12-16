package com.fortitude.sendlater.presentation.automation

import com.fortitude.sendlater.domain.model.Platform

/** Android package name for each supported messaging app. */
val Platform.packageName: String
    get() = when (this) {
        Platform.WHATSAPP -> "com.whatsapp"
        Platform.WHATSAPP_BUSINESS -> "com.whatsapp.w4b"
        Platform.TELEGRAM -> "org.telegram.messenger"
        Platform.MESSENGER -> "com.facebook.orca"
    }
