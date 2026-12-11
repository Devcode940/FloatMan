package com.example

import com.example.database.PasswordDao
import com.example.database.PasswordEntity
import com.example.managers.CredentialCrypto
import com.example.managers.EncryptedPayload
import com.example.managers.PasswordManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import java.security.GeneralSecurityException
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

class PasswordManagerTest {

    private lateinit var passwordDao: FakePasswordDao
    private lateinit var passwordManager: PasswordManager

    @Before
    fun setup() {
        passwordDao = FakePasswordDao()
        passwordManager = PasswordManager(
            passwordDao = passwordDao,
            coroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined),
            crypto = AesGcmTestCrypto()
        )
    }

    @Test
    fun saveCredential_encryptsFieldsInDao_andDecryptsAccurately() = runBlocking {
        val domain = "Example.COM"
        val normalized = "example.com"
        val username = "alice@example.com"
        val secret = "S3cur3P@ss!#'\"\\"

        passwordManager.saveCredentialSync(domain, username, secret)

        val stored = passwordDao.getPasswordForDomain(normalized)
        assertNotNull(stored)
        stored!!

        // Verify plaintext is never stored in DAO
        assertNotEquals(username, stored.encryptedUsername)
        assertNotEquals(secret, stored.encryptedPassword)
        assertNotEquals(stored.usernameIv, stored.passwordIv)

        // Verify decryption restores exact username & password
        val decrypted = passwordManager.getDecryptedCredential(domain)
        assertNotNull(decrypted)
        assertEquals(normalized, decrypted!!.domain)
        assertEquals(username, decrypted.username)
        assertEquals(secret, decrypted.password)
        assertEquals(username, passwordManager.decryptUsername(stored))
    }

    @Test
    fun updateCredential_usesUpdateEncryptedCredentialWithFreshIv() = runBlocking {
        val domain = "bank.example.org"
        passwordManager.saveCredentialSync(domain, "user1", "firstPass")
        val firstStored = passwordDao.getPasswordForDomain(domain)!!

        passwordManager.saveCredentialSync(domain, "user2", "secondPass")
        val updatedStored = passwordDao.getPasswordForDomain(domain)!!

        assertNotEquals(firstStored.passwordIv, updatedStored.passwordIv)
        assertNotEquals(firstStored.encryptedPassword, updatedStored.encryptedPassword)

        val decrypted = passwordManager.getDecryptedCredential(domain)
        assertNotNull(decrypted)
        assertEquals("user2", decrypted!!.username)
        assertEquals("secondPass", decrypted.password)
        assertEquals(1, passwordDao.getAllPasswords().first().size)
    }

    @Test
    fun tamperedCiphertext_returnsNullSafely() = runBlocking {
        val domain = "tamper.test"
        passwordManager.saveCredentialSync(domain, "bob", "mySecret")
        val stored = passwordDao.getPasswordForDomain(domain)!!

        // Tamper with ciphertext
        passwordDao.updateEncryptedCredential(
            domain = domain,
            encryptedUsername = stored.encryptedUsername,
            usernameIv = stored.usernameIv,
            encryptedPassword = "AAAA" + stored.encryptedPassword.drop(4),
            passwordIv = stored.passwordIv
        )

        val decrypted = passwordManager.getDecryptedCredential(domain)
        assertNull(decrypted)
    }

    @Test
    fun deleteByDomain_removesStoredCredential() = runBlocking {
        passwordManager.saveCredentialSync("delete.me", "user", "pass123")
        assertNotNull(passwordDao.getPasswordForDomain("delete.me"))

        passwordDao.deleteByDomain("delete.me")
        assertNull(passwordDao.getPasswordForDomain("delete.me"))
    }

    @Test
    fun extractDomain_normalizesWwwAndCase() {
        assertEquals("github.com", passwordManager.extractDomain("https://www.GitHub.com/login"))
        assertEquals("accounts.google.com", passwordManager.extractDomain("https://accounts.google.com/signin"))
        assertEquals("", passwordManager.extractDomain("not a valid uri"))
    }

    private class FakePasswordDao : PasswordDao {
        private val items = MutableStateFlow<Map<String, PasswordEntity>>(emptyMap())

        override fun getAllPasswords(): Flow<List<PasswordEntity>> =
            items.map { map -> map.values.sortedByDescending { it.dateAdded } }

        override suspend fun getAllPasswordsList(): List<PasswordEntity> =
            items.value.values.sortedByDescending { it.dateAdded }

        override suspend fun getPasswordForDomain(domain: String): PasswordEntity? =
            items.value[domain]

        override suspend fun insert(password: PasswordEntity) {
            items.value = items.value + (password.domain to password)
        }

        override suspend fun updateEncryptedCredential(
            domain: String,
            encryptedUsername: String,
            usernameIv: String,
            encryptedPassword: String,
            passwordIv: String,
            dateAdded: Long
        ): Int {
            val existing = items.value[domain] ?: return 0
            val updated = existing.copy(
                encryptedUsername = encryptedUsername,
                usernameIv = usernameIv,
                encryptedPassword = encryptedPassword,
                passwordIv = passwordIv,
                dateAdded = dateAdded
            )
            items.value = items.value + (domain to updated)
            return 1
        }

        override suspend fun delete(password: PasswordEntity) {
            items.value = items.value - password.domain
        }

        override suspend fun deleteByDomain(domain: String) {
            items.value = items.value - domain
        }

        override suspend fun deleteAll() {
            items.value = emptyMap()
        }
    }

    private class AesGcmTestCrypto : CredentialCrypto {
        private val secretKey: SecretKey = KeyGenerator.getInstance("AES").apply {
            init(256)
        }.generateKey()
        private val random = SecureRandom()

        override fun encrypt(plaintext: String): EncryptedPayload {
            val iv = ByteArray(12).also { random.nextBytes(it) }
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, secretKey, GCMParameterSpec(128, iv))
            val encrypted = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
            return EncryptedPayload(
                ciphertext = Base64.getEncoder().encodeToString(encrypted),
                iv = Base64.getEncoder().encodeToString(iv)
            )
        }

        override fun decrypt(ciphertext: String, iv: String): String? {
            return try {
                val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                val spec = GCMParameterSpec(128, Base64.getDecoder().decode(iv))
                cipher.init(Cipher.DECRYPT_MODE, secretKey, spec)
                val plain = cipher.doFinal(Base64.getDecoder().decode(ciphertext))
                String(plain, Charsets.UTF_8)
            } catch (_: GeneralSecurityException) {
                null
            } catch (_: IllegalArgumentException) {
                null
            }
        }
    }
}
