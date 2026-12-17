package com.captaintorch.vault.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CardCatalogTest {
    @Test fun aliasFindsBank() {
        assertEquals("HDFC Bank", CardCatalog.issuerFor("hdfc")?.name)
        assertEquals("American Express", CardCatalog.banks("amex").first())
    }

    @Test fun cardsOfKnownBank() {
        val hits = CardCatalog.cards("HDFC Bank", "reg").map { it.card }
        assertEquals("Regalia Gold", hits.first())
        assertTrue("Infinia" in CardCatalog.cards("HDFC", "").map { it.card })
    }

    @Test fun cardSearchAcrossBanksFillsBank() {
        val hit = CardCatalog.cards("", "Eterna").first()
        assertEquals("Eterna", hit.card)
        assertEquals("Bank of Baroda (BOBCARD)", hit.bank)
    }

    @Test fun noDuplicateCardsWithinABank() {
        CardCatalog.issuers.forEach { i ->
            val dups = i.cards.groupBy { it.lowercase() }.filter { it.value.size > 1 }.keys
            assertTrue("${i.name} has duplicates $dups", dups.isEmpty())
        }
        println("Catalog: ${CardCatalog.issuers.size} issuers, ${CardCatalog.totalCards} cards")
    }
}
