package com.fortitude.sendlater.data.contacts

import android.content.Context
import android.provider.ContactsContract
import com.fortitude.sendlater.domain.gateway.SystemCapabilities
import com.fortitude.sendlater.domain.model.DeviceContactCandidate
import com.fortitude.sendlater.domain.repository.DeviceContactsRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject

class DeviceContactsRepositoryImpl @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val capabilities: SystemCapabilities,
) : DeviceContactsRepository {

    override suspend fun fetchDeviceContacts(): List<DeviceContactCandidate> = withContext(Dispatchers.IO) {
        if (!capabilities.hasContactsPermission()) return@withContext emptyList()
        val seen = hashSetOf<Pair<Long, String>>()
        val candidates = mutableListOf<DeviceContactCandidate>()
        val projection = arrayOf(
            ContactsContract.CommonDataKinds.Phone.CONTACT_ID,
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY,
            ContactsContract.CommonDataKinds.Phone.NUMBER,
            ContactsContract.CommonDataKinds.Phone.TYPE,
            ContactsContract.CommonDataKinds.Phone.LABEL,
        )
        try {
            context.contentResolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                projection,
                null,
                null,
                "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY} COLLATE NOCASE ASC",
            )?.use { cursor ->
                val idIdx = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.CONTACT_ID)
                val nameIdx = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY)
                val numIdx = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.NUMBER)
                val typeIdx = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.TYPE)
                val labelIdx = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.LABEL)

                while (cursor.moveToNext()) {
                    val contactId = cursor.getLong(idIdx)
                    val rawNum = cursor.getString(numIdx)?.trim().orEmpty()
                    val normalizedNum = rawNum.filter { it.isDigit() || it == '+' }
                    if (normalizedNum.isEmpty()) continue
                    if (!seen.add(contactId to normalizedNum)) continue

                    val name = cursor.getString(nameIdx)?.trim()?.ifEmpty { normalizedNum } ?: normalizedNum
                    val type = cursor.getInt(typeIdx)
                    val customLabel = cursor.getString(labelIdx)
                    val typeLabel = ContactsContract.CommonDataKinds.Phone
                        .getTypeLabel(context.resources, type, customLabel)
                        ?.toString()
                    candidates += DeviceContactCandidate(
                        contactId = contactId,
                        displayName = name,
                        phoneNumber = normalizedNum,
                        label = typeLabel,
                    )
                }
            }
        } catch (_: SecurityException) {
            return@withContext emptyList()
        }
        candidates.sortedBy { it.displayName.lowercase() }
    }
}
