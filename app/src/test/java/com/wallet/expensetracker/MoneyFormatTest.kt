package com.wallet.expensetracker

import com.wallet.expensetracker.ui.toPaiseOrNull
import org.junit.Assert.*
import org.junit.Test

class MoneyFormatTest {
    @Test fun rupeesConvertToPaiseExactly() {
        assertEquals(12345L, "123.45".toPaiseOrNull())
        assertEquals(100L, "1".toPaiseOrNull())
    }
    @Test fun invalidAmountsAreRejected() {
        assertNull("0".toPaiseOrNull())
        assertNull("-5".toPaiseOrNull())
        assertNull("1.999".toPaiseOrNull())
        assertNull("abc".toPaiseOrNull())
    }
}
