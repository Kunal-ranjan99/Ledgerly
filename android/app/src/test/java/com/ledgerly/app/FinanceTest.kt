package com.ledgerly.app

import org.junit.Assert.*
import org.junit.Test

class FinanceTest {
    @Test fun exactPaiseAvoidFloatingPointLoss(){assertEquals(1001L,moneyInput("10.01"));assertEquals(29L,moneyInput("0.29"));assertEquals(123456789012L,moneyInput("1234567890.12"))}
    @Test fun rejectsRoundingNegativeAndScientificNotation(){listOf("1.001","-2","1e3","NaN","1,000","0","", "999999999999999999999").forEach{value->assertThrows(IllegalArgumentException::class.java){moneyInput(value)}}}
    @Test fun zeroAllowedOnlyForAllocations(){assertEquals(0L,moneyInput("0",true));assertEquals(100_000_000_000_000L,moneyInput("1000000000000"));assertThrows(IllegalArgumentException::class.java){moneyInput("1000000000000.01")}}
    @Test fun datesRejectImpossibleAndFutureFinancialEntries(){assertEquals("2024-02-29",dateInput("2024-02-29"));assertThrows(IllegalArgumentException::class.java){dateInput("2024-02-30")};assertThrows(IllegalArgumentException::class.java){dateInput("2999-01-01")};assertEquals("2999-01-01",dateInput("2999-01-01",true))}
}
