package com.wallet.expensetracker

import com.wallet.expensetracker.ui.formatRupees
import com.wallet.expensetracker.ui.toPaiseOrNull
import org.junit.Assert.*
import org.junit.Test

class MoneyFormatTest {
    @Test fun rupeesConvertToPaiseExactly() {
        assertEquals(12345L, "123.45".toPaiseOrNull())
        assertEquals(100L, "1".toPaiseOrNull())
        assertEquals(5L, "0.05".toPaiseOrNull())
    }

    @Test fun invalidAmountsAreRejected() {
        assertNull("0".toPaiseOrNull())
        assertNull("-5".toPaiseOrNull())
        assertNull("1.999".toPaiseOrNull())
        assertNull("abc".toPaiseOrNull())
        assertNull("".toPaiseOrNull())
    }

    @Test fun rupeesAreFormattedWithIndianGroupingAndPaise() {
        assertEquals("₹1,234.50", formatRupees(123450))
        assertEquals("₹0.05", formatRupees(5))
    }
}
