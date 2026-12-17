package com.captaintorch.vault.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

class DueDateTest {
    private fun card(day: Int?) = CreditCard(number = "4111111111111111", dueDay = day)

    @Test fun laterThisMonth() = assertEquals(LocalDate.of(2026, 12, 15), card(15).nextDue(LocalDate.of(2026, 12, 10)))
    @Test fun todayCounts() = assertEquals(LocalDate.of(2026, 12, 10), card(10).nextDue(LocalDate.of(2026, 12, 10)))
    @Test fun rollsToNextMonthAndYear() = assertEquals(LocalDate.of(2027, 1, 5), card(5).nextDue(LocalDate.of(2026, 12, 10)))
    @Test fun clampsToShortMonth() = assertEquals(LocalDate.of(2027, 2, 28), card(31).nextDue(LocalDate.of(2027, 2, 1)))
    @Test fun clampedDayThenNextMonthUsesFullDay() = assertEquals(LocalDate.of(2027, 3, 31), card(31).nextDue(LocalDate.of(2027, 3, 1)))
    @Test fun noDueDay() = assertNull(card(null).nextDue())

    @Test fun jsonRoundTripKeepsNewFields() {
        val c = CreditCard(number = "4111111111111111", pinned = true, dueDay = 18, remindDaysBefore = 3)
        val g = GiftCard(brand = "Amazon", cardNumber = "AQ12-3456", pin = "1234", pinned = true)
        val back = VaultJson.decode(VaultJson.encode(VaultData(listOf(c), listOf(g))))
        assertEquals(c, back.creditCards.single())
        assertEquals(g, back.giftCards.single())
    }
}
