package com.fortitude.sendlater.data.calendar

import android.content.Context
import android.provider.ContactsContract
import com.fortitude.sendlater.domain.gateway.SystemCapabilities
import com.fortitude.sendlater.domain.model.DateSource
import com.fortitude.sendlater.domain.model.DetectedRelationship
import com.fortitude.sendlater.domain.model.ImportantDate
import com.fortitude.sendlater.domain.model.OccasionType
import com.fortitude.sendlater.domain.model.PhoneOption
import com.fortitude.sendlater.domain.model.Relationship
import com.fortitude.sendlater.domain.model.RelationshipConfidence
import com.fortitude.sendlater.domain.model.RelationshipSource
import com.fortitude.sendlater.domain.model.buildImportantDateKey
import com.fortitude.sendlater.domain.model.normalizeEventPersonKey
import com.fortitude.sendlater.domain.usecase.RelationshipDetector
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject

data class ContactsScanResult(
    val dates: List<ImportantDate>,
    val uniquePhonesByNormalizedName: Map<String, List<PhoneOption>>,
)

class ContactsEventDataSource @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val capabilities: SystemCapabilities,
) {
    fun load(): ContactsScanResult {
        if (!capabilities.hasContactsPermission()) {
            return ContactsScanResult(emptyList(), emptyMap())
        }
        return try {
            val phonesByContactId = loadPhonesByContactId()
            val uniquePhonesByName = loadUniquePhonesByName()
            val relationsByContactId = loadStructuredRelations()
            val nicknamesByContactId = loadNicknames()
            val dates = loadEvents(phonesByContactId, relationsByContactId, nicknamesByContactId)
            ContactsScanResult(dates = dates, uniquePhonesByNormalizedName = uniquePhonesByName)
        } catch (_: SecurityException) {
            ContactsScanResult(emptyList(), emptyMap())
        }
    }

    private fun loadPhonesByContactId(): Map<Long, List<PhoneOption>> {
        val byContact = linkedMapOf<Long, MutableList<PhoneOption>>()
        val seenNumbers = hashMapOf<Long, MutableSet<String>>()
        val projection = arrayOf(
            ContactsContract.CommonDataKinds.Phone.CONTACT_ID,
            ContactsContract.CommonDataKinds.Phone.NUMBER,
            ContactsContract.CommonDataKinds.Phone.TYPE,
            ContactsContract.CommonDataKinds.Phone.LABEL,
            ContactsContract.CommonDataKinds.Phone.IS_SUPER_PRIMARY,
        )
        context.contentResolver.query(
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            projection,
            null,
            null,
            "${ContactsContract.CommonDataKinds.Phone.IS_SUPER_PRIMARY} DESC",
        )?.use { cursor ->
            val idIdx = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.CONTACT_ID)
            val numIdx = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.NUMBER)
            val typeIdx = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.TYPE)
            val labelIdx = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.LABEL)
            val primaryIdx = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.IS_SUPER_PRIMARY)
            while (cursor.moveToNext()) {
                val contactId = cursor.getLong(idIdx)
                val rawNum = cursor.getString(numIdx)?.trim().orEmpty()
                if (rawNum.isEmpty()) continue
                val normalized = rawNum.filter { it.isDigit() || it == '+' }
                if (normalized.isEmpty()) continue
                val seen = seenNumbers.getOrPut(contactId) { hashSetOf() }
                if (!seen.add(normalized)) continue
                val type = cursor.getInt(typeIdx)
                val customLabel = cursor.getString(labelIdx)
                val typeLabel = ContactsContract.CommonDataKinds.Phone
                    .getTypeLabel(context.resources, type, customLabel)
                    ?.toString()
                val isPrimary = cursor.getInt(primaryIdx) != 0 ||
                    type == ContactsContract.CommonDataKinds.Phone.TYPE_MOBILE
                byContact.getOrPut(contactId) { mutableListOf() }.add(
                    PhoneOption(
                        number = normalized,
                        label = typeLabel,
                        isPrimary = isPrimary,
                    ),
                )
            }
        }
        return byContact.mapValues { (_, list) ->
            list.sortedByDescending { it.isPrimary }
        }
    }

    private fun loadUniquePhonesByName(): Map<String, List<PhoneOption>> {
        val phonesByName = linkedMapOf<String, Pair<Long, MutableList<PhoneOption>>>()
        val ambiguousNames = hashSetOf<String>()
        val seenNumbers = hashMapOf<Long, MutableSet<String>>()
        val projection = arrayOf(
            ContactsContract.CommonDataKinds.Phone.CONTACT_ID,
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY,
            ContactsContract.CommonDataKinds.Phone.NUMBER,
            ContactsContract.CommonDataKinds.Phone.TYPE,
            ContactsContract.CommonDataKinds.Phone.LABEL,
            ContactsContract.CommonDataKinds.Phone.IS_SUPER_PRIMARY,
        )
        context.contentResolver.query(
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            projection,
            null,
            null,
            "${ContactsContract.CommonDataKinds.Phone.IS_SUPER_PRIMARY} DESC",
        )?.use { cursor ->
            val idIdx = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.CONTACT_ID)
            val nameIdx = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY)
            val numIdx = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.NUMBER)
            val typeIdx = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.TYPE)
            val labelIdx = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.LABEL)
            val primaryIdx = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.IS_SUPER_PRIMARY)
            while (cursor.moveToNext()) {
                val contactId = cursor.getLong(idIdx)
                val rawName = cursor.getString(nameIdx).orEmpty()
                val normName = normalizeEventPersonKey(rawName)
                if (normName.isEmpty() || normName in ambiguousNames) continue

                val existing = phonesByName[normName]
                if (existing != null && existing.first != contactId) {
                    phonesByName.remove(normName)
                    ambiguousNames.add(normName)
                    continue
                }
                val rawNum = cursor.getString(numIdx)?.trim().orEmpty()
                val normalized = rawNum.filter { it.isDigit() || it == '+' }
                if (normalized.isEmpty()) continue
                val seen = seenNumbers.getOrPut(contactId) { hashSetOf() }
                if (!seen.add(normalized)) continue

                val type = cursor.getInt(typeIdx)
                val customLabel = cursor.getString(labelIdx)
                val typeLabel = ContactsContract.CommonDataKinds.Phone
                    .getTypeLabel(context.resources, type, customLabel)
                    ?.toString()
                val isPrimary = cursor.getInt(primaryIdx) != 0 ||
                    type == ContactsContract.CommonDataKinds.Phone.TYPE_MOBILE
                val list = existing?.second ?: mutableListOf<PhoneOption>().also {
                    phonesByName[normName] = contactId to it
                }
                list.add(PhoneOption(number = normalized, label = typeLabel, isPrimary = isPrimary))
            }
        }
        return phonesByName.mapValues { (_, pair) -> pair.second.sortedByDescending { it.isPrimary } }
    }

    private fun loadStructuredRelations(): Map<Long, DetectedRelationship> {
        val result = hashMapOf<Long, DetectedRelationship>()
        val projection = arrayOf(
            ContactsContract.Data.CONTACT_ID,
            ContactsContract.CommonDataKinds.Relation.TYPE,
            ContactsContract.CommonDataKinds.Relation.NAME,
            ContactsContract.CommonDataKinds.Relation.LABEL,
        )
        val selection = "${ContactsContract.Data.MIMETYPE} = ?"
        val args = arrayOf(ContactsContract.CommonDataKinds.Relation.CONTENT_ITEM_TYPE)
        context.contentResolver.query(
            ContactsContract.Data.CONTENT_URI,
            projection,
            selection,
            args,
            null,
        )?.use { cursor ->
            val idIdx = cursor.getColumnIndexOrThrow(ContactsContract.Data.CONTACT_ID)
            val typeIdx = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Relation.TYPE)
            val nameIdx = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Relation.NAME)
            val labelIdx = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Relation.LABEL)
            while (cursor.moveToNext()) {
                val contactId = cursor.getLong(idIdx)
                if (contactId in result) continue
                val type = cursor.getInt(typeIdx)
                val customLabel = cursor.getString(labelIdx).orEmpty()
                val relName = cursor.getString(nameIdx).orEmpty()
                val mapped = when (type) {
                    ContactsContract.CommonDataKinds.Relation.TYPE_MOTHER,
                    ContactsContract.CommonDataKinds.Relation.TYPE_FATHER,
                    ContactsContract.CommonDataKinds.Relation.TYPE_PARENT,
                    -> Relationship.PARENT
                    ContactsContract.CommonDataKinds.Relation.TYPE_SPOUSE,
                    ContactsContract.CommonDataKinds.Relation.TYPE_PARTNER,
                    ContactsContract.CommonDataKinds.Relation.TYPE_DOMESTIC_PARTNER,
                    -> Relationship.PARTNER
                    ContactsContract.CommonDataKinds.Relation.TYPE_BROTHER,
                    ContactsContract.CommonDataKinds.Relation.TYPE_SISTER,
                    -> Relationship.SIBLING
                    ContactsContract.CommonDataKinds.Relation.TYPE_CHILD,
                    ContactsContract.CommonDataKinds.Relation.TYPE_RELATIVE,
                    -> Relationship.FAMILY
                    ContactsContract.CommonDataKinds.Relation.TYPE_FRIEND -> Relationship.FRIEND
                    ContactsContract.CommonDataKinds.Relation.TYPE_MANAGER -> Relationship.BOSS
                    ContactsContract.CommonDataKinds.Relation.TYPE_CUSTOM ->
                        RelationshipDetector.detectFromText("$customLabel $relName")?.relationship
                    else -> null
                } ?: RelationshipDetector.detectFromText("$customLabel $relName")?.relationship
                if (mapped != null) {
                    result[contactId] = DetectedRelationship(
                        relationship = mapped,
                        source = RelationshipSource.CONTACTS_RELATION,
                        confidence = RelationshipConfidence.HIGH,
                    )
                }
            }
        }
        return result
    }

    private fun loadNicknames(): Map<Long, String> {
        val result = hashMapOf<Long, String>()
        val projection = arrayOf(
            ContactsContract.Data.CONTACT_ID,
            ContactsContract.CommonDataKinds.Nickname.NAME,
        )
        val selection = "${ContactsContract.Data.MIMETYPE} = ?"
        val args = arrayOf(ContactsContract.CommonDataKinds.Nickname.CONTENT_ITEM_TYPE)
        context.contentResolver.query(
            ContactsContract.Data.CONTENT_URI,
            projection,
            selection,
            args,
            null,
        )?.use { cursor ->
            val idIdx = cursor.getColumnIndexOrThrow(ContactsContract.Data.CONTACT_ID)
            val nickIdx = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Nickname.NAME)
            while (cursor.moveToNext()) {
                val contactId = cursor.getLong(idIdx)
                val nick = cursor.getString(nickIdx)?.trim().orEmpty()
                if (nick.isNotEmpty() && contactId !in result) {
                    result[contactId] = nick
                }
            }
        }
        return result
    }

    private fun loadEvents(
        phonesByContactId: Map<Long, List<PhoneOption>>,
        relationsByContactId: Map<Long, DetectedRelationship>,
        nicknamesByContactId: Map<Long, String>,
    ): List<ImportantDate> {
        val result = mutableListOf<ImportantDate>()
        val projection = arrayOf(
            ContactsContract.Data.CONTACT_ID,
            ContactsContract.Data.DISPLAY_NAME_PRIMARY,
            ContactsContract.CommonDataKinds.Event.START_DATE,
            ContactsContract.CommonDataKinds.Event.TYPE,
            ContactsContract.CommonDataKinds.Event.LABEL,
        )
        val selection = "${ContactsContract.Data.MIMETYPE} = ?"
        val selectionArgs = arrayOf(ContactsContract.CommonDataKinds.Event.CONTENT_ITEM_TYPE)

        context.contentResolver.query(
            ContactsContract.Data.CONTENT_URI,
            projection,
            selection,
            selectionArgs,
            null,
        )?.use { cursor ->
            val idIdx = cursor.getColumnIndexOrThrow(ContactsContract.Data.CONTACT_ID)
            val nameIdx = cursor.getColumnIndexOrThrow(ContactsContract.Data.DISPLAY_NAME_PRIMARY)
            val dateIdx = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Event.START_DATE)
            val typeIdx = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Event.TYPE)
            val labelIdx = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Event.LABEL)

            while (cursor.moveToNext()) {
                val contactId = cursor.getLong(idIdx)
                val rawName = cursor.getString(nameIdx)?.trim().orEmpty()
                val rawDate = cursor.getString(dateIdx)?.trim().orEmpty()
                val parsedDate = ContactDateParser.parse(rawDate) ?: continue
                val type = cursor.getInt(typeIdx)
                val customLabel = cursor.getString(labelIdx)?.trim()

                val occasion = when (type) {
                    ContactsContract.CommonDataKinds.Event.TYPE_BIRTHDAY -> OccasionType.BIRTHDAY
                    ContactsContract.CommonDataKinds.Event.TYPE_ANNIVERSARY -> OccasionType.ANNIVERSARY
                    ContactsContract.CommonDataKinds.Event.TYPE_CUSTOM -> OccasionType.SPECIAL_DATE
                    else -> continue
                }

                val personName = rawName.ifEmpty { customLabel.orEmpty().ifEmpty { "Contact" } }
                val title = when (occasion) {
                    OccasionType.BIRTHDAY -> "$personName's Birthday"
                    OccasionType.ANNIVERSARY -> "$personName's Anniversary"
                    OccasionType.SPECIAL_DATE -> if (!customLabel.isNullOrBlank()) {
                        "$personName · $customLabel"
                    } else {
                        "$personName's Special Date"
                    }
                    OccasionType.HOLIDAY -> personName
                }
                val detected = relationsByContactId[contactId]
                    ?: RelationshipDetector.detectFromContactName(personName, nicknamesByContactId[contactId])
                result += ImportantDate(
                    eventKey = buildImportantDateKey(occasion, personName, parsedDate.month, parsedDate.dayOfMonth),
                    title = title,
                    personName = personName,
                    occasion = occasion,
                    month = parsedDate.month,
                    dayOfMonth = parsedDate.dayOfMonth,
                    originYear = parsedDate.year,
                    source = DateSource.CONTACTS,
                    phoneOptions = phonesByContactId[contactId].orEmpty(),
                    detectedRelationship = detected,
                )
            }
        }
        return result
    }
}
