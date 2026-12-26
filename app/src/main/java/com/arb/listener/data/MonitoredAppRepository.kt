package com.arb.listener.data

import kotlinx.coroutines.flow.Flow

class MonitoredAppRepository(
    private val dao: MonitoredAppDao
) {
    fun observeAll(): Flow<List<MonitoredAppEntity>> = dao.observeAll()

    fun observeEnabled(): Flow<List<MonitoredAppEntity>> = dao.observeEnabled()

    suspend fun getByPackage(packageName: String): MonitoredAppEntity? =
        dao.getByPackage(packageName)

    suspend fun isPackageMonitored(packageName: String): Boolean =
        dao.getByPackage(packageName)?.enabled == true

    suspend fun setMonitored(packageName: String, appLabel: String, enabled: Boolean) {
        dao.upsert(
            MonitoredAppEntity(
                packageName = packageName.trim(),
                appLabel = appLabel.trim().ifBlank { packageName.trim() },
                enabled = enabled,
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun remove(packageName: String) {
        dao.deleteByPackage(packageName)
    }
}
