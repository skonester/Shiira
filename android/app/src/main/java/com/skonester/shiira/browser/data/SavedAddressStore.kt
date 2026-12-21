package com.skonester.shiira.browser.data

import android.content.Context
import java.util.UUID
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

data class SavedAddress(
    val id: String = UUID.randomUUID().toString(),
    val fullName: String,
    val street: String,
    val city: String,
    val state: String = "",
    val postalCode: String = "",
    val phone: String = "",
    val email: String = "",
    val updatedAt: Long = 0L
) {
    val summaryLine: String
        get() = listOf(street, city, state, postalCode)
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .joinToString(", ")
}

/**
 * Local Android Keystore AES-GCM encrypted store for user autofill addresses.
 * Excluded from Android Auto Backup (`shiira_addresses_store.xml`).
 */
class SavedAddressStore(context: Context) {

    private val prefs = context.getSharedPreferences("shiira_addresses_store", Context.MODE_PRIVATE)
    private val _addresses = MutableStateFlow(loadAddresses())
    val addresses: StateFlow<List<SavedAddress>> = _addresses.asStateFlow()

    private fun loadAddresses(): List<SavedAddress> {
        val cipher = prefs.getString(KEY_CIPHER, null) ?: return emptyList()
        val iv = prefs.getString(KEY_IV, null) ?: return emptyList()
        val raw = runCatching { PasswordCrypto.decrypt(cipher, iv) }.getOrNull() ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val fullName = obj.optString("fullName").trim()
                    val street = obj.optString("street").trim()
                    if (fullName.isBlank() && street.isBlank()) continue
                    add(
                        SavedAddress(
                            id = obj.optString("id").ifBlank { UUID.randomUUID().toString() },
                            fullName = fullName,
                            street = street,
                            city = obj.optString("city").trim(),
                            state = obj.optString("state").trim(),
                            postalCode = obj.optString("postalCode").trim(),
                            phone = obj.optString("phone").trim(),
                            email = obj.optString("email").trim(),
                            updatedAt = obj.optLong("updatedAt", 0L)
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun persist(list: List<SavedAddress>) {
        runCatching {
            if (list.isEmpty()) {
                prefs.edit().remove(KEY_CIPHER).remove(KEY_IV).apply()
                return
            }
            val arr = JSONArray()
            list.forEach { a ->
                arr.put(
                    JSONObject().apply {
                        put("id", a.id)
                        put("fullName", a.fullName)
                        put("street", a.street)
                        put("city", a.city)
                        put("state", a.state)
                        put("postalCode", a.postalCode)
                        put("phone", a.phone)
                        put("email", a.email)
                        put("updatedAt", a.updatedAt)
                    }
                )
            }
            val enc = PasswordCrypto.encrypt(arr.toString())
            prefs.edit()
                .putString(KEY_CIPHER, enc.cipherBase64)
                .putString(KEY_IV, enc.ivBase64)
                .apply()
        }
    }

    fun getAddressesSnapshot(): List<SavedAddress> = _addresses.value

    fun saveAddress(address: SavedAddress, preserveUpdatedAt: Boolean = false) {
        val clean = address.copy(
            fullName = address.fullName.trim().take(80),
            street = address.street.trim().take(160),
            city = address.city.trim().take(60),
            state = address.state.trim().take(60),
            postalCode = address.postalCode.trim().take(20),
            phone = address.phone.trim().take(30),
            email = address.email.trim().take(100),
            updatedAt = if (preserveUpdatedAt && address.updatedAt > 0L) address.updatedAt else System.currentTimeMillis()
        )
        val current = _addresses.value
        val updated = if (current.any { it.id == clean.id }) {
            current.map { if (it.id == clean.id) clean else it }
        } else {
            listOf(clean) + current
        }
        _addresses.value = updated
        persist(updated)
    }

    fun upsertFromSync(address: SavedAddress) {
        saveAddress(address, preserveUpdatedAt = true)
    }

    fun deleteAddress(id: String) {
        val updated = _addresses.value.filterNot { it.id == id }
        _addresses.value = updated
        persist(updated)
    }

    companion object {
        private const val KEY_CIPHER = "addresses_cipher"
        private const val KEY_IV = "addresses_iv"

        /** Serializes all PII fields of a [SavedAddress] strictly for device-side E2E encryption. */
        fun encodeForSync(address: SavedAddress): String = JSONObject().apply {
            put("id", address.id)
            put("fullName", address.fullName)
            put("street", address.street)
            put("city", address.city)
            put("state", address.state)
            put("postalCode", address.postalCode)
            put("phone", address.phone)
            put("email", address.email)
        }.toString()

        /** Parses a decrypted JSON payload produced by [encodeForSync]. */
        fun decodeFromSync(json: String, fallbackId: String, updatedAt: Long): SavedAddress? = runCatching {
            val obj = JSONObject(json)
            val fullName = obj.optString("fullName").trim()
            val street = obj.optString("street").trim()
            val phone = obj.optString("phone").trim()
            val email = obj.optString("email").trim()
            if (fullName.isBlank() && street.isBlank() && phone.isBlank() && email.isBlank()) return null
            SavedAddress(
                id = obj.optString("id").trim().ifBlank { fallbackId },
                fullName = fullName.take(80),
                street = street.take(160),
                city = obj.optString("city").trim().take(60),
                state = obj.optString("state").trim().take(60),
                postalCode = obj.optString("postalCode").trim().take(20),
                phone = phone.take(30),
                email = email.take(100),
                updatedAt = updatedAt
            )
        }.getOrNull()

        /**
         * Builds safe, JSON-encoded JavaScript that fills standard HTML address form fields
         * without touching password inputs.
         */
        fun buildAutofillJs(address: SavedAddress): String {
            val payload = JSONObject().apply {
                put("name", address.fullName)
                put("street", address.street)
                put("city", address.city)
                put("state", address.state)
                put("zip", address.postalCode)
                put("tel", address.phone)
                put("email", address.email)
            }.toString()
            return """
                (function() {
                  try {
                    var data = $payload;
                    var filled = 0;
                    function setVal(el, val) {
                      if (!el || !val || el.disabled || el.readOnly) return;
                      var setter = Object.getOwnPropertyDescriptor(window.HTMLInputElement.prototype, 'value');
                      if (setter && setter.set) setter.set.call(el, val);
                      else el.value = val;
                      el.dispatchEvent(new Event('input', { bubbles: true }));
                      el.dispatchEvent(new Event('change', { bubbles: true }));
                      filled++;
                    }
                    var inputs = document.querySelectorAll('input:not([type="password"]):not([type="hidden"]):not([type="submit"]):not([type="button"])');
                    for (var i = 0; i < inputs.length; i++) {
                      var el = inputs[i];
                      var hint = ((el.autocomplete || '') + ' ' + (el.name || '') + ' ' + (el.id || '') + ' ' + (el.placeholder || '')).toLowerCase();
                      if (hint.indexOf('email') >= 0 || el.type === 'email') setVal(el, data.email);
                      else if (hint.indexOf('tel') >= 0 || hint.indexOf('phone') >= 0 || hint.indexOf('mobile') >= 0 || el.type === 'tel') setVal(el, data.tel);
                      else if (hint.indexOf('postal') >= 0 || hint.indexOf('zip') >= 0 || hint.indexOf('pincode') >= 0) setVal(el, data.zip);
                      else if (hint.indexOf('street') >= 0 || hint.indexOf('address') >= 0) setVal(el, data.street);
                      else if (hint.indexOf('city') >= 0 || hint.indexOf('locality') >= 0) setVal(el, data.city);
                      else if (hint.indexOf('state') >= 0 || hint.indexOf('region') >= 0 || hint.indexOf('province') >= 0) setVal(el, data.state);
                      else if (hint.indexOf('name') >= 0 && hint.indexOf('user') < 0) setVal(el, data.name);
                    }
                    return filled;
                  } catch (e) { return 0; }
                })();
            """.trimIndent()
        }
    }
}
