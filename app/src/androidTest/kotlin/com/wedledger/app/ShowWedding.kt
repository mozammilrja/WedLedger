package com.wedledger.app

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.wedledger.core.model.rupees
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Proves nothing: leaves the made-up wedding in the app for looking around by hand. scripts/show.sh runs it. */
@RunWith(AndroidJUnit4::class)
class ShowWedding {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    @Test
    fun leaveItThere() {
        val r = Robot(rule).clean()
        r.madeUp().close()
        // All the examples together cost far more than the budget of the design.
        r.behind { ledger().setBudget("demo", "show", 7_500_000.rupees, 500_000.rupees) }
    }
}
