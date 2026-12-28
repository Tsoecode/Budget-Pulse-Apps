package com.budgetpulse.app.ui.settings

import com.budgetpulse.app.R
import android.provider.Settings as AndroidSettings
import com.arb.listener.ListenerArb
import com.arb.listener.data.InstalledAppsRepository
import com.arb.listener.service.ListenerStatusTracker
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.budgetpulse.app.data.prefs.ThemeMode
import com.budgetpulse.app.domain.logic.isValidEmail
import com.budgetpulse.app.ui.common.*
import com.budgetpulse.app.ui.onboarding.SUPPORTED_CURRENCIES
import com.budgetpulse.app.domain.logic.RateDisplay
import com.budgetpulse.app.util.label
import com.budgetpulse.app.ui.onboarding.currencyLabel
import java.text.DateFormat
import java.util.Date

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    widthClass: WindowWidthSizeClass,
    onOpenAutomaticScanner: () -> Unit = {}
) {
    val container = LocalAppContainer.current
    val context = LocalContext.current
    val vm = appViewModel { SettingsViewModel(container) }
    val state by vm.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    var confirmClear by remember { mutableStateOf(false) }
    var confirmLogout by remember { mutableStateOf(false) }
    var editProfile by remember { mutableStateOf(false) }
    LaunchedEffect(state.notice) {
        state.notice?.let { snackbar.showSnackbar(it); vm.dismissNotice() }
    }

    ScreenScaffold(title = "Settings") {
        if (!state.loaded) {
            LoadingBox()
            return@ScreenScaffold
        }
        val p = state.prefs
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            Column(
                Modifier.widthIn(max = 640.dp).fillMaxSize().verticalScroll(rememberScrollState()).imePadding().padding(horizontal = 16.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // ---- profile
                AppCard {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            AppIcon(R.drawable.ic_account_circle, contentDescription = null, modifier = Modifier.size(48.dp), tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(p.userName.ifBlank { "Your profile" }, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                                Text(p.userEmail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            IconButton(onClick = { editProfile = true }, modifier = Modifier.testTag("btn_edit_profile")) {
                                AppIcon(R.drawable.ic_edit, contentDescription = "Edit profile")
                            }
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            TextButton(onClick = { confirmLogout = true }, modifier = Modifier.testTag("btn_logout")) {
                                AppIcon(R.drawable.ic_logout, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp)); Text("Sign out")
                            }
                        }
                    }
                }

                // ---- appearance + currency
                AppCard {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Appearance", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ThemeMode.entries.forEach { m ->
                                FilterChip(
                                    selected = p.themeMode == m, onClick = { vm.setTheme(m) }, label = { Text(m.label) },
                                    modifier = Modifier.testTag("theme_" + m.name)
                                )
                            }
                        }
                        var open by remember { mutableStateOf(false) }
                        ExposedDropdownMenuBox(expanded = open, onExpandedChange = { open = it }) {
                            OutlinedTextField(
                                value = currencyLabel(p.currency), onValueChange = {}, readOnly = true, label = { Text("Main currency") },
                                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(open) },
                                modifier = Modifier.menuAnchor().fillMaxWidth()
                            )
                            ExposedDropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                                SUPPORTED_CURRENCIES.forEach { c ->
                                    DropdownMenuItem(text = { Text(currencyLabel(c)) }, onClick = { vm.requestCurrency(c); open = false })
                                }
                            }
                        }
                        Text(
                            "Changing the main currency converts saved transactions, balances, limits, goals, and your savings target using the current exchange rate.",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                AppCard {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Automatic Scanner", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Text("Choose the bank apps to check. BudgetPulse will ask you to review each detected transaction before importing it.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        OutlinedButton(
                            onClick = { context.startActivity(android.content.Intent(AndroidSettings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) },
                            modifier = Modifier.fillMaxWidth().testTag("btn_notification_access")
                        ) { Text("Open notification access settings") }
                        OutlinedButton(
                            onClick = onOpenAutomaticScanner,
                            modifier = Modifier.fillMaxWidth().testTag("btn_select_bank_apps")
                        ) { Text("Configure Automatic Scanner") }
                        Text("Android can pause background listening, so some notifications may not be captured.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        val listenerEnabled = remember { mutableStateOf(ListenerStatusTracker.isNotificationAccessEnabled(context)) }
                        LaunchedEffect(Unit) {
                            listenerEnabled.value = ListenerStatusTracker.isNotificationAccessEnabled(context)
                        }
                        Text(if (listenerEnabled.value) "Notification access enabled" else "Notification access required", style = MaterialTheme.typography.labelMedium, color = if (listenerEnabled.value) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.error)
                    }
                }

                // ---- data
                AppCard {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Data", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Text("Your finance records are stored on this device.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        OutlinedButton(
                            onClick = { confirmClear = true }, modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error)
                        ) {
                            AppIcon(R.drawable.ic_delete_forever, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp)); Text("Delete all transactions")
                        }
                    }
                }

                // ---- about / credits
                AppCard {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("About BudgetPulse 1.0", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Text("Exchange rates: ExchangeRate-API (rates by Exchange Rate API), fallback ECB via Frankfurter.", style = MaterialTheme.typography.bodySmall)
                        Text("News: Google News. Country flags: flagcdn.com. Savings guide: Bank Jago.", style = MaterialTheme.typography.bodySmall)
                        TextButton(onClick = { openUrl(context, "https://www.exchangerate-api.com") }, contentPadding = PaddingValues(0.dp)) {
                            Text("Rates By Exchange Rate API")
                        }
                    }
                }
                Spacer(Modifier.height(72.dp + LocalBottomInset.current))
            }
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(16.dp))
    }


    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false }, title = { Text("Delete all transactions?") },
            text = { Text("This cannot be undone. Accounts, limits and goals are kept.") },
            confirmButton = { TextButton(onClick = { vm.clearTransactions(); confirmClear = false }) { Text("Delete") } },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("Cancel") } }
        )
    }
    CurrencyConversionDialog(
        conversion = state.conversion,
        onConfirm = vm::confirmConversion, onRetry = vm::retryConversion, onDismiss = vm::dismissConversion
    )
    if (editProfile) {
        EditProfileDialog(
            initialName = state.prefs.userName, initialEmail = state.prefs.userEmail,
            onSave = { n, e -> vm.saveProfile(n, e); editProfile = false },
            onDismiss = { editProfile = false }
        )
    }
    if (confirmLogout) {
        AlertDialog(
            onDismissRequest = { confirmLogout = false }, title = { Text("Sign out?") },
            text = { Text("Your data stays on this device. You can sign in again at any time.") },
            confirmButton = { TextButton(onClick = { confirmLogout = false; vm.logout() }, modifier = Modifier.testTag("confirm_logout")) { Text("Sign out") } },
            dismissButton = { TextButton(onClick = { confirmLogout = false }) { Text("Cancel") } }
        )
    }
}

/** Shows the live rate and asks for confirmation before all stored amounts are converted. */
@Composable
private fun CurrencyConversionDialog(
    conversion: ConversionUi,
    onConfirm: () -> Unit,
    onRetry: () -> Unit,
    onDismiss: () -> Unit
) {
    when (conversion) {
        ConversionUi.Idle -> Unit
        is ConversionUi.Loading -> AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text("Checking today's rate") },
            text = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(16.dp))
                    Text("Loading the live exchange rate for " + conversion.to + "...")
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
        )
        is ConversionUi.Confirm -> {
            val p = conversion.preview
            AlertDialog(
                onDismissRequest = onDismiss,
                title = { Text("Convert everything to " + p.to + "?") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(RateDisplay.fromFactor(p.from, p.to, p.factor).label(), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.testTag("conversion_rate"))
                        Text("Updated: " + p.updatedLabel + "  (" + p.provider + ")", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            "All saved amounts become their equal value in " + p.to + ": transactions, account balances, category limits, " +
                                "savings goals and your monthly savings target. Values are rounded to the currency's decimals, so switching back " +
                                "may differ by a tiny amount."
                        )
                    }
                },
                confirmButton = { TextButton(onClick = onConfirm, modifier = Modifier.testTag("btn_convert_confirm")) { Text("Convert") } },
                dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
            )
        }
        is ConversionUi.Converting -> AlertDialog(
            onDismissRequest = {},
            title = { Text("Converting your data") },
            text = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(16.dp))
                    Text("Please wait...")
                }
            },
            confirmButton = {}
        )
        is ConversionUi.Failed -> AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text("Currency not changed") },
            text = { Text(conversion.message + "\n\nYour data was not modified.") },
            confirmButton = { TextButton(onClick = onRetry) { Text("Try again") } },
            dismissButton = { TextButton(onClick = onDismiss) { Text("Close") } }
        )
    }
}

@Composable
private fun EditProfileDialog(initialName: String, initialEmail: String, onSave: (String, String) -> Unit, onDismiss: () -> Unit) {
    var name by remember { mutableStateOf(initialName) }
    var email by remember { mutableStateOf(initialEmail) }
    val emailOk = isValidEmail(email)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit profile") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name, onValueChange = { name = it.take(40) }, label = { Text("Your name") }, singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("field_profile_name")
                )
                OutlinedTextField(
                    value = email, onValueChange = { email = it }, label = { Text("E-mail") }, singleLine = true,
                    isError = email.isNotEmpty() && !emailOk,
                    supportingText = { Text("Only stored on this device.") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                    modifier = Modifier.fillMaxWidth().testTag("field_profile_email")
                )
            }
        },
        confirmButton = {
            TextButton(enabled = name.isNotBlank() && emailOk, onClick = { onSave(name.trim(), email.trim()) }, modifier = Modifier.testTag("btn_save_profile")) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
