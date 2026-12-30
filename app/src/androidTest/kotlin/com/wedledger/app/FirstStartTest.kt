package com.wedledger.app

import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.wedledger.core.data.Prefs
import com.wedledger.core.localization.R
import com.wedledger.core.model.*
import com.wedledger.core.ui.Scr
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The first minutes with the app: twenty pages from the title to the own wedding, once in English and once in Hindi,
 * with and without a PIN.
 */
@RunWith(AndroidJUnit4::class)
class FirstStartTest {
    /** Runs before the window opens: an app that was just installed. */
    @get:Rule(order = 0)
    val installed =
        object : org.junit.rules.ExternalResource() {
            override fun before() {
                val c = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
                val door = dagger.hilt.android.EntryPointAccessors.fromApplication(c, TestDoor::class.java)
                kotlinx.coroutines.runBlocking {
                    for (w in door.database().records().listWedding()) door.setup().erase(w.id)
                    door.preferences().change { Prefs(lang = null, blockScreenshots = false) }
                }
                door.lock().pin.remove()
                door.lock().unlocked()
                if (android.os.Build.VERSION.SDK_INT >= 33)
                    c.getSystemService(android.app.LocaleManager::class.java).applicationLocales =
                        android.os.LocaleList.getEmptyLocaleList()
            }
        }
    @get:Rule(order = 1) val rule = createAndroidComposeRule<MainActivity>()
    private val r by lazy { Robot(rule) }

    private fun fresh() {
        r.at(Scr.S001)
    }

    private fun pin(p: String) {
        for (c in p) r.tap(c.toString())
    }

    @Test
    fun inEnglishWithAPin() {
        fresh()
        assertTrue(
            "nothing is there before the user makes it",
            r.behind { database().records().listWedding() }.isEmpty(),
        )
        r.tap(R.string.begin_your_wedding_ledger)
            .at(Scr.S002)
            .tap(R.string.next_financial_clarity)
            .at(Scr.S003)
            .tap(R.string.next_offline_privacy)
            .at(Scr.S004)
            .tap(R.string.choose_language)
            .at(Scr.S005)
            .tap(R.string.continue_to_theme)
            .at(Scr.S006)
            .tap(R.string._continue)
            .at(Scr.S007)
            .tap(R.string.set_up_offline_mode)
            .at(Scr.S008)
            .tap(R.string.continue_to_permissions)
            .at(Scr.S009)
        r.tap(R.string.allow_camera_access)
            .at(Scr.S010)
            .tap(R.string.allow_microphone_access)
            .at(Scr.S011)
            .tap(R.string.enable_local_reminders)
            .at(Scr.S012)
            .tap(R.string.continue_to_pin_security)
            .at(Scr.S013)
        rule.onNodeWithContentDescription(r.s(R.string.clear)).assertIsNotEnabled()
        rule.onNodeWithContentDescription(r.s(R.string.delete_last_digit)).assertIsNotEnabled()
        pin("19")
        r.tap(R.string.delete_last_digit)
        pin("234")
        r.see(r.s(R.string.err_pin_weak))
        r.tap(R.string.clear)
        pin("2580")
        r.tap(R.string._continue).at(Scr.S014)
        pin("2581")
        r.see(r.s(R.string.err_pin_mismatch))
        r.tap(R.string.clear)
        pin("2580")
        r.tap(R.string.save_and_continue)
        r.at(Scr.S016)
        r.tap(R.string.n1_min).tap(R.string.create_your_first_wedding).at(Scr.S017)
        r.tap(R.string.set_wedding_dates).see(r.s(R.string.partner_1))
        r.at(Scr.S017)
        r.type(R.string.partner_1, "Aarav")
            .type(R.string.partner_2, "Meera")
            .tap(R.string.joint)
            .tap(R.string.set_wedding_dates)
            .at(Scr.S018)
            .tap(R.string.date_not_fixed_yet)
            .at(Scr.S019)
            .tap(R.string.create_wedding)
            .at(Scr.S020)
            .tap(R.string.open_home_dashboard)
            .at(Scr.S039)
        val b = r.books
        assertEquals("Aarav & Meera", b.wedding.title)
        assertNull("unknown is not zero", b.budget)
        assertNull(b.wedding.startDate)
        assertTrue(r.door.lock().pin.isSet)
        assertFalse(
            "the PIN is stored nowhere as typed",
            r.app.filesDir.parentFile!!
                .walkTopDown()
                .filter { it.isFile && it.length() < 2_000_000 }
                .any { "2580" in it.readText(Charsets.ISO_8859_1) && it.name.contains("pin", true) },
        )
    }

    @Test
    fun inHindiWithoutAPin() {
        fresh()
        r.tap(R.string.begin_your_wedding_ledger)
            .at(Scr.S002)
            .tap(R.string.skip_introduction)
            .at(Scr.S005)
            .open("हिन्दी (Hindi)")
        r.lang = Lang.HI
        r.see(r.s(R.string.continue_to_theme))
        r.tap(R.string.continue_to_theme).at(Scr.S006).open(r.s(R.string.dark_mode))
        r.tap(R.string._continue)
            .at(Scr.S007)
            .tap(R.string.set_up_offline_mode)
            .at(Scr.S008)
            .tap(R.string.continue_to_permissions)
            .at(Scr.S009)
            .tap(R.string.allow_camera_access)
            .at(Scr.S010)
            .tap(R.string.allow_microphone_access)
            .at(Scr.S011)
            .tap(R.string.enable_local_reminders)
            .at(Scr.S012)
            .tap(R.string.continue_to_pin_security)
            .at(Scr.S013)
            .tap(R.string.without_a_pin)
            .at(Scr.S016)
            .tap(R.string.create_your_first_wedding)
            .at(Scr.S017)
        r.type(R.string.partner_1, "आरव")
            .type(R.string.partner_2, "मीरा")
            .tap(R.string.bride_side)
            .tap(R.string.set_wedding_dates)
            .at(Scr.S018)
            .tap(R.string.date_not_fixed_yet)
            .at(Scr.S019)
            .type(R.string.total_wedding_budget, "१५०००००")
            .tap(R.string.create_wedding)
            .at(Scr.S020)
        r.picture("first-start-hindi")
        val b = r.books
        assertEquals("आरव & मीरा", b.wedding.title)
        assertEquals(1_500_000.rupees, b.budget)
        assertEquals(Mode.BRIDE, b.wedding.mode)
        assertFalse(r.door.lock().pin.isSet)
        r.lang = Lang.EN
        r.clean()
    }
}
