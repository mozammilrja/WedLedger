package com.wedledger.feature.settings

import android.content.Context
import android.content.pm.PackageManager
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.wedledger.core.database.WedLedgerDatabase
import com.wedledger.core.designsystem.*
import com.wedledger.core.localization.R
import com.wedledger.core.ui.*
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * A short guide: a few steps in both languages, and the page on which they are done. The steps of one guide stand in
 * one text, separated by ¶.
 */
private enum class Guide(val icon: String, val title: Int, val steps: Int, val to: Scr) {
    BEGIN(Sym.Flag, R.string.guide_begin, R.string.guide_begin_steps, Scr.S030),
    SIDE(Sym.VisibilityOff, R.string.guide_side, R.string.guide_side_steps, Scr.S290),
    EXPENSE(Sym.ReceiptLong, R.string.guide_expense, R.string.guide_expense_steps, Scr.S081),
    SCAN(Sym.DocumentScanner, R.string.guide_scan, R.string.guide_scan_steps, Scr.S301),
    VENDOR(Sym.Storefront, R.string.guide_vendor, R.string.guide_vendor_steps, Scr.S116),
    GROCERY(Sym.ShoppingBasket, R.string.guide_grocery, R.string.guide_grocery_steps, Scr.G01),
    COOK(Sym.Restaurant, R.string.guide_cook, R.string.guide_cook_steps, Scr.C01),
    GUESTS(Sym.Group, R.string.guide_guests, R.string.guide_guests_steps, Scr.S141),
    GIFTS(Sym.Redeem, R.string.guide_gifts, R.string.guide_gifts_steps, Scr.S221),
    FAMILY(Sym.Groups, R.string.guide_family, R.string.guide_family_steps, Scr.S230),
    MAHR(Sym.Lock, R.string.guide_mahr, R.string.guide_mahr_steps, Scr.S357),
    BACKUP(Sym.EnhancedEncryption, R.string.guide_backup, R.string.guide_backup_steps, Scr.S294),
}

@Composable
internal fun Help(arg: String?) {
    val go = LocalGo.current
    val one = Guide.entries.find { it.name == arg }
    if (one != null) return Reading(one)
    val f = rememberForm("help") { emptyMap() }
    val q = f["q"].trim()
    val texts = LocalTexts.current
    val l =
        remember(q, texts) {
            Guide.entries.filter { g ->
                q.isEmpty() || texts.getString(g.title).contains(q, true) || texts.getString(g.steps).contains(q, true)
            }
        }
    Page(Scr.S299) {
        block {
            Figure(
                t(R.string.bilingual_offline_handbook),
                t(R.string.guides_n, Guide.entries.size),
                t(R.string.help_note),
            )
        }
        block { f.Text("q", null, hint = t(R.string.search_guides), last = true) }
        if (l.isEmpty())
            block { Empty(Sym.SearchOff, t(R.string.no_matches), t(R.string.other_words_note), actionIcon = null) }
        else
            rows(l, { it.name }) { g ->
                val n = steps(g).size
                Line(
                    t(g.title),
                    t(R.string.steps_n, n),
                    icon = g.icon,
                    iconTone = Tone.SOFT,
                    plainSub = true,
                    arrow = true,
                    onClick = { go(Scr.S299, g.name) },
                )
            }
        block { Note(t(R.string.no_support_line_note), Sym.Info) }
    }
}

@Composable private fun steps(g: Guide) = t(g.steps).split('¶').map { it.trim() }

@Composable
private fun Reading(g: Guide) {
    val go = LocalGo.current
    val next = Guide.entries.getOrNull(g.ordinal + 1)
    Page(Scr.S299, bottom = { MainButton(t(R.string.open_the_page), { go(g.to) }, icon = g.icon) }) {
        block { Heading(t(g.title), t(R.string.guide_n_of, g.ordinal + 1, Guide.entries.size)) }
        block {
            val l = steps(g)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                l.forEachIndexed { i, s ->
                    Panel(padding = PaddingValues(12.dp)) {
                        Beside(gap = 12.dp, align = Alignment.Top) {
                            Box(
                                Modifier.defaultMinSize(28.dp, 28.dp)
                                    .background(Wl.color.tone, Radius.pill)
                                    .padding(horizontal = 8.dp),
                                Alignment.Center,
                            ) {
                                Txt("${i + 1}", Wl.type.labelL)
                            }
                            Txt(s, Wl.type.bodyL, modifier = Modifier.weight(1f).padding(top = 2.dp))
                        }
                    }
                }
            }
        }
        if (next != null)
            block {
                Rows({
                    Line(
                        t(next.title),
                        t(R.string.next_guide),
                        plainSub = true,
                        icon = next.icon,
                        iconTone = Tone.SOFT,
                        arrow = true,
                        onClick = { go.instead(Scr.S299, next.name) },
                    )
                })
            }
    }
}

@Serializable
private data class Library(
    val group: String = "",
    val name: String,
    val version: String = "",
    val licence: String,
    val url: String = "",
)

@Serializable private data class Licences(val libraries: List<Library>, val fonts: List<Library>)

private fun Context.raw(id: Int) = resources.openRawResource(id).bufferedReader().use { it.readText() }

/**
 * These texts were broken into lines for wide paper. Lines that belong to one sentence are joined; headings, rules and
 * list entries stay on their own.
 */
private fun flow(p: String): String {
    val l = p.trim('\n').lines().map { it.trim() }.filter { it.isNotEmpty() }
    return buildString {
        l.forEachIndexed { i, x ->
            if (i > 0)
                append(
                    if (
                        l[i - 1].length < 56 ||
                            l[i - 1].startsWith("--") ||
                            x.first() in "*-•(" ||
                            Regex("""\d+[.)] .*""").matches(x) ||
                            x.startsWith("Copyright")
                    )
                        '\n'
                    else ' '
                )
            append(x)
        }
    }
}

/** [of]: the library they belong to, when only one edition of the app contains it. */
private class Terms(val key: String, val name: String, val file: Int, val of: String? = null)

private val TERMS =
    listOf(
        Terms("apache", "Apache License 2.0", com.wedledger.feature.settings.R.raw.licence_apache),
        Terms("ofl", "SIL Open Font License 1.1", com.wedledger.feature.settings.R.raw.licence_ofl),
        Terms("sqlcipher", "BSD · SQLCipher", com.wedledger.feature.settings.R.raw.licence_sqlcipher),
        Terms("protobuf", "BSD · Protocol Buffers", com.wedledger.feature.settings.R.raw.licence_protobuf),
        Terms(
            "checker",
            "MIT · Checker Framework",
            com.wedledger.feature.settings.R.raw.licence_checker,
            "org.checkerframework:checker-qual",
        ),
        Terms("re2j", "BSD · RE2/J", com.wedledger.feature.settings.R.raw.licence_re2j, "com.google.re2j:re2j"),
        Terms(
            "sniffer",
            "MIT · Animal Sniffer",
            com.wedledger.feature.settings.R.raw.licence_sniffer,
            "org.codehaus.mojo:animal-sniffer-annotations",
        ),
    )

/** Terms that their owners only publish on the web. They open in the browser and only when tapped. */
private val ONLINE =
    listOf(
        Triple("Google ML Kit", "https://developers.google.com/ml-kit/terms", null),
        Triple("Android SDK", "https://developer.android.com/studio/terms", null),
        Triple(
            "Google Play Core",
            "https://developer.android.com/guide/playcore/license",
            "com.google.android.play:core-common",
        ),
        Triple(
            "Play Integrity",
            "https://developer.android.com/google/play/integrity/overview#tos",
            "com.google.android.play:integrity",
        ),
    )

@Composable
internal fun About(arg: String?) {
    when {
        arg == "privacy" -> Policy()
        arg == "licences" -> Libraries()
        arg?.startsWith("t:") == true -> License(arg.drop(2))
        else -> Versions()
    }
}

@Composable
private fun Versions() {
    val go = LocalGo.current
    val c = LocalContext.current
    val a = LocalActions.current
    val shell = LocalShell.current
    val info = remember { c.packageManager.getPackageInfo(c.packageName, PackageManager.GET_PERMISSIONS) }
    val online = "android.permission.INTERNET" in info.requestedPermissions.orEmpty()
    val b = books()
    val copied = t(R.string.copied)
    val version = info.versionName.orEmpty()
    val facts =
        "WedLedger $version (${info.longVersionCode}) · Android ${android.os.Build.VERSION.RELEASE} · ${WedLedgerDatabase.VERSION}"
    Page(Scr.S300) {
        block { Figure(t(R.string.universal_wedding_os), "v$version", t(R.string.about_note)) }
        block {
            Rows(
                {
                    Line(
                        t(R.string.privacy_and_offline_data_policy),
                        tag = t(R.string.local_first),
                        tagTone = Tone.GOOD,
                        onClick = { go(Scr.S300, "privacy") },
                    )
                },
                { Line(t(R.string.open_source_licenses), arrow = true, onClick = { go(Scr.S300, "licences") }) },
                { Line(t(R.string.schema_and_audit_version), value = "WL-${WedLedgerDatabase.VERSION}") },
            )
        }
        // Asked from Android at this moment, so it can't be a promise that a later version forgets.
        block {
            Rows(
                {
                    Line(
                        t(R.string.internet_access),
                        t(if (online) R.string.internet_asked_note else R.string.internet_impossible_note),
                        plainSub = true,
                        tag = t(if (online) R.string.asked_for else R.string.none),
                        tagTone = if (online) Tone.PLAIN else Tone.GOOD,
                    )
                },
                if (b != null)
                    ({
                        Line(
                            t(R.string.the_books_add_up),
                            t(R.string.books_checked_note),
                            plainSub = true,
                            tag = t(if (b.isSound) R.string.verified else R.string.doesnt_add),
                            tagTone = if (b.isSound) Tone.GOOD else Tone.BAD,
                            onClick = { go(Scr.S099) },
                        )
                    })
                else null,
            )
        }
        block {
            Rows({
                Line(
                    t(R.string.copy_version_details),
                    facts,
                    icon = Sym.ContentCopy,
                    iconTone = Tone.SOFT,
                    plainSub = true,
                    onClick = {
                        a.copy(facts)
                        shell.say(copied)
                    },
                )
            })
        }
        block { Note(t(R.string.not_advice_note), Sym.Info) }
    }
}

@Composable
private fun Policy() =
    Page(Scr.S300) {
        block { Heading(t(R.string.privacy_and_offline_data_policy), t(R.string.short_and_complete)) }
        block {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                for ((i, n, x) in
                    listOf(
                        Triple(Sym.WifiOff, R.string.policy_offline, R.string.policy_offline_note),
                        Triple(Sym.ShieldLock, R.string.policy_encrypted, R.string.policy_encrypted_note),
                        Triple(Sym.Visibility, R.string.policy_permissions, R.string.policy_permissions_note),
                        Triple(Sym.Share, R.string.policy_leaving, R.string.policy_leaving_note),
                        Triple(Sym.Badge, R.string.policy_others, R.string.policy_others_note),
                        Triple(Sym.Delete, R.string.policy_deleting, R.string.policy_deleting_note),
                    )) Panel {
                    Beside(gap = 12.dp, align = Alignment.Top) {
                        Icon(i, 20.dp, Wl.color.soft)
                        Column(Modifier.weight(1f), Arrangement.spacedBy(4.dp)) {
                            Txt(t(n), Wl.type.labelL)
                            Txt(t(x), Wl.type.body, Wl.color.soft)
                        }
                    }
                }
            }
        }
    }

@Composable
private fun Libraries() {
    val go = LocalGo.current
    val c = LocalContext.current
    val all = remember {
        Json { ignoreUnknownKeys = true }
            .decodeFromString(Licences.serializer(), c.raw(com.wedledger.feature.settings.R.raw.licences))
    }
    fun has(library: String?) = library == null || all.libraries.any { it.group + ":" + it.name == library }
    Page(Scr.S300) {
        block { Heading(t(R.string.open_source_licenses), t(R.string.libraries_n, all.libraries.size)) }
        block {
            Rows(
                *TERMS.filter { has(it.of) }
                    .map { x -> @Composable { Line(x.name, arrow = true, onClick = { go(Scr.S300, "t:" + x.key) }) } }
                    .toTypedArray()
            )
        }
        block(gap = 8) { SectionTitle(t(R.string.fonts_and_icons)) }
        rows(all.fonts, { "f" + it.name }) { Line(it.name, it.url, plainSub = true, value = it.licence) }
        block(gap = 8) { SectionTitle(t(R.string.libraries)) }
        rows(all.libraries, { it.group + it.name }) {
            Line(it.name, it.group + " · " + it.version, plainSub = true, value = it.licence)
        }
        block(gap = 8) { SectionTitle(t(R.string.terms_on_the_web)) }
        block {
            val a = LocalActions.current
            Rows(
                *ONLINE.filter { has(it.third) }
                    .map { (n, u) ->
                        @Composable {
                            Line(
                                n,
                                u,
                                plainSub = true,
                                arrow = true,
                                onClick = {
                                    a.system(
                                        android.content.Intent(
                                            android.content.Intent.ACTION_VIEW,
                                            android.net.Uri.parse(u),
                                        )
                                    )
                                },
                            )
                        }
                    }
                    .toTypedArray()
            )
        }
        block { Txt(t(R.string.terms_on_the_web_note), Wl.type.label, Wl.color.soft) }
    }
}

@Composable
private fun License(key: String) {
    val c = LocalContext.current
    val x = TERMS.find { it.key == key } ?: TERMS.first()
    val parts =
        remember(x) {
            c.raw(x.file).split(Regex("\n\\s*\n")).filter { it.isNotBlank() }.map(::flow).withIndex().toList()
        }
    Page(Scr.S300) {
        block { Heading(x.name, t(R.string.open_source_licenses)) }
        for ((i, p) in parts) block(key = i, gap = 12) { Txt(p, Wl.type.label, Wl.color.soft) }
    }
}
