package app.olauncher.helper

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.ContactsContract
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.telephony.PhoneNumberUtils
import android.telephony.TelephonyManager
import app.olauncher.R
import app.olauncher.data.AppModel
import app.olauncher.data.ContactNumber
import app.olauncher.data.WhatsAppChat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.Collator
import java.util.Locale

const val WHATSAPP_PACKAGE = "com.whatsapp"

// WhatsApp adds a row with this type to every contact that uses WhatsApp; opening it opens the chat
private const val WHATSAPP_CHAT_TYPE = "vnd.android.cursor.item/vnd.com.whatsapp.profile"

// Enough digits to recognise "+41 79 123 45 67" and "079 123 45 67" as the same number
private const val SIGNIFICANT_DIGITS = 9

fun Context.hasContactsPermission(): Boolean =
    checkSelfPermission(Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED

/** All contacts with a phone number, sorted by name. Empty without the contacts permission. */
suspend fun getContacts(context: Context): List<AppModel.Contact> = withContext(Dispatchers.IO) {
    if (!context.hasContactsPermission()) return@withContext emptyList()

    class Entry(val name: String, val lookupKey: String) {
        val numbers = mutableListOf<ContactNumber>()
        val chats = mutableListOf<WhatsAppChat>()
    }

    val entries = LinkedHashMap<Long, Entry>()
    try {
        context.contentResolver.query(
            ContactsContract.Data.CONTENT_URI,
            arrayOf(
                ContactsContract.Data._ID,
                ContactsContract.Data.CONTACT_ID,
                ContactsContract.Data.LOOKUP_KEY,
                ContactsContract.Data.DISPLAY_NAME_PRIMARY,
                ContactsContract.Data.MIMETYPE,
                ContactsContract.Data.DATA1,
                ContactsContract.Data.DATA2,
                ContactsContract.Data.DATA3,
            ),
            "${ContactsContract.Data.MIMETYPE} IN (?, ?)",
            arrayOf(Phone.CONTENT_ITEM_TYPE, WHATSAPP_CHAT_TYPE),
            // The number marked as default comes first
            "${ContactsContract.Data.IS_SUPER_PRIMARY} DESC, ${ContactsContract.Data._ID} ASC",
        )?.use { cursor ->
            while (cursor.moveToNext()) {
                val name = cursor.getString(3)?.trim().orEmpty()
                val value = cursor.getString(5).orEmpty()
                if (name.isEmpty() || value.isEmpty()) continue
                val entry = entries.getOrPut(cursor.getLong(1)) { Entry(name, cursor.getString(2).orEmpty()) }
                if (cursor.getString(4) == WHATSAPP_CHAT_TYPE) {
                    // DATA1 looks like 41791234567@s.whatsapp.net
                    entry.chats.add(WhatsAppChat(cursor.getLong(0), "+" + value.substringBefore('@')))
                } else {
                    val digits = value.significantDigits()
                    if (entry.numbers.any { it.number.significantDigits() == digits }) continue
                    val type = Phone.getTypeLabel(context.resources, cursor.getInt(6), cursor.getString(7))
                    entry.numbers.add(ContactNumber(value, "$type: $value"))
                }
            }
        }
    } catch (e: Exception) {
        e.printStackTrace()
    }

    val collator = Collator.getInstance()
    entries
        .filter { it.value.numbers.isNotEmpty() || it.value.chats.isNotEmpty() }
        .map { (id, entry) ->
            AppModel.Contact(
                appLabel = entry.name,
                contactId = id,
                lookupKey = entry.lookupKey,
                numbers = entry.numbers,
                chats = entry.chats,
                searchKeys = contactSearchKeys(entry.name),
            )
        }
        .sortedWith(compareBy(collator) { it.appLabel })
}

private fun String.significantDigits(): String = filter { it.isDigit() }.takeLast(SIGNIFICANT_DIGITS)

/** Opens the dialer with the number filled in, so a slip of the finger never places a call. */
fun Context.dialNumber(number: String) =
    openContactIntent(Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", number, null)))

fun Context.writeSms(number: String) =
    openContactIntent(Intent(Intent.ACTION_SENDTO, Uri.fromParts("smsto", number, null)))

fun Context.openWhatsAppChat(chat: WhatsAppChat) = openContactIntent(
    Intent(Intent.ACTION_VIEW)
        .setDataAndType(
            Uri.withAppendedPath(ContactsContract.Data.CONTENT_URI, chat.dataId.toString()),
            WHATSAPP_CHAT_TYPE
        )
        .setPackage(WHATSAPP_PACKAGE)
)

/** For contacts that WhatsApp hasn't linked yet; WhatsApp itself says if the number isn't registered. */
fun Context.openWhatsAppChat(number: String) {
    val digits = internationalNumber(number).filter { it.isDigit() }
    openContactIntent(Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/$digits")).setPackage(WHATSAPP_PACKAGE))
}

fun Context.openContact(contact: AppModel.Contact) = openContactIntent(
    Intent(
        Intent.ACTION_VIEW,
        ContactsContract.Contacts.getLookupUri(contact.contactId, contact.lookupKey)
    )
)

private fun Context.internationalNumber(number: String): String {
    if (number.trim().startsWith("+")) return number
    val telephonyManager = getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager
    val country = telephonyManager?.simCountryIso?.takeIf { it.isNotBlank() } ?: Locale.getDefault().country
    return PhoneNumberUtils.formatNumberToE164(number, country.uppercase(Locale.ROOT)) ?: number
}

private fun Context.openContactIntent(intent: Intent) {
    try {
        startActivity(intent)
    } catch (e: Exception) {
        e.printStackTrace()
        showToast(R.string.unable_to_open_app)
    }
}
