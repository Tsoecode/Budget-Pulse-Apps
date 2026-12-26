package com.budgetpulse.app.domain.logic

import com.budgetpulse.app.domain.model.Category
import com.budgetpulse.app.domain.model.ParsedTransaction
import com.budgetpulse.app.domain.model.TxType

/** Conservative parser for transaction alerts with explicit amounts and currency. */
object TransactionTextParser {
    private val bankAppKeywords = listOf(
        "bca", "mandiri", "bni", "bri", "cimb", "maybank", "jago", "seabank", "permata", "danamon",
        "ocbc", "hsbc", "uob", "gopay", "ovo", "dana", "shopeepay", "linkaja", "paypal", "wise", "bank", "blu", "mybca",
        "klikbca", "livin", "brimo"
    )

    private val excluded = listOf(
        "otp", "kode verifikasi", "verification code", "one-time password", "one time password",
        "password", "promo", "newsletter", "e-statement", "estatement", "rekening koran",
        "monthly statement", "lupa pin", "reset pin", "transaksi gagal", "transfer gagal",
        "pembayaran gagal", "transaction failed", "transfer failed", "payment failed"
    )
    private val strongIncome = listOf(
        "payment received", "pembayaran diterima", "dana masuk", "ada dana masuk", "kamu menerima dana",
        "transfer masuk", "incoming transfer", "menerima transfer saldo", "kamu menerima transfer",
        "has been credited", "dikreditkan", "credited to your", "menerima transfer", "you received",
        "anda menerima", "salary", "gaji", "payroll", "refund", "pengembalian dana"
    )
    private val strongExpense = listOf(
        "has been debited", "debited from", "didebet", "pengeluaran", "pembayaran berhasil", "payment successful",
        "successful payment", "tarik tunai", "cash withdrawal", "transfer keluar", "anda telah membayar",
        "purchase", "pembelian", "you paid", "you spent", "dibebankan", "charged",
        "transfer berhasil", "transfer successful", "qris berhasil", "berhasil mengirimkan dana", "successful transfer", "sent money",
        "realtime transfer", "real-time transfer", "melakukan transfer real-time", "melakukan transfer realtime"
    )
    private val weakIncome = listOf("credited", "kredit", "received", "diterima", "deposit", "setoran", "cashback")
    private val weakExpense = listOf("debit", "debited", "payment", "paid", "pembayaran", "withdrawal", "spent", "bayar")
    private val neutralise = listOf("credit card", "kartu kredit", "credit limit", "limit kredit")
    private val amountLabels = listOf(
        "total bayar", "total pembayaran", "total payment", "total transaksi", "total amount", "grand total",
        "amount paid", "amount payable", "jumlah bayar", "jumlah pembayaran", "nominal pembayaran",
        "nominal transaksi", "amount", "nominal", "jumlah", "sebesar", "senilai", "total", "value"
    )
    private val currencyPrefix = Regex("""(?i)(?<![A-Za-z])(us\$|s\$|rp\.?|idr|myr|rm|usd|sgd|eur|gbp|jpy|aud|\$|€|£|₴)\s*([0-9][0-9.,]*[0-9]|[0-9])""")
    private val currencySuffix = Regex("""(?i)([0-9][0-9.,]*[0-9])\s*(idr|myr|usd|sgd|eur)\b""")
    private val merchantLabel = Regex("""(?i)(?:produk|perusahaan|pembayaran|pembayaran ke|warung|toko|penerima|recipient|beneficiary|nama merchant|merchant name|merchant)\s*[:\-]\s*([^\n\r;]{2,60})""")
    private val partyLabel = Regex("""(?im)^\s*(?:penerima|recipient|beneficiary|nama merchant|merchant name|merchant)\s*[:\-]?\s*([^\n\r;]{2,60})""")
    private val merchantPrep = Regex("""(?i)\b(?:at|di|to|ke|from|dari|untuk|kepada)\s+([A-Za-z0-9][A-Za-z0-9 &'\-]{2,40})""")
    private val merchantCut = Regex("""(?i)\s+(?:(?:rp\.?|idr|myr|rm|usd|sgd|eur|gbp|jpy|aud)\s*[0-9][0-9.,]*|on|pada|dengan|using|via|tanggal|date|ref|reference|with|successfully|berhasil)\b.*""")
    private val merchantStop = listOf("your", "account", "rekening", "anda", "the ", "card", "kartu", "a/c", "acc ")
    private val categoryRules: List<Pair<Category, List<String>>> = listOf(
        Category.FOOD to listOf("grabfood", "gofood", "shopeefood", "kfc", "mcd", "mcdonald", "starbucks", "restaurant", "resto", "cafe", "coffee", "kopi", "food", "pizza", "burger", "bakery", "warung", "makan", "ayam", "nasi", "rice", "minuman", "juice", "ice", "kedai"),
        Category.TRANSPORT to listOf("grab", "gojek", "uber", "bluebird", "transjakarta", "mrt", "krl", "kereta", "parking", "parkir", "pertamina", "shell", "bensin", "toll", "e-toll", "petronas", "touch n go"),
        Category.SHOPPING to listOf("indomaret", "alfamart", "tokopedia", "shopee", "lazada", "amazon", "mall", "supermarket", "hypermart", "superindo", "giant", "lotus", "aeon", "mydin", "7-eleven", "familymart", "ck", "kk mart", "toko"),
        Category.BILLS to listOf("pln", "listrik", "pdam", "telkom", "indihome", "internet", "pulsa", "wifi", "bpjs", "insurance", "asuransi", "tnb", "unifi", "astro", "utility", "tagihan listrik", "water bill", "indosat", "telkomsel", "xl"),
        Category.ENTERTAINMENT to listOf("netflix", "spotify", "steam", "cinema", "bioskop", "xxi", "cgv", "youtube", "disney"),
        Category.HEALTH to listOf("hospital", "rumah sakit", "clinic", "klinik", "pharmacy", "apotek", "kimia farma", "watsons"),
        Category.EDUCATION to listOf("university", "universitas", "tuition", "school", "sekolah", "udemy", "coursera", "kuliah"),
        Category.TRAVEL to listOf("airasia", "garuda", "lion air", "traveloka", "tiket.com", "agoda", "booking.com", "hotel", "airlines")
    )

    private data class AmountHit(val start: Int, val value: Double, val currency: String?)

    fun isBankApp(identity: String): Boolean {
        val tokens = identity.lowercase().split(Regex("[^a-z0-9]+")).filter(String::isNotEmpty)
        return bankAppKeywords.any { key -> tokens.any { token -> token == key || (key.length >= 4 && token.startsWith(key)) || (key.length >= 5 && token.contains(key)) } }
    }

    fun parse(title: String, body: String): ParsedTransaction? {
        val text = (title.trim() + "\n" + body).replace('\u00A0', ' ')
        val lower = text.lowercase()
        if (excluded.any(lower::contains)) return null
        val hit = extractAmount(text) ?: return null
        if (hit.value <= 0.0) return null
        val warningStart = Regex("(?i)\\\\b(if you did not|jika kamu tidak|jika anda tidak)\\\\b")
            .find(text, startIndex = hit.start)?.range?.first ?: text.length
        val transactionText = text.substring(0, warningStart)
        val transactionLower = transactionText.lowercase()
        val type = detectType(sentenceContext(transactionLower, hit.start)) ?: detectType(transactionLower) ?: return null
        val merchant = extractMerchant(transactionText)
        val source = (merchant ?: title.trim()).replace(Regex("\\\\s+"), " ").trim().ifBlank { "Bank transaction" }
        val words = source.split(" ")
        val description = if (words.size > 5) words.take(5).joinToString(" ") + "..." else source
        return ParsedTransaction(type, hit.value, hit.currency, description, guessCategory(type, (merchant ?: "") + " " + title + " " + transactionText.take(300)))
    }

    private fun detectType(raw: String): TxType? {
        var text = raw
        neutralise.forEach { text = text.replace(it, " ") }
        val strongIn = firstIndex(text, strongIncome)
        val strongOut = firstIndex(text, strongExpense)
        if (strongIn >= 0 && strongOut >= 0) return null
        if (strongIn >= 0) return TxType.INCOME
        if (strongOut >= 0) return TxType.EXPENSE
        val weakIn = firstIndex(text, weakIncome)
        val weakOut = firstIndex(text, weakExpense)
        return when {
            weakIn >= 0 && weakOut < 0 -> TxType.INCOME
            weakOut >= 0 && weakIn < 0 -> TxType.EXPENSE
            else -> null
        }
    }

    private fun firstIndex(text: String, words: List<String>) = words.map(text::indexOf).filter { it >= 0 }.minOrNull() ?: -1
    private fun sentenceContext(text: String, index: Int): String {
        val boundaries = charArrayOf('.', '!', '?', ';', '\n', '\r')
        val start = text.substring(0, index).indexOfLast { it in boundaries } + 1
        val end = text.indexOfAny(boundaries, startIndex = index).let { if (it < 0) text.length else it }
        return text.substring(start, end)
    }

    private fun extractAmount(text: String): AmountHit? {
        val hits = mutableListOf<AmountHit>()
        currencyPrefix.findAll(text).forEach { match -> parseAmount(match.groupValues[2])?.let { hits += AmountHit(match.range.first, it, normaliseCurrency(match.groupValues[1])) } }
        currencySuffix.findAll(text).forEach { match -> parseAmount(match.groupValues[1])?.let { hits += AmountHit(match.range.first, it, normaliseCurrency(match.groupValues[2])) } }
        if (hits.isEmpty()) return null
        val usable = hits.filter { hit ->
            val context = text.lowercase().substring(maxOf(0, hit.start - 25), hit.start)
            val referenceContext = text.lowercase().substring(maxOf(0, hit.start - 24), hit.start)
            val isBalanceAmount = listOf("balance", "limit", "available", "tersedia").any(context::contains) ||
                ("saldo" in context && "transfer" !in context && "senilai" !in context)
            !isBalanceAmount && listOf("ref", "reference", "rekening", "account", "acc.", "#").none(referenceContext::contains)
        }.sortedBy(AmountHit::start)
        if (usable.isEmpty()) return null
        val labelled = usable.filter { hit ->
            val context = text.lowercase().substring(maxOf(0, hit.start - 50), hit.start)
            amountLabels.any(context::contains)
        }
        val candidates = when {
            labelled.size == 1 -> labelled
            labelled.size > 1 -> return null
            usable.size == 1 -> usable
            else -> return null
        }
        return candidates.single()
    }

    private fun normaliseCurrency(raw: String): String? = when (raw.lowercase().trimEnd('.')) {
        "rp", "idr" -> "IDR"
        "rm", "myr" -> "MYR"
        "us$", "$", "usd" -> "USD"
        "s$", "sgd" -> "SGD"
        "€", "eur" -> "EUR"
        "£", "gbp" -> "GBP"
        "jpy" -> "JPY"
        "aud" -> "AUD"
        "₴" -> "UAH"
        else -> null
    }

    fun parseAmount(raw: String): Double? {
        val value = raw.trim()
        if (value.isEmpty() || !value.matches(Regex("[0-9][0-9.,]*")) || value.any(Char::isWhitespace)) return null
        if (value.any { it == ',' || it == '.' } && (value.contains(",,") || value.contains("..") || value.contains(",.") || value.contains(".,"))) return null
        val dot = value.lastIndexOf('.')
        val comma = value.lastIndexOf(',')
        val normalised = when {
            dot >= 0 && comma >= 0 -> if (comma > dot) value.replace(".", "").replace(',', '.') else value.replace(",", "")
            dot >= 0 || comma >= 0 -> {
                val separator = if (dot >= 0) '.' else ','
                val count = value.count { it == separator }
                val digitsAfter = value.length - value.lastIndexOf(separator) - 1
                if (count > 1 || digitsAfter == 3) value.replace(separator.toString(), "") else value.replace(separator, '.')
            }
            else -> value
        }
        return normalised.toDoubleOrNull()
    }

    private fun extractMerchant(text: String): String? {
        partyLabel.find(text)?.let { return clean(it.groupValues[1]) }
        merchantLabel.find(text)?.let { return clean(it.groupValues[1]) }
        for (match in merchantPrep.findAll(text)) {
            val candidate = clean(match.groupValues[1]) ?: continue
            if (merchantStop.any(candidate.lowercase()::startsWith)) continue
            if (candidate.length >= 3) return candidate
        }
        return null
    }
    private fun clean(raw: String): String? = raw.replace(merchantCut, "").trim().trim('.', ',', '-', ' ').takeIf { it.length >= 2 }
    private fun guessCategory(type: TxType, context: String): Category {
        val text = context.lowercase()
        if (type == TxType.INCOME) return when {
            containsKeyword(text, "bonus") -> Category.BONUS
            containsKeyword(text, "salary") || containsKeyword(text, "gaji") || containsKeyword(text, "payroll") -> Category.SALARY
            else -> Category.OTHER_INCOME
        }
        categoryRules.firstOrNull { (_, keywords) -> keywords.any { containsKeyword(text, it) } }?.let { return it.first }
        return Category.OTHER_EXPENSE
    }
    private fun containsKeyword(text: String, keyword: String): Boolean {
        val escaped = Regex.escape(keyword)
        val pattern = if (keyword.length <= 3) "\\b$escaped\\b" else "\\b$escaped"
        return Regex(pattern).containsMatchIn(text)
    }
}
