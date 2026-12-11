package com.example.managers

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import android.webkit.WebView
import com.example.database.PasswordDao
import com.example.database.PasswordEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.URI
import java.security.GeneralSecurityException
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

data class EncryptedPayload(
    val ciphertext: String,
    val iv: String
)

data class DecryptedCredential(
    val domain: String,
    val username: String,
    val password: String,
    val dateAdded: Long
)

interface CredentialCrypto {
    fun encrypt(plaintext: String): EncryptedPayload
    fun decrypt(ciphertext: String, iv: String): String?
}

class AndroidKeystoreCrypto(
    private val keyAlias: String = DEFAULT_KEY_ALIAS
) : CredentialCrypto {

    private val keyLock = Any()

    override fun encrypt(plaintext: String): EncryptedPayload {
        val secretKey = getOrCreateSecretKey()
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, secretKey)
        val ivBytes = cipher.iv
        val encryptedBytes = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
        return EncryptedPayload(
            ciphertext = Base64.encodeToString(encryptedBytes, Base64.NO_WRAP),
            iv = Base64.encodeToString(ivBytes, Base64.NO_WRAP)
        )
    }

    override fun decrypt(ciphertext: String, iv: String): String? {
        if (ciphertext.isBlank() || iv.isBlank()) return null
        return try {
            val secretKey = getExistingSecretKey() ?: return null
            val ivBytes = Base64.decode(iv, Base64.NO_WRAP)
            val encryptedBytes = Base64.decode(ciphertext, Base64.NO_WRAP)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            val spec = GCMParameterSpec(GCM_TAG_LENGTH_BITS, ivBytes)
            cipher.init(Cipher.DECRYPT_MODE, secretKey, spec)
            val decryptedBytes = cipher.doFinal(encryptedBytes)
            String(decryptedBytes, Charsets.UTF_8)
        } catch (_: GeneralSecurityException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        }
    }

    private fun getExistingSecretKey(): SecretKey? {
        synchronized(keyLock) {
            val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
            return keyStore.getKey(keyAlias, null) as? SecretKey
        }
    }

    private fun getOrCreateSecretKey(): SecretKey {
        synchronized(keyLock) {
            val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
            val existingKey = keyStore.getKey(keyAlias, null) as? SecretKey
            if (existingKey != null) {
                return existingKey
            }

            val keyGenerator = KeyGenerator.getInstance(
                KeyProperties.KEY_ALGORITHM_AES,
                ANDROID_KEYSTORE
            )
            val spec = KeyGenParameterSpec.Builder(
                keyAlias,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(AES_KEY_SIZE_BITS)
                .setRandomizedEncryptionRequired(true)
                .build()

            keyGenerator.init(spec)
            return keyGenerator.generateKey()
        }
    }

    companion object {
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val DEFAULT_KEY_ALIAS = "FloatMasterPasswordKey"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val AES_KEY_SIZE_BITS = 256
        private const val GCM_TAG_LENGTH_BITS = 128
    }
}

class PasswordManager(
    private val passwordDao: PasswordDao,
    private val coroutineScope: CoroutineScope,
    private val crypto: CredentialCrypto = AndroidKeystoreCrypto()
) {

    fun extractDomain(url: String): String {
        return try {
            val uri = URI(url)
            val host = (uri.host ?: "").lowercase()
            if (host.startsWith("www.")) host.substring(4) else host
        } catch (_: Exception) {
            ""
        }
    }

    fun decryptUsername(entity: PasswordEntity): String? {
        return crypto.decrypt(entity.encryptedUsername, entity.usernameIv)
    }

    suspend fun getDecryptedCredential(domain: String): DecryptedCredential? = withContext(Dispatchers.IO) {
        val normalizedDomain = domain.trim().lowercase()
        if (normalizedDomain.isEmpty()) return@withContext null

        val entity = passwordDao.getPasswordForDomain(normalizedDomain) ?: return@withContext null
        val username = crypto.decrypt(entity.encryptedUsername, entity.usernameIv) ?: return@withContext null
        val password = crypto.decrypt(entity.encryptedPassword, entity.passwordIv) ?: return@withContext null

        DecryptedCredential(
            domain = entity.domain,
            username = username,
            password = password,
            dateAdded = entity.dateAdded
        )
    }

    fun autofill(webView: WebView?, url: String) {
        val domain = extractDomain(url)
        if (domain.isEmpty() || webView == null) return

        coroutineScope.launch {
            val credential = getDecryptedCredential(domain) ?: return@launch
            val safeUsernameJs = JSONObject.quote(credential.username)
            val safePasswordJs = JSONObject.quote(credential.password)

            // Standard autofill script targeting text & password HTML inputs with safely quoted values
            val js = """
                (function() {
                    var passInputs = document.querySelectorAll('input[type="password"]');
                    var textInputs = document.querySelectorAll('input[type="text"], input[type="email"], input[name*="user"], input[name*="email"], input[name*="login"]');
                    
                    if (passInputs.length > 0) {
                        passInputs[0].value = $safePasswordJs;
                        passInputs[0].dispatchEvent(new Event('input', { bubbles: true }));
                        passInputs[0].dispatchEvent(new Event('change', { bubbles: true }));
                        
                        if (textInputs.length > 0) {
                            textInputs[0].value = $safeUsernameJs;
                            textInputs[0].dispatchEvent(new Event('input', { bubbles: true }));
                            textInputs[0].dispatchEvent(new Event('change', { bubbles: true }));
                        }
                    }
                })();
            """.trimIndent()

            withContext(Dispatchers.Main) {
                webView.evaluateJavascript(js, null)
            }
        }
    }

    fun saveCredential(domain: String, username: String, pass: String, onDone: (() -> Unit)? = null) {
        val normalizedDomain = domain.trim().lowercase()
        if (normalizedDomain.isEmpty() || pass.isEmpty()) {
            onDone?.invoke()
            return
        }

        coroutineScope.launch(Dispatchers.IO) {
            saveCredentialSync(normalizedDomain, username, pass)
            withContext(Dispatchers.Main) {
                onDone?.invoke()
            }
        }
    }

    suspend fun saveCredentialSync(domain: String, username: String, pass: String) = withContext(Dispatchers.IO) {
        val normalizedDomain = domain.trim().lowercase()
        if (normalizedDomain.isEmpty() || pass.isEmpty()) return@withContext

        val encryptedUsername = crypto.encrypt(username)
        val encryptedPassword = crypto.encrypt(pass)
        val now = System.currentTimeMillis()

        val updatedRows = passwordDao.updateEncryptedCredential(
            domain = normalizedDomain,
            encryptedUsername = encryptedUsername.ciphertext,
            usernameIv = encryptedUsername.iv,
            encryptedPassword = encryptedPassword.ciphertext,
            passwordIv = encryptedPassword.iv,
            dateAdded = now
        )

        if (updatedRows == 0) {
            passwordDao.insert(
                PasswordEntity(
                    domain = normalizedDomain,
                    encryptedUsername = encryptedUsername.ciphertext,
                    usernameIv = encryptedUsername.iv,
                    encryptedPassword = encryptedPassword.ciphertext,
                    passwordIv = encryptedPassword.iv,
                    dateAdded = now
                )
            )
        }
    }

    fun deleteCredential(domain: String, onDone: (() -> Unit)? = null) {
        val normalizedDomain = domain.trim().lowercase()
        if (normalizedDomain.isEmpty()) {
            onDone?.invoke()
            return
        }

        coroutineScope.launch(Dispatchers.IO) {
            passwordDao.deleteByDomain(normalizedDomain)
            withContext(Dispatchers.Main) {
                onDone?.invoke()
            }
        }
    }
}
