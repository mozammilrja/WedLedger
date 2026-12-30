package com.wedledger.app

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.wedledger.app.cloud.HAS_CLOUD
import com.wedledger.core.ui.Scr
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Opens every screen in the installed app through its real navigation: with no wedding at all, and with the made-up one
 * in the encrypted database. Writes down how long each took.
 */
@RunWith(AndroidJUnit4::class)
class EveryScreenTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    private val r by lazy { Robot(rule) }
    private val dir
        get() = File(r.app.filesDir, "check").apply { mkdirs() }

    private fun all(name: String, arg: (Scr) -> String?) {
        val bad = ArrayList<String>()
        val ms = StringBuilder()
        r.go(Scr.S021.takeIf { name != "empty" } ?: Scr.S017)
        val expected = Scr.entries.filter { HAS_CLOUD || !it.cloud }
        assertEquals(expected.toSet(), allScreens().known)
        for (s in expected) try {
            val from = System.nanoTime()
            r.go(s, arg(s))
            ms.append(s.id).append('\t').append((System.nanoTime() - from) / 1_000_000).append('\n')
        } catch (e: Throwable) {
            bad += "${s.id}: ${e.javaClass.simpleName} ${e.message?.take(200)}"
        }
        File(dir, "opened-$name.txt").writeText(ms.toString())
        assertEquals(emptyList<String>(), bad)
        assertEquals(expected.size, ms.lines().count { it.isNotBlank() })
    }

    @Test
    fun withoutAWedding() {
        r.clean()
        all("empty") { null }
    }

    @Test
    fun withAWedding() {
        r.clean()
        val w = r.madeUp()
        all("filled") { w.argument(it.name) }
        w.close()
        r.clean()
    }
}
