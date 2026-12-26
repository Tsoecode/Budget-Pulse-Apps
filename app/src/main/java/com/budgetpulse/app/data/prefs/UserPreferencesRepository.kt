package com.budgetpulse.app.data.prefs

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.budgetpulse.app.domain.logic.CurrencyConversion
import com.budgetpulse.app.util.AppLog
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "user_prefs")

enum class ThemeMode(val label: String) { SYSTEM("System default"), LIGHT("Light"), DARK("Dark") }

data class PendingCurrencyConversion(val operationId: String, val from: String, val to: String, val factor: Double)

data class UserPrefs(
    val isLoggedIn: Boolean = false,
    val userName: String = "",
    val userEmail: String = "",
    val currency: String = "USD",
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val monthlySavingsTarget: Double = 0.0
)

/** Jetpack DataStore wrapper for profile, theme, currency and savings preferences. */
class UserPreferencesRepository(private val context: Context) {
    private object Keys {
        val LOGGED_IN = booleanPreferencesKey("logged_in")
        val NAME = stringPreferencesKey("user_name")
        val EMAIL = stringPreferencesKey("user_email")
        val CURRENCY = stringPreferencesKey("currency")
        val THEME = stringPreferencesKey("theme_mode")
        val SAVINGS_TARGET = doublePreferencesKey("monthly_savings_target")
        val CONVERSION_OPERATION = stringPreferencesKey("currency_conversion_operation")
        val CONVERSION_FROM = stringPreferencesKey("currency_conversion_from")
        val CONVERSION_TO = stringPreferencesKey("currency_conversion_to")
        val CONVERSION_FACTOR = doublePreferencesKey("currency_conversion_factor")
    }

    val prefs: Flow<UserPrefs> = context.dataStore.data.map { it.toUserPrefs() }

    private fun Preferences.toUserPrefs() = UserPrefs(
        isLoggedIn = this[Keys.LOGGED_IN] ?: false,
        userName = this[Keys.NAME] ?: "",
        userEmail = this[Keys.EMAIL] ?: "",
        currency = this[Keys.CURRENCY] ?: "USD",
        themeMode = runCatching { ThemeMode.valueOf(this[Keys.THEME] ?: "SYSTEM") }.getOrDefault(ThemeMode.SYSTEM),
        monthlySavingsTarget = this[Keys.SAVINGS_TARGET] ?: 0.0
    )

    suspend fun completeOnboarding(name: String, email: String, currency: String) {
        context.dataStore.edit {
            it[Keys.NAME] = name.trim()
            it[Keys.EMAIL] = email.trim()
            it[Keys.CURRENCY] = currency
            it[Keys.LOGGED_IN] = true
        }
        AppLog.i(AppLog.STATE, "onboarding completed")
    }

    suspend fun updateProfile(name: String, email: String) {
        context.dataStore.edit {
            it[Keys.NAME] = name.trim()
            it[Keys.EMAIL] = email.trim()
        }
        AppLog.i(AppLog.STATE, "profile updated")
    }

    suspend fun logout() {
        context.dataStore.edit { it[Keys.LOGGED_IN] = false }
        AppLog.i(AppLog.STATE, "user logged out")
    }

    suspend fun setTheme(mode: ThemeMode) {
        context.dataStore.edit { it[Keys.THEME] = mode.name }
        AppLog.d(AppLog.STATE, "theme -> $mode")
    }

    suspend fun setCurrency(code: String) {
        context.dataStore.edit { it[Keys.CURRENCY] = code }
        AppLog.d(AppLog.STATE, "currency preference updated")
    }

    /** Persist conversion intent before touching Room, so an interrupted operation can be resumed. */
    suspend fun beginCurrencyConversion(pending: PendingCurrencyConversion) {
        context.dataStore.edit { values ->
            val existing = values.pendingConversion()
            require(existing == null || existing.operationId == pending.operationId) {
                "A previous currency conversion is still awaiting recovery."
            }
            values[Keys.CONVERSION_OPERATION] = pending.operationId
            values[Keys.CONVERSION_FROM] = pending.from
            values[Keys.CONVERSION_TO] = pending.to
            values[Keys.CONVERSION_FACTOR] = pending.factor
        }
    }

    suspend fun pendingCurrencyConversion(): PendingCurrencyConversion? = context.dataStore.data.first().pendingConversion()

    /** Complete DataStore side idempotently; currency and savings target change atomically. */
    suspend fun finishCurrencyConversion(pending: PendingCurrencyConversion) {
        context.dataStore.edit { values ->
            require(values[Keys.CONVERSION_OPERATION] == pending.operationId) {
                "Currency conversion recovery record changed."
            }
            when (values[Keys.CURRENCY] ?: "USD") {
                pending.from -> {
                    val oldTarget = values[Keys.SAVINGS_TARGET] ?: 0.0
                    values[Keys.SAVINGS_TARGET] = CurrencyConversion.convert(oldTarget, pending.factor, pending.to)
                    values[Keys.CURRENCY] = pending.to
                }
                pending.to -> Unit
                else -> error("Currency changed during conversion recovery.")
            }
            values.remove(Keys.CONVERSION_OPERATION)
            values.remove(Keys.CONVERSION_FROM)
            values.remove(Keys.CONVERSION_TO)
            values.remove(Keys.CONVERSION_FACTOR)
        }
        AppLog.i(AppLog.STATE, "currency conversion preferences committed")
    }

    private fun Preferences.pendingConversion(): PendingCurrencyConversion? {
        val id = this[Keys.CONVERSION_OPERATION] ?: return null
        val from = this[Keys.CONVERSION_FROM] ?: return null
        val to = this[Keys.CONVERSION_TO] ?: return null
        val factor = this[Keys.CONVERSION_FACTOR] ?: return null
        return PendingCurrencyConversion(id, from, to, factor)
    }

    suspend fun setMonthlySavingsTarget(value: Double) {
        context.dataStore.edit { it[Keys.SAVINGS_TARGET] = value }
        AppLog.d(AppLog.STATE, "monthly savings target updated")
    }
}
