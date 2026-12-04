package com.music.bitchord.auth

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.music.bitchord.data.DebugLog as Log

/**
 * Encrypted preferences that repair themselves when their keyset stops
 * matching the device's Keystore.
 *
 * An [EncryptedSharedPreferences] file carries its Tink keyset wrapped by a
 * Keystore key, and the Keystore key never leaves the device. Anything that
 * restores the file without the key (auto-backup, a device transfer) leaves a
 * keyset nothing can unwrap: every open fails with keymint's
 * `VERIFICATION_FAILED`, measured on-device on every launch, and the old
 * fallback then kept credentials in plain prefs forever. The file's contents
 * are unreadable either way, so it is deleted and recreated, and whatever the
 * plain fallback collected meanwhile is moved back in.
 *
 * A Keystore that cannot be used at all degrades to an ephemeral in-memory
 * store for the process rather than silently writing raw credentials to
 * cleartext `*_plain` files on disk.
 */
internal object EncryptedPrefs {

    private const val TAG = "BitChord"

    /** Tink's own entry inside the prefs file; its presence is what makes a failed open a stale keyset. */
    private const val KEYSET_ENTRY = "__androidx_security_crypto_encrypted_prefs_key_keyset__"

    /** One store per file per process; every failed open was a Keystore round trip. */
    private val opened = HashMap<String, SharedPreferences>()

    @Synchronized
    fun open(context: Context, name: String, plainName: String): SharedPreferences =
        opened.getOrPut(name) { resolve(context.applicationContext, name, plainName) }

    /**
     * Encrypted-only store for secrets that must never have a plaintext or
     * unencrypted fallback. Returns null when the Keystore/keyset cannot be
     * initialized so callers fail closed instead of persisting secrets in plain prefs.
     */
    fun openSecure(context: Context, name: String): SharedPreferences? {
        val appContext = context.applicationContext
        return try {
            create(appContext, name)
        } catch (e: Throwable) {
            val staleKeyset = isUnverifiable(e) &&
                appContext.getSharedPreferences(name, Context.MODE_PRIVATE).contains(KEYSET_ENTRY)
            if (staleKeyset) {
                Log.w(TAG, "$name's keyset is stale (${describe(e)}); recreating secure store")
                appContext.deleteSharedPreferences(name)
                runCatching { create(appContext, name) }.getOrNull()
            } else {
                Log.w(TAG, "EncryptedSharedPreferences unavailable for $name: ${describe(e)}")
                null
            }
        }
    }

    fun isEncrypted(prefs: SharedPreferences): Boolean = prefs !is EphemeralSharedPreferences

    private fun resolve(context: Context, name: String, plainName: String): SharedPreferences {
        val encrypted = try {
            create(context, name)
        } catch (e: Throwable) {
            val staleKeyset = isUnverifiable(e) &&
                context.getSharedPreferences(name, Context.MODE_PRIVATE).contains(KEYSET_ENTRY)
            if (!staleKeyset) {
                Log.w(TAG, "EncryptedSharedPreferences unavailable for $name; retrying without deleting: ${describe(e)}")
                try {
                    create(context, name)
                } catch (retry: Throwable) {
                    Log.e(TAG, "EncryptedSharedPreferences unavailable for $name; using ephemeral in-memory store (no plaintext disk fallback): ${describe(retry)}")
                    return EphemeralSharedPreferences()
                }
            } else {
                Log.w(TAG, "$name's keyset no longer matches this device's Keystore (${describe(e)}); recreating it")
                context.deleteSharedPreferences(name)
                try {
                    create(context, name)
                } catch (retry: Throwable) {
                    Log.e(TAG, "$name could not be recreated; using ephemeral in-memory store (no plaintext disk fallback): ${describe(retry)}")
                    return EphemeralSharedPreferences()
                }
            }
        }
        moveIn(context, plainName, encrypted, name)
        return encrypted
    }

    private fun create(context: Context, name: String): SharedPreferences =
        EncryptedSharedPreferences.create(
            context,
            name,
            MasterKey.Builder(context).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build(),
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
        )

    /**
     * Moves what an earlier fallback wrote into the encrypted store, then
     * deletes the plain file.
     *
     * Plain values win over encrypted ones: while the fallback was in use it
     * was the only store being written. The plain file is deleted only after
     * every value reads back from the encrypted store, so a failure part-way
     * leaves it as the source of truth and the next launch tries again.
     */
    private fun moveIn(context: Context, plainName: String, encrypted: SharedPreferences, name: String) {
        val entries = context.getSharedPreferences(plainName, Context.MODE_PRIVATE).all
        if (entries.isEmpty()) return
        val edit = encrypted.edit()
        for ((key, value) in entries) {
            when (value) {
                is String -> edit.putString(key, value)
                is Boolean -> edit.putBoolean(key, value)
                is Int -> edit.putInt(key, value)
                is Long -> edit.putLong(key, value)
                is Float -> edit.putFloat(key, value)
                is Set<*> -> edit.putStringSet(key, value.filterIsInstance<String>().toSet())
            }
        }
        if (!edit.commit()) {
            Log.w(TAG, "could not write $plainName into $name; keeping the plain copy")
            return
        }
        val stored = encrypted.all
        val unmatched = entries.keys.filter { stored[it] != entries[it] }
        if (unmatched.isNotEmpty()) {
            Log.w(TAG, "${unmatched.size} of ${entries.size} entries from $plainName did not read back; keeping the plain copy")
            return
        }
        context.deleteSharedPreferences(plainName)
        Log.d(TAG, "moved ${entries.size} entries from $plainName into $name")
    }

    /**
     * Whether [e] says the stored keyset failed verification, which no retry
     * can change, as opposed to a Keystore that is merely unavailable.
     */
    private fun isUnverifiable(e: Throwable): Boolean = causes(e).any {
        it is javax.crypto.AEADBadTagException ||
            it is javax.crypto.BadPaddingException ||
            it.javaClass.name.endsWith("InvalidProtocolBufferException") ||
            // android.security.KeyStoreException is API 33+; matched by name so older devices never load it.
            (it.javaClass.name == "android.security.KeyStoreException" &&
                it.message.orEmpty().contains("VERIFICATION_FAILED", ignoreCase = true))
    }

    private fun describe(e: Throwable): String =
        causes(e).joinToString(" <- ") { "${it.javaClass.name}: ${it.message}" }

    private fun causes(e: Throwable): List<Throwable> =
        generateSequence(e) { it.cause?.takeIf { cause -> cause !== it } }.take(8).toList()

    /**
     * In-memory fallback used only when Keystore is completely unusable.
     * Prevents silently persisting raw credentials to cleartext `*_plain` files.
     */
    private class EphemeralSharedPreferences : SharedPreferences {
        private val lock = Any()
        private val data = HashMap<String, Any?>()
        private val listeners = HashSet<SharedPreferences.OnSharedPreferenceChangeListener>()

        override fun getAll(): MutableMap<String, *> = synchronized(lock) {
            HashMap(data)
        }

        override fun getString(key: String?, defValue: String?): String? = synchronized(lock) {
            (data[key] as? String) ?: defValue
        }

        @Suppress("UNCHECKED_CAST")
        override fun getStringSet(key: String?, defValues: MutableSet<String>?): MutableSet<String>? =
            synchronized(lock) {
                (data[key] as? Set<String>)?.toMutableSet() ?: defValues
            }

        override fun getInt(key: String?, defValue: Int): Int = synchronized(lock) {
            (data[key] as? Int) ?: defValue
        }

        override fun getLong(key: String?, defValue: Long): Long = synchronized(lock) {
            (data[key] as? Long) ?: defValue
        }

        override fun getFloat(key: String?, defValue: Float): Float = synchronized(lock) {
            (data[key] as? Float) ?: defValue
        }

        override fun getBoolean(key: String?, defValue: Boolean): Boolean = synchronized(lock) {
            (data[key] as? Boolean) ?: defValue
        }

        override fun contains(key: String?): Boolean = synchronized(lock) {
            data.containsKey(key)
        }

        override fun edit(): SharedPreferences.Editor = EphemeralEditor()

        override fun registerOnSharedPreferenceChangeListener(
            listener: SharedPreferences.OnSharedPreferenceChangeListener?,
        ) {
            if (listener == null) return
            synchronized(lock) { listeners.add(listener) }
        }

        override fun unregisterOnSharedPreferenceChangeListener(
            listener: SharedPreferences.OnSharedPreferenceChangeListener?,
        ) {
            if (listener == null) return
            synchronized(lock) { listeners.remove(listener) }
        }

        private inner class EphemeralEditor : SharedPreferences.Editor {
            private val pending = HashMap<String, Any?>()
            private var clearAll = false

            override fun putString(key: String?, value: String?): SharedPreferences.Editor = apply {
                if (key != null) pending[key] = value
            }

            override fun putStringSet(key: String?, values: MutableSet<String>?): SharedPreferences.Editor = apply {
                if (key != null) pending[key] = values?.toSet()
            }

            override fun putInt(key: String?, value: Int): SharedPreferences.Editor = apply {
                if (key != null) pending[key] = value
            }

            override fun putLong(key: String?, value: Long): SharedPreferences.Editor = apply {
                if (key != null) pending[key] = value
            }

            override fun putFloat(key: String?, value: Float): SharedPreferences.Editor = apply {
                if (key != null) pending[key] = value
            }

            override fun putBoolean(key: String?, value: Boolean): SharedPreferences.Editor = apply {
                if (key != null) pending[key] = value
            }

            override fun remove(key: String?): SharedPreferences.Editor = apply {
                if (key != null) pending[key] = null
            }

            override fun clear(): SharedPreferences.Editor = apply {
                clearAll = true
            }

            override fun commit(): Boolean {
                val changedKeys = ArrayList<String>()
                val snapshotListeners: List<SharedPreferences.OnSharedPreferenceChangeListener>
                synchronized(lock) {
                    if (clearAll) {
                        changedKeys.addAll(data.keys)
                        data.clear()
                    }
                    for ((k, v) in pending) {
                        if (v == null) {
                            if (data.remove(k) != null || k !in changedKeys) changedKeys.add(k)
                        } else {
                            if (data[k] != v) changedKeys.add(k)
                            data[k] = v
                        }
                    }
                    snapshotListeners = listeners.toList()
                }
                for (key in changedKeys.distinct()) {
                    for (listener in snapshotListeners) {
                        listener.onSharedPreferenceChanged(this@EphemeralSharedPreferences, key)
                    }
                }
                return true
            }

            override fun apply() {
                commit()
            }
        }
    }
}
