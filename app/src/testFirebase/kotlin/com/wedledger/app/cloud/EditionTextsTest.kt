package com.wedledger.app.cloud

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.wedledger.core.localization.R
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** The offline edition promises that it can't send anything. This edition must not repeat that promise. */
@RunWith(AndroidJUnit4::class)
@Config(application = android.app.Application::class)
class EditionTextsTest {
    private fun says(language: String) {
        val c = ApplicationProvider.getApplicationContext<Context>()
        val policy = c.getString(R.string.policy_offline_note)
        assertTrue("$language: $policy", "Google Firebase" in policy)
        // Every text that speaks of the edition is replaced, in this language too.
        for (id in listOf(R.string.policy_offline, R.string.no_account_creation_no_mandatory_internet)) {
            val hindi = c.getString(id).any { it in 'ऀ'..'ॿ' }
            assertTrue("$language: ${c.getString(id)}", hindi == (language == "hi"))
        }
    }

    @Test fun english() = says("en")

    @Test @Config(application = android.app.Application::class, qualifiers = "hi") fun hindi() = says("hi")
}
