package com.example

import com.example.data.calculator.IpoPricingMath
import com.example.data.model.IpoGmpTrendPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class IpoPricingMathTest {

    @Test
    fun `parsePriceBand handles ranges, single prices, commas, and TBA`() {
        val range = IpoPricingMath.parsePriceBand("₹1,240 - ₹1,305 per equity share")
        assertTrue(range.isUsable)
        assertEquals(1240.0, range.lowerPriceInr, 0.01)
        assertEquals(1305.0, range.upperPriceInr, 0.01)
        assertEquals("₹1,240 – ₹1,305", range.displayBand)

        val fixed = IpoPricingMath.parsePriceBand("245")
        assertTrue(fixed.isUsable)
        assertTrue(fixed.isFixedPrice)
        assertEquals(245.0, fixed.upperPriceInr, 0.01)
        assertEquals("₹245", fixed.displayBand)

        val tba = IpoPricingMath.parsePriceBand("--")
        assertEquals(0.0, tba.upperPriceInr, 0.01)
        assertEquals("TBA", tba.displayBand)
    }

    @Test
    fun `extractPriceBandFromTexts recovers band from RSS snippets while ignoring issue size and face value`() {
        val snippets = listOf(
            "Acme Tech IPO of ₹500 crore opens Dec 18; face value ₹10 per share; price band fixed at Rs 310 to Rs 325 per share, lot size 46."
        )
        val parsed = IpoPricingMath.extractPriceBandFromTexts(snippets)
        assertTrue(parsed.isUsable)
        assertEquals(310.0, parsed.lowerPriceInr, 0.01)
        assertEquals(325.0, parsed.upperPriceInr, 0.01)
        assertEquals("₹310 – ₹325", parsed.displayBand)
    }

    @Test
    fun `extractSignedRupeeNumber parses negative currency strings and strips percentages`() {
        assertEquals(-15.0, IpoPricingMath.extractSignedRupeeNumber("-₹15 (-5.0%)") ?: Double.NaN, 0.01)
        assertEquals(45.0, IpoPricingMath.extractSignedRupeeNumber("+ ₹45 (+15.0%)") ?: Double.NaN, 0.01)
        assertNull(IpoPricingMath.extractSignedRupeeNumber("+15.0%"))
        assertNull(IpoPricingMath.extractSignedRupeeNumber("--"))
    }

    @Test
    fun `calculateGmpAndListingMath derives missing GMP percent, est listing price, and lot gain when website hides them`() {
        // Website stripped Est. Listing and % under SEBI rules: only Price Band & GMP ₹45 exist
        val math = IpoPricingMath.calculateGmpAndListingMath(
            lowerPriceInr = 285.0,
            upperPriceInr = 300.0,
            lotSize = 50,
            rawGmpInr = 45.0,
            rawGmpPct = null,
            rawEstListingInr = null
        )
        assertEquals(45.0, math.gmpInr ?: Double.NaN, 0.01)
        assertEquals(15.0, math.gmpPercent ?: Double.NaN, 0.01)
        assertEquals(330.0, math.estListingLowerInr ?: Double.NaN, 0.01)
        assertEquals(345.0, math.estListingUpperInr ?: Double.NaN, 0.01)
        assertEquals("₹330 – ₹345", math.estListingDisplay)
        assertEquals(2250.0, math.estLotGainInr ?: Double.NaN, 0.01)
        assertEquals("₹15,000", math.minRetailDisplay)
        assertEquals("+₹45 (+15.0%)", math.gmpDisplay)
        assertTrue(math.listingGainSummary.contains("+15.0%"))
        assertTrue(math.listingGainSummary.contains("+₹2,250/lot"))
    }

    @Test
    fun `calculateGmpAndListingMath derives GMP INR and percent when only Est Listing is present`() {
        val math = IpoPricingMath.calculateGmpAndListingMath(
            lowerPriceInr = 190.0,
            upperPriceInr = 200.0,
            lotSize = 75,
            rawGmpInr = null,
            rawGmpPct = null,
            rawEstListingInr = 250.0
        )
        assertEquals(50.0, math.gmpInr ?: Double.NaN, 0.01)
        assertEquals(25.0, math.gmpPercent ?: Double.NaN, 0.01)
        assertEquals(3750.0, math.estLotGainInr ?: Double.NaN, 0.01)
    }

    @Test
    fun `calculateGmpAndListingMath derives GMP INR when only percent is present`() {
        val math = IpoPricingMath.calculateGmpAndListingMath(
            lowerPriceInr = 400.0,
            upperPriceInr = 400.0,
            lotSize = 30,
            rawGmpInr = null,
            rawGmpPct = -10.0,
            rawEstListingInr = null
        )
        assertEquals(-40.0, math.gmpInr ?: Double.NaN, 0.01)
        assertEquals(-10.0, math.gmpPercent ?: Double.NaN, 0.01)
        assertEquals(360.0, math.estListingUpperInr ?: Double.NaN, 0.01)
        assertEquals(-1200.0, math.estLotGainInr ?: Double.NaN, 0.01)
    }

    @Test
    fun `backfillGmpTrendPoints populates stripped percent, est listing, and daily deltas`() {
        val raw = listOf(
            IpoGmpTrendPoint(dateLabel = "15 Dec", gmpInr = 20.0, gmpPercent = null, estimatedListingInr = null),
            IpoGmpTrendPoint(dateLabel = "16 Dec", gmpInr = 35.0, gmpPercent = null, estimatedListingInr = null),
            IpoGmpTrendPoint(dateLabel = "17 Dec", gmpInr = 30.0, gmpPercent = null, estimatedListingInr = null)
        )
        val backfilled = IpoPricingMath.backfillGmpTrendPoints(raw, upperPriceInr = 200.0)
        assertEquals(3, backfilled.size)
        assertEquals(10.0, backfilled[0].gmpPercent ?: Double.NaN, 0.01)
        assertEquals(220.0, backfilled[0].estimatedListingInr ?: Double.NaN, 0.01)
        assertEquals(0.0, backfilled[0].deltaInr, 0.01)

        assertEquals(17.5, backfilled[1].gmpPercent ?: Double.NaN, 0.01)
        assertEquals(235.0, backfilled[1].estimatedListingInr ?: Double.NaN, 0.01)
        assertEquals(15.0, backfilled[1].deltaInr, 0.01)

        assertNotNull(backfilled[2].gmpPercent)
        assertEquals(230.0, backfilled[2].estimatedListingInr ?: Double.NaN, 0.01)
        assertEquals(-5.0, backfilled[2].deltaInr, 0.01)
    }
}
