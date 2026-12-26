package com.budgetpulse.app.domain.logic

import java.math.BigDecimal
import java.math.RoundingMode
import java.util.Currency
import java.util.Locale

/**
 * Pure maths for switching the app's money from one currency to another.
 * A rate table is always "units of X per 1 unit of one base currency" (rates[base] == 1.0).
 */
object CurrencyConversion {

    /** Currencies shown without decimals in the app (matches [com.budgetpulse.app.util.formatMoneyParts]). */
    private val ZERO_DECIMAL = setOf("IDR", "VND", "JPY", "KRW")

    fun fractionDigits(code: String): Int {
        if (code in ZERO_DECIMAL) return 0
        val d = runCatching { Currency.getInstance(code).defaultFractionDigits }.getOrDefault(2)
        return d.coerceIn(0, 3)
    }

    /** Half-up rounding (same as SQLite's ROUND, which the database conversion uses). */
    fun round(value: Double, digits: Int): Double {
        if (!value.isFinite()) return value
        return BigDecimal(value.toString()).setScale(digits, RoundingMode.HALF_UP).toDouble()
    }

    /** Multiplier that turns an amount in [from] into [to]; null when either currency has no usable rate. */
    fun factor(rates: Map<String, Double>, from: String, to: String): Double? {
        if (from == to) return 1.0
        val f = rates[from] ?: return null
        val t = rates[to] ?: return null
        if (f <= 0.0 || t <= 0.0) return null
        return t / f
    }

    /** [value] x [factor], rounded to the decimals the target currency uses. */
    fun convert(value: Double, factor: Double, targetCurrency: String): Double =
        round(value * factor, fractionDigits(targetCurrency))
}

/** Result of converting an imported amount into the user's currency. */
sealed interface ImportedAmount {
    /** [note] is the original amount ("USD 29.45") when a conversion happened, otherwise null. */
    data class Ready(val amount: Double, val note: String?) : ImportedAmount

    /** Exchange rates could not be loaded, so the amount must remain pending rather than be stored incorrectly. */
    data object NeedsRates : ImportedAmount

    /** The amount's currency is not in the rate table, so it cannot be converted. */
    data object Unsupported : ImportedAmount
}

object ImportedAmountConverter {
    /** Currency must be explicitly supplied by the source; unknown currency remains unsupported. */
    fun toUserCurrency(amount: Double, sourceCurrency: String, userCurrency: String, rates: Map<String, Double>?): ImportedAmount {
        val digits = CurrencyConversion.fractionDigits(userCurrency)
        if (sourceCurrency == userCurrency) {
            return ImportedAmount.Ready(CurrencyConversion.round(amount, digits), null)
        }
        if (rates == null) return ImportedAmount.NeedsRates
        val factor = CurrencyConversion.factor(rates, sourceCurrency, userCurrency) ?: return ImportedAmount.Unsupported
        val note = sourceCurrency + " " + String.format(Locale.ENGLISH, "%.2f", amount)
        return ImportedAmount.Ready(CurrencyConversion.convert(amount, factor, userCurrency), note)
    }
}
