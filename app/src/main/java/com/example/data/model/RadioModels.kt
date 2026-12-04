package com.example.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey

enum class StationCategory(
    val displayLabel: String,
    val shortBadge: String,
) {
    VIETNAM_DOMESTIC("Tiếng Việt", "VN"),
    VIETNAMESE_INTL("Việt Quốc tế", "QT"),
    CHINESE("Tiếng Trung", "中文"),
    ENGLISH("Tiếng Anh", "EN"),
}

enum class SyncStatus {
    VERIFIED,
    UPDATED,
    FALLBACK,
    OFFLINE,
    PENDING,
}

enum class StationFilter(val label: String) {
    FAVORITES("Yêu thích"),
    ALL("Tất cả"),
    VIETNAM_DOMESTIC("Tiếng Việt"),
    VIETNAMESE_INTL("Việt Quốc tế"),
    CHINESE("Tiếng Trung"),
    ENGLISH("Tiếng Anh"),
}

@Entity(tableName = "radio_stations")
data class RadioStationEntity(
    @PrimaryKey val id: String,
    val name: String,
    val broadcaster: String,
    val subtitle: String,
    val category: StationCategory,
    val languageLabel: String,
    val frequencyOrTag: String,
    val officialSourceUrl: String,
    val officialDomain: String,
    val streamUrl: String,
    val fallbackStreamUrl: String,
    val backupUrls: String = "",
    val streamFormat: String,
    val accentHex: Long,
    val isFavorite: Boolean,
    val isCustom: Boolean = false,
    val sortOrder: Int = 0,
    val lastSyncedAt: Long = 0L,
    val syncStatus: SyncStatus = SyncStatus.PENDING,
    val sourceNote: String = "",
    val matchHints: String = "",
)
