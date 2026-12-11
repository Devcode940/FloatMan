package com.example.database

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "bookmarks")
data class BookmarkEntity(
    @PrimaryKey val url: String,
    val title: String,
    val favicon: String? = null,
    val dateAdded: Long = System.currentTimeMillis()
)

@Entity(tableName = "passwords")
data class PasswordEntity(
    @PrimaryKey val domain: String,
    @ColumnInfo(name = "encrypted_username") val encryptedUsername: String,
    @ColumnInfo(name = "username_iv") val usernameIv: String,
    @ColumnInfo(name = "encrypted_password") val encryptedPassword: String,
    @ColumnInfo(name = "password_iv") val passwordIv: String,
    @ColumnInfo(name = "date_added") val dateAdded: Long = System.currentTimeMillis()
)

@Entity(tableName = "history")
data class HistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val url: String,
    val title: String,
    val visitTime: Long = System.currentTimeMillis()
)

@Entity(tableName = "tabs")
data class TabEntity(
    @PrimaryKey val id: String,
    val url: String,
    val title: String,
    val isIncognito: Boolean,
    val lastAccessed: Long = System.currentTimeMillis(),
    val scrollX: Int = 0,
    val scrollY: Int = 0
)

@Entity(tableName = "notes")
data class NoteEntity(
    @PrimaryKey val id: String = java.util.UUID.randomUUID().toString(),
    val title: String,
    @ColumnInfo(name = "rich_content_json") val richContentJson: String,
    @ColumnInfo(name = "plain_preview") val plainPreview: String,
    @ColumnInfo(name = "updated_at") val updatedAt: Long = System.currentTimeMillis()
)
