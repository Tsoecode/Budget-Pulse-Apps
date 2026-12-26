package com.arb.listener.data

import com.arb.listener.extractor.NotificationFilter
import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Log mentah notifikasi bank yang berhasil ditangkap oleh ListenerARB.
 * Parser pemasukan/pengeluaran milik aplikasi host dapat membaca data dari callback
 * atau mengobservasi tabel ini via CapturedLogDao.
 */
@Entity(
    tableName = "captured_notification_logs",
    indices = [
        Index(value = ["dedup_hash"]),
        Index(value = ["package_name"]),
        Index(value = ["post_time"])
    ]
)
data class CapturedLogEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    @ColumnInfo(name = "package_name")
    val packageName: String,
    @ColumnInfo(name = "app_label")
    val appLabel: String,
    @ColumnInfo(name = "title")
    val title: String,
    @ColumnInfo(name = "body")
    val body: String,
    @ColumnInfo(name = "post_time")
    val postTime: Long,
    @ColumnInfo(name = "captured_at")
    val capturedAt: Long = System.currentTimeMillis(),
    @ColumnInfo(name = "dedup_hash")
    val dedupHash: String,
    @ColumnInfo(name = "processed_by_host")
    val processedByHost: Boolean = false
) {
    companion object {
        fun create(packageName: String, appLabel: String, title: String, body: String, postTime: Long, capturedAt: Long): CapturedLogEntity =
            CapturedLogEntity(
                packageName = packageName,
                appLabel = appLabel,
                title = title,
                body = body,
                postTime = postTime,
                capturedAt = capturedAt,
                dedupHash = NotificationFilter.computeDedupHash(packageName, title, body)
            )
    }
}
