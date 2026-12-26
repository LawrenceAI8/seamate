package app.seamate.data

import android.content.Context
import android.security.keystore.*
import android.util.Base64
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.*
import java.security.KeyStore
import javax.crypto.*
import javax.crypto.spec.GCMParameterSpec
import javax.inject.*

/** The services that work better, or only, with the user's own free key. */
enum class Service { OPEN_WATERS, PELYR, VESSEL_API }

/** Stores the user's API keys encrypted with a key that never leaves the phone's Android Keystore. Values are never logged. */
@Singleton
class KeyVault @Inject constructor(@ApplicationContext context: Context) {
    private val prefs = context.getSharedPreferences("vault", Context.MODE_PRIVATE)
    private val state = MutableStateFlow(Service.entries.filter { prefs.contains(it.name) }.toSet())
    /** The services with a stored key. */
    val stored: StateFlow<Set<Service>> = state

    fun has(s: Service) = s in state.value

    fun save(s: Service, secret: String) {
        val c = Cipher.getInstance(MODE).apply { init(Cipher.ENCRYPT_MODE, master()) }
        prefs.edit().putString(s.name, Base64.encodeToString(c.iv + c.doFinal(secret.toByteArray()), Base64.NO_WRAP)).apply()
        state.update { it + s }
    }

    /** Null when no key is stored or it can no longer be decrypted, for example after restoring to another phone. */
    fun read(s: Service): String? = try {
        prefs.getString(s.name, null)?.let { Base64.decode(it, Base64.NO_WRAP) }?.let { b ->
            Cipher.getInstance(MODE).apply { init(Cipher.DECRYPT_MODE, master(), GCMParameterSpec(128, b, 0, 12)) }.doFinal(b, 12, b.size - 12).decodeToString()
        }
    } catch (e: Exception) { null }

    fun clear(s: Service) { prefs.edit().remove(s.name).apply(); state.update { it - s } }

    private fun master(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").apply {
            init(KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build())
        }.generateKey()
    }

    private companion object { const val ALIAS = "seamate-keys"; const val MODE = "AES/GCM/NoPadding" }
}
