package com.captaintorch.vault.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CardDesignsTest {
    @Test fun everyCatalogCardHasADesign() {
        CardCatalog.issuers.filter { it.name != "Other" }.forEach { i ->
            i.cards.forEach { c -> assertNotNull("${i.name} $c", CardDesigns.forCard(i.name, c)) }
        }
        println("Exact designs: ${CardDesigns.exactCount}")
    }

    @Test fun aliasAndCaseStillFindExactDesign() {
        assertEquals(CardDesigns.forCard("HDFC Bank", "Regalia Gold"), CardDesigns.forCard("hdfc", "regalia gold"))
    }

    @Test fun tiersAndLightness() {
        assertTrue(CardDesigns.forCard("Kotak", "White")!!.isLight)
        assertFalse(CardDesigns.forCard("HDFC", "Infinia")!!.isLight)
        assertTrue(CardDesigns.forCard("Canara Bank", "Visa Gold")!!.isLight) // gold tier
        assertNull(CardDesigns.forCard("Some Bank", "Card"))
    }
}
