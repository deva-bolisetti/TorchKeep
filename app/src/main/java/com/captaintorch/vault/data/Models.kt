package com.captaintorch.vault.data

import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.YearMonth
import java.util.UUID

enum class Network(val label: String) {
    VISA("Visa"), MASTERCARD("Mastercard"), RUPAY("RuPay"), AMEX("Amex"),
    DINERS("Diners Club"), DISCOVER("Discover"), JCB("JCB"), UNKNOWN("Other");

    companion object {
        /** IIN ranges, ordered so Indian RuPay ranges win over overlapping global ones. */
        fun detect(number: String): Network {
            val d = number.filter(Char::isDigit)
            if (d.isEmpty()) return UNKNOWN
            fun p(len: Int) = d.take(len).toIntOrNull() ?: -1
            return when {
                d.startsWith("34") || d.startsWith("37") -> AMEX
                d.startsWith("6011") -> DISCOVER
                d.startsWith("60") || d.startsWith("6521") || d.startsWith("6522") ||
                    d.startsWith("81") || d.startsWith("82") || d.startsWith("508") ||
                    d.startsWith("353") || d.startsWith("356") -> RUPAY
                d.startsWith("36") || d.startsWith("38") || d.startsWith("39") || p(3) in 300..305 -> DINERS
                d.startsWith("4") -> VISA
                p(2) in 51..55 || p(4) in 2221..2720 -> MASTERCARD
                d.startsWith("65") || p(3) in 644..649 -> DISCOVER
                p(4) in 3528..3589 -> JCB
                else -> UNKNOWN
            }
        }
    }
}

fun luhnValid(number: String): Boolean {
    val d = number.filter(Char::isDigit)
    if (d.length < 12) return false
    var sum = 0
    d.reversed().forEachIndexed { i, ch ->
        var n = ch - '0'
        if (i % 2 == 1) { n *= 2; if (n > 9) n -= 9 }
        sum += n
    }
    return sum % 10 == 0
}

data class CreditCard(
    val id: String = UUID.randomUUID().toString(),
    val bank: String = "",
    val name: String = "",
    val holder: String = "",
    val number: String,
    val expMonth: Int? = null,
    val expYear: Int? = null,
    val cvv: String = "",
    val notes: String = "",
    val addedAt: Long = System.currentTimeMillis(),
    /** Network the user picked by hand; null = detect from the number. */
    val networkChoice: Network? = null,
    val pinned: Boolean = false,
    /** Payment due day of the month (1..31; clamped to the month's last day). */
    val dueDay: Int? = null,
    /** Remind this many days before the due date (0 = on the day); null = no reminder. */
    val remindDaysBefore: Int? = null,
) {
    /** Next payment due date on or after [today]. */
    fun nextDue(today: LocalDate = LocalDate.now()): LocalDate? {
        val d = dueDay ?: return null
        fun inMonth(m: LocalDate) = m.withDayOfMonth(minOf(d, m.lengthOfMonth()))
        val thisMonth = inMonth(today.withDayOfMonth(1))
        return if (!thisMonth.isBefore(today)) thisMonth else inMonth(today.withDayOfMonth(1).plusMonths(1))
    }

    val network: Network get() = networkChoice ?: Network.detect(number)
    val last4: String get() = number.takeLast(4)
    val title: String
        get() = listOf(bank, name).filter { it.isNotBlank() }.joinToString(" ")
            .ifBlank { if (network == Network.UNKNOWN) "Card" else network.label }
    val expiryText: String?
        get() = if (expMonth != null && expYear != null) "%02d/%02d".format(expMonth, expYear % 100) else null
    val isExpired: Boolean
        get() = expMonth != null && expYear != null && YearMonth.of(expYear, expMonth).isBefore(YearMonth.now())
}

data class GiftCard(
    val id: String = UUID.randomUUID().toString(),
    val brand: String,
    val cardNumber: String,
    val pin: String = "",
    val amount: Double? = null,
    val expiry: LocalDate? = null,
    val notes: String = "",
    val used: Boolean = false,
    val addedAt: Long = System.currentTimeMillis(),
    val pinned: Boolean = false,
)

enum class GiftStatus { ACTIVE, EXPIRING, EXPIRED, USED }

fun GiftCard.status(today: LocalDate = LocalDate.now()): GiftStatus = when {
    used -> GiftStatus.USED
    expiry != null && expiry.isBefore(today) -> GiftStatus.EXPIRED
    expiry != null && !expiry.isAfter(today.plusDays(30)) -> GiftStatus.EXPIRING
    else -> GiftStatus.ACTIVE
}

data class VaultData(
    val creditCards: List<CreditCard> = emptyList(),
    val giftCards: List<GiftCard> = emptyList(),
) {
    /** Adds items from [other] whose card number is not already present. Returns merged data and counts added. */
    fun mergeFrom(other: VaultData): Triple<VaultData, Int, Int> {
        val ccNums = creditCards.map { it.number }.toHashSet()
        val gcNums = giftCards.map { it.cardNumber.uppercase() }.toHashSet()
        val newCc = other.creditCards.filter { ccNums.add(it.number) }
        val newGc = other.giftCards.filter { gcNums.add(it.cardNumber.uppercase()) }
        return Triple(copy(creditCards = creditCards + newCc, giftCards = giftCards + newGc), newCc.size, newGc.size)
    }
}

object VaultJson {
    private const val VERSION = 1

    fun encode(v: VaultData): String = JSONObject().apply {
        put("version", VERSION)
        put("creditCards", JSONArray().apply {
            v.creditCards.forEach { c ->
                put(JSONObject().apply {
                    put("id", c.id); put("bank", c.bank); put("name", c.name); put("holder", c.holder)
                    put("number", c.number); c.expMonth?.let { put("expMonth", it) }; c.expYear?.let { put("expYear", it) }
                    put("cvv", c.cvv); put("notes", c.notes); put("addedAt", c.addedAt)
                    c.networkChoice?.let { put("network", it.name) }
                    if (c.pinned) put("pinned", true)
                    c.dueDay?.let { put("dueDay", it) }; c.remindDaysBefore?.let { put("remindDaysBefore", it) }
                })
            }
        })
        put("giftCards", JSONArray().apply {
            v.giftCards.forEach { g ->
                put(JSONObject().apply {
                    put("id", g.id); put("brand", g.brand); put("cardNumber", g.cardNumber); put("pin", g.pin)
                    g.amount?.let { put("amount", it) }; g.expiry?.let { put("expiry", it.toString()) }
                    put("notes", g.notes); put("used", g.used); put("addedAt", g.addedAt)
                    if (g.pinned) put("pinned", true)
                })
            }
        })
    }.toString()

    fun decode(s: String): VaultData {
        val o = JSONObject(s)
        val cc = o.optJSONArray("creditCards") ?: JSONArray()
        val gc = o.optJSONArray("giftCards") ?: JSONArray()
        return VaultData(
            creditCards = (0 until cc.length()).map { i ->
                val c = cc.getJSONObject(i)
                CreditCard(
                    id = c.optString("id").ifEmpty { UUID.randomUUID().toString() },
                    bank = c.optString("bank"), name = c.optString("name"), holder = c.optString("holder"),
                    number = c.getString("number"),
                    expMonth = if (c.has("expMonth")) c.getInt("expMonth") else null,
                    expYear = if (c.has("expYear")) c.getInt("expYear") else null,
                    cvv = c.optString("cvv"), notes = c.optString("notes"), addedAt = c.optLong("addedAt"),
                    networkChoice = c.optString("network").takeIf { it.isNotEmpty() }
                        ?.let { n -> Network.entries.find { it.name == n } },
                    pinned = c.optBoolean("pinned"),
                    dueDay = if (c.has("dueDay")) c.getInt("dueDay").coerceIn(1, 31) else null,
                    remindDaysBefore = if (c.has("remindDaysBefore")) c.getInt("remindDaysBefore") else null,
                )
            },
            giftCards = (0 until gc.length()).map { i ->
                val g = gc.getJSONObject(i)
                GiftCard(
                    id = g.optString("id").ifEmpty { UUID.randomUUID().toString() },
                    brand = g.optString("brand"), cardNumber = g.getString("cardNumber"), pin = g.optString("pin"),
                    amount = if (g.has("amount")) g.getDouble("amount") else null,
                    expiry = g.optString("expiry").takeIf { it.isNotEmpty() }?.let(LocalDate::parse),
                    notes = g.optString("notes"), used = g.optBoolean("used"), addedAt = g.optLong("addedAt"),
                    pinned = g.optBoolean("pinned"),
                )
            },
        )
    }
}
