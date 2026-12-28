package com.arb.listener.ui

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import com.arb.listener.ListenerArb
import com.arb.listener.service.ListenerStatusTracker
import kotlinx.coroutines.launch

/**
 * Contoh layar Jetpack Compose siap pakai untuk memilih aplikasi bank yang dipantau ListenerARB.
 * Tidak bergantung pada resource drawable khusus sehingga bisa langsung ditempel ke aplikasi host.
 */
@Composable
fun AutomaticScannerContent(
    viewModel: BankAppPickerViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val uiState by viewModel.uiState.collectAsState()
    val serviceConnected by ListenerStatusTracker.isConnected.collectAsState()
    var hasNotificationAccess by remember {
        mutableStateOf(ListenerStatusTracker.isNotificationAccessEnabled(context))
    }
    var isConnected by remember { mutableStateOf(false) }
    var ignoringBattery by remember {
        mutableStateOf(ListenerStatusTracker.isIgnoringBatteryOptimizations(context))
    }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        hasNotificationAccess = ListenerStatusTracker.isNotificationAccessEnabled(context)
        ignoringBattery = ListenerStatusTracker.isIgnoringBatteryOptimizations(context)
        isConnected = hasNotificationAccess && ListenerStatusTracker.isServiceBound(context)
        if (hasNotificationAccess && !isConnected) {
            ListenerStatusTracker.requestRebindListener(context)
        }
    }

    LaunchedEffect(serviceConnected) {
        isConnected = hasNotificationAccess && ListenerStatusTracker.isServiceBound(context)
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        Text(
            text = "Choose bank apps to monitor",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = "BudgetPulse looks for transaction alerts from selected apps. Review each suggestion before importing it.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Spacer(modifier = Modifier.height(12.dp))

        // Banner status izin & koneksi listener
        ListenerStatusBanner(
            hasNotificationAccess = hasNotificationAccess,
            isConnected = isConnected,
            ignoringBattery = ignoringBattery,
            onOpenNotificationAccess = {
                context.startActivity(
                    Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                )
            },
            onForceReconnect = {
                scope.launch {
                    ListenerStatusTracker.forceRebindListenerAsync(context)
                    hasNotificationAccess = ListenerStatusTracker.isNotificationAccessEnabled(context)
                }
            },
            onOpenBatterySettings = {
                val appBatterySettings = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                    data = Uri.parse("package:${context.packageName}")
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                val optimizationSettings = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                runCatching { context.startActivity(appBatterySettings) }
                    .onFailure { runCatching { context.startActivity(optimizationSettings) } }
            }
        )

        Spacer(modifier = Modifier.height(12.dp))

        OutlinedTextField(
            value = uiState.searchQuery,
            onValueChange = viewModel::onSearchQueryChange,
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            label = { Text("Search banking apps or package names...") }
        )

        Spacer(modifier = Modifier.height(8.dp))

        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FilterChip(
                selected = uiState.filter == BankAppPickerFilter.ALL,
                onClick = { viewModel.onFilterChange(BankAppPickerFilter.ALL) },
                label = { Text("All apps") }
            )
            FilterChip(
                selected = uiState.filter == BankAppPickerFilter.SELECTED,
                onClick = { viewModel.onFilterChange(BankAppPickerFilter.SELECTED) },
                label = { Text("Selected (${uiState.selectedCount})") }
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        if (uiState.isLoading) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator()
            }
        } else if (uiState.items.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "No matching apps found.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(
                    items = uiState.items,
                    key = { it.packageName }
                ) { item ->
                    BankAppRow(
                        item = item,
                        onToggle = { enabled -> viewModel.onToggleApp(item, enabled) }
                    )
                }
            }
        }
    }
}

@Composable
private fun ListenerStatusBanner(
    hasNotificationAccess: Boolean,
    isConnected: Boolean,
    ignoringBattery: Boolean,
    onOpenNotificationAccess: () -> Unit,
    onForceReconnect: () -> Unit,
    onOpenBatterySettings: () -> Unit
) {
    val statusText = when {
        !hasNotificationAccess -> "Notification access is off"
        !isConnected -> "Listener disconnected. Reconnect required."
        else -> "Listener active and connected"
    }

    val containerColor = when {
        !hasNotificationAccess || !isConnected -> MaterialTheme.colorScheme.errorContainer
        else -> MaterialTheme.colorScheme.secondaryContainer
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = containerColor)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(
                text = statusText,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            if (!ignoringBattery) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Allow unrestricted background battery use to reduce the chance of Android pausing the listener.",
                    style = MaterialTheme.typography.bodySmall
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!hasNotificationAccess) {
                    Button(onClick = onOpenNotificationAccess) {
                        Text("Open notification access")
                    }
                } else if (!isConnected) {
                    Button(onClick = onForceReconnect) {
                        Text("Reconnect listener")
                    }
                }
                if (!ignoringBattery) {
                    OutlinedButton(onClick = onOpenBatterySettings) {
                        Text("Background battery settings")
                    }
                }
            }
        }
    }
}

@Composable
private fun BankAppRow(
    item: BankAppPickerItem,
    onToggle: (Boolean) -> Unit
) {
    var iconBitmap by remember(item.packageName) { mutableStateOf<ImageBitmap?>(null) }

    LaunchedEffect(item.packageName) {
        val drawable = ListenerArb.installedAppsRepository.loadAppIcon(item.packageName)
        iconBitmap = runCatching {
            drawable?.toBitmap(width = 96, height = 96)?.asImageBitmap()
        }.getOrNull()
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onToggle(!item.isSelected) }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (iconBitmap != null) {
                Image(
                    bitmap = iconBitmap!!,
                    contentDescription = item.appLabel,
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(10.dp))
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = item.appLabel.take(1).uppercase(),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.appLabel,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (item.isInstalled) {
                        item.packageName
                    } else {
                        "${item.packageName} (not installed)"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.width(8.dp))

            Switch(
                checked = item.isSelected,
                onCheckedChange = onToggle
            )
        }
    }
}
