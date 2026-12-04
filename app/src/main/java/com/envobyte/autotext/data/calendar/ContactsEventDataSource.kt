package com.envobyte.autotext.data.calendar

import android.content.Context
import android.provider.ContactsContract
import com.envobyte.autotext.domain.gateway.SystemCapabilities
import com.envobyte.autotext.domain.model.DateSource
import com.envobyte.autotext.domain.model.ImportantDate
import com.envobyte.autotext.domain.model.OccasionType
import com.envobyte.autotext.domain.model.PhoneOption
import com.envobyte.autotext.domain.model.buildImportantDateKey
import com.envobyte.autotext.domain.model.normalizeEventPersonKey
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
            val dates = loadEvents(phonesByContactId)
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

    private fun loadEvents(phonesByContactId: Map<Long, List<PhoneOption>>): List<ImportantDate> {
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
                }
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
                )
            }
        }
        return result
    }
}
