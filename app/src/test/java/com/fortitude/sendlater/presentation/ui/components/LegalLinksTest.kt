package com.fortitude.sendlater.presentation.ui.components

import org.junit.Assert.assertTrue
import org.junit.Test

class LegalLinksTest {

    @Test
    fun `legal URLs point to HTTPS GitHub Pages legal documents`() {
        val base = "https://karimthecoder.github.io/Text-Clock/"
        assertTrue(LegalLinks.PRIVACY_POLICY_URL.startsWith(base))
        assertTrue(LegalLinks.PRIVACY_POLICY_URL.endsWith("privacy-policy.html"))
        assertTrue(LegalLinks.TERMS_OF_SERVICE_URL.startsWith(base))
        assertTrue(LegalLinks.TERMS_OF_SERVICE_URL.endsWith("terms-of-service.html"))
    }
}
