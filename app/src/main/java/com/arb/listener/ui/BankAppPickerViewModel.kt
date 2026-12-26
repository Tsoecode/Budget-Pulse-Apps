package com.arb.listener.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.arb.listener.ListenerArb
import com.arb.listener.data.InstalledAppInfo
import com.arb.listener.data.InstalledAppsRepository
import com.arb.listener.data.MonitoredAppRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class BankAppPickerFilter {
    ALL,
    SELECTED
}

data class BankAppPickerItem(
    val packageName: String,
    val appLabel: String,
    val isSelected: Boolean,
    val isInstalled: Boolean
)

data class BankAppPickerUiState(
    val isLoading: Boolean = true,
    val searchQuery: String = "",
    val filter: BankAppPickerFilter = BankAppPickerFilter.ALL,
    val items: List<BankAppPickerItem> = emptyList(),
    val selectedCount: Int = 0
)

/**
 * ViewModel siap pakai untuk layar pemilihan aplikasi bank yang dipantau ListenerARB.
 * Jika aplikasi host menggunakan XML/RecyclerView, Anda tetap bisa memakai ViewModel ini
 * dan mengobservasi [uiState] menggunakan lifecycleScope.
 */
class BankAppPickerViewModel(
    private val installedAppsRepository: InstalledAppsRepository = ListenerArb.installedAppsRepository,
    private val monitoredAppRepository: MonitoredAppRepository = ListenerArb.monitoredAppRepository
) : ViewModel() {

    private val installedApps = MutableStateFlow<List<InstalledAppInfo>>(emptyList())
    private val isLoading = MutableStateFlow(true)
    private val searchQuery = MutableStateFlow("")
    private val filter = MutableStateFlow(BankAppPickerFilter.ALL)

    val uiState: StateFlow<BankAppPickerUiState> = combine(
        installedApps,
        monitoredAppRepository.observeAll(),
        searchQuery,
        filter,
        isLoading
    ) { installed, monitoredList, query, activeFilter, loading ->
        val monitoredMap = monitoredList.associateBy { it.packageName }
        val merged = LinkedHashMap<String, BankAppPickerItem>()

        for (app in installed) {
            val saved = monitoredMap[app.packageName]
            merged[app.packageName] = BankAppPickerItem(
                packageName = app.packageName,
                appLabel = app.appLabel,
                isSelected = saved?.enabled == true,
                isInstalled = true
            )
        }

        // Tetap tampilkan aplikasi yang sebelumnya dipilih meski sedang tersembunyi/uninstalled
        for (saved in monitoredList) {
            if (!merged.containsKey(saved.packageName) && saved.enabled) {
                merged[saved.packageName] = BankAppPickerItem(
                    packageName = saved.packageName,
                    appLabel = saved.appLabel,
                    isSelected = true,
                    isInstalled = false
                )
            }
        }

        val trimmedQuery = query.trim().lowercase()
        val allItems = merged.values.sortedWith(
            compareByDescending<BankAppPickerItem> { it.isSelected }
                .thenBy { it.appLabel.lowercase() }
        )

        val filteredItems = allItems.filter { item ->
            val matchesFilter = when (activeFilter) {
                BankAppPickerFilter.ALL -> true
                BankAppPickerFilter.SELECTED -> item.isSelected
            }
            val matchesQuery = trimmedQuery.isBlank() ||
                item.appLabel.lowercase().contains(trimmedQuery) ||
                item.packageName.lowercase().contains(trimmedQuery)
            matchesFilter && matchesQuery
        }

        BankAppPickerUiState(
            isLoading = loading,
            searchQuery = query,
            filter = activeFilter,
            items = filteredItems,
            selectedCount = allItems.count { it.isSelected }
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = BankAppPickerUiState()
    )

    init {
        refreshInstalledApps()
    }

    fun refreshInstalledApps() {
        viewModelScope.launch {
            isLoading.value = true
            installedApps.value = installedAppsRepository.getLaunchableApps()
            isLoading.value = false
        }
    }

    fun onSearchQueryChange(newQuery: String) {
        searchQuery.value = newQuery
    }

    fun onFilterChange(newFilter: BankAppPickerFilter) {
        filter.value = newFilter
    }

    fun onToggleApp(item: BankAppPickerItem, enabled: Boolean) {
        viewModelScope.launch {
            monitoredAppRepository.setMonitored(
                packageName = item.packageName,
                appLabel = item.appLabel,
                enabled = enabled
            )
        }
    }

    companion object {
        fun factory(): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return BankAppPickerViewModel() as T
            }
        }

        fun factory(
            installedAppsRepository: InstalledAppsRepository,
            monitoredAppRepository: MonitoredAppRepository
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                BankAppPickerViewModel(installedAppsRepository, monitoredAppRepository) as T
        }
    }
}
