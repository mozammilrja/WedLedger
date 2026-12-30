package com.wedledger.app

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.wedledger.core.localization.R
import com.wedledger.core.ui.Scr
import org.junit.Rule
import org.junit.Test

/**
 * Two selection lists one after the other, with the keyboard open. When the first one closes, the keyboard comes back
 * at a moment nobody can foretell and covers the second. That made a scenario fail now and then.
 */
class TapWhileKeyboardTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    @Test
    fun theSecondListOpensEveryTime() {
        val r = Robot(rule)
        r.clean().wedding("Aarav", "Meera", R.string.joint, "2000000", "500")
        for (i in 1..20) {
            r.go(Scr.S081)
            r.type(R.string.expense_amount, "60000").type(R.string.description, "Sherwani")
            r.pick(R.string.category, "Clothing & attire")
            Thread.sleep(if (i % 3 == 0) 0L else i * 23L % 300)
            r.pick(R.string.whose_expense, r.s(R.string.grooms_side))
            android.util.Log.i("WLTAP", "round $i")
        }
    }
}
