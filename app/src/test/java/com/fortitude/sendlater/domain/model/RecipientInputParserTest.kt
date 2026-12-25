package com.fortitude.sendlater.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RecipientInputParserTest {

    @Test
    fun `parses WhatsApp URLs`() {
        val waMe = RecipientInputParser.parseUrl("https://wa.me/8801712345678")
        assertNotNull(waMe)
        assertEquals("+8801712345678", waMe!!.address)
        assertEquals(Platform.WHATSAPP, waMe.inferredPlatform)
        assertTrue(waMe.isPhoneNumber)
        assertTrue(waMe.fromLink)

        val apiWa = RecipientInputParser.parseUrl("api.whatsapp.com/send?phone=15551234567&text=Hello")
        assertNotNull(apiWa)
        assertEquals("+15551234567", apiWa!!.address)
        assertEquals(Platform.WHATSAPP, apiWa.inferredPlatform)
        assertTrue(apiWa.isPhoneNumber)
    }

    @Test
    fun `parses Telegram URLs and rejects reserved paths`() {
        val tgUser = RecipientInputParser.parseUrl("https://t.me/alice_dev")
        assertNotNull(tgUser)
        assertEquals("@alice_dev", tgUser!!.address)
        assertEquals(Platform.TELEGRAM, tgUser.inferredPlatform)
        assertFalse(tgUser.isPhoneNumber)

        val tgMe = RecipientInputParser.parseUrl("telegram.me/bob_99?start=1")
        assertNotNull(tgMe)
        assertEquals("@bob_99", tgMe!!.address)
        assertEquals(Platform.TELEGRAM, tgMe.inferredPlatform)

        val tgPhone = RecipientInputParser.parseUrl("https://t.me/+8801712345678")
        assertNotNull(tgPhone)
        assertEquals("+8801712345678", tgPhone!!.address)
        assertEquals(Platform.TELEGRAM, tgPhone.inferredPlatform)
        assertTrue(tgPhone.isPhoneNumber)

        assertNull(RecipientInputParser.parseUrl("https://t.me/joinchat"))
        assertNull(RecipientInputParser.parseUrl("https://t.me/share"))
        assertNull(RecipientInputParser.parseUrl("https://t.me/alice_dev/123"))
    }

    @Test
    fun `parses Messenger and Facebook URLs and rejects reserved paths`() {
        val mMe = RecipientInputParser.parseUrl("https://m.me/john.doe")
        assertNotNull(mMe)
        assertEquals("john.doe", mMe!!.address)
        assertEquals(Platform.MESSENGER, mMe.inferredPlatform)
        assertFalse(mMe.isPhoneNumber)

        val messagesT = RecipientInputParser.parseUrl("https://www.facebook.com/messages/t/100012345678901")
        assertNotNull(messagesT)
        assertEquals("100012345678901", messagesT!!.address)
        assertEquals(Platform.MESSENGER, messagesT.inferredPlatform)

        val messengerCom = RecipientInputParser.parseUrl("https://messenger.com/t/sara.smith")
        assertNotNull(messengerCom)
        assertEquals("sara.smith", messengerCom!!.address)
        assertEquals(Platform.MESSENGER, messengerCom.inferredPlatform)

        val profilePhp = RecipientInputParser.parseUrl("https://m.facebook.com/profile.php?id=100099988877766&ref=share")
        assertNotNull(profilePhp)
        assertEquals("100099988877766", profilePhp!!.address)
        assertEquals(Platform.MESSENGER, profilePhp.inferredPlatform)

        val profileSlug = RecipientInputParser.parseUrl("https://facebook.com/mark.zuckerberg/")
        assertNotNull(profileSlug)
        assertEquals("mark.zuckerberg", profileSlug!!.address)
        assertEquals(Platform.MESSENGER, profileSlug.inferredPlatform)

        assertNull(RecipientInputParser.parseUrl("https://facebook.com/groups"))
        assertNull(RecipientInputParser.parseUrl("https://facebook.com/sharer.php?u=https://example.com"))
        assertNull(RecipientInputParser.parseUrl("https://facebook.com/events"))
    }

    @Test
    fun `parseQuickSearch handles links, phone numbers, @handles, and defers bare text`() {
        assertEquals("+8801712345678", RecipientInputParser.parseQuickSearch("wa.me/8801712345678")?.address)
        assertEquals(Platform.WHATSAPP, RecipientInputParser.parseQuickSearch("wa.me/8801712345678")?.inferredPlatform)

        val phone = RecipientInputParser.parseQuickSearch("+15559876543")
        assertNotNull(phone)
        assertTrue(phone!!.isPhoneNumber)
        assertNull(phone.inferredPlatform)

        val tg = RecipientInputParser.parseQuickSearch("@alice_dev")
        assertNotNull(tg)
        assertEquals(Platform.TELEGRAM, tg!!.inferredPlatform)
        assertFalse(tg.isPhoneNumber)

        assertNull(RecipientInputParser.parseQuickSearch("alice.fb"))
        assertNull(RecipientInputParser.parseQuickSearch("not valid with spaces"))
    }

    @Test
    fun `parseForPlatform validates and normalizes per platform`() {
        val waBiz = RecipientInputParser.parseForPlatform("https://wa.me/15551234567", Platform.WHATSAPP_BUSINESS)
        assertNotNull(waBiz)
        assertEquals("+15551234567", waBiz!!.address)
        assertEquals(Platform.WHATSAPP_BUSINESS, waBiz.inferredPlatform)

        assertNull(RecipientInputParser.parseForPlatform("@alice", Platform.WHATSAPP))
        assertNull(RecipientInputParser.parseForPlatform("https://m.me/john.doe", Platform.WHATSAPP))

        val tgBare = RecipientInputParser.parseForPlatform("alice_dev", Platform.TELEGRAM)
        assertNotNull(tgBare)
        assertEquals("@alice_dev", tgBare!!.address)

        val msStripped = RecipientInputParser.parseForPlatform("@john.doe", Platform.MESSENGER)
        assertNotNull(msStripped)
        assertEquals("john.doe", msStripped!!.address)
    }
}
