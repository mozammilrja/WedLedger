package com.wedledger.core.reporting

import com.wedledger.core.model.*
import java.io.OutputStream
import java.time.temporal.ChronoUnit
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Comma separated values for any program: UTF-8 with a mark so that Excel shows Hindi, numbers with a decimal point and
 * nothing else in them.
 */
object Csv {
    fun write(r: Report, out: OutputStream) {
        val w = out.writer(Charsets.UTF_8)
        w.write("\uFEFF")
        fun line(c: List<String>) {
            w.write(c.joinToString(",", postfix = "\r\n") { quote(it) })
        }
        line(listOf(r.title))
        r.about.forEach { line(listOf(it)) }
        line(listOf(r.made))
        for (p in r.parts) {
            w.write("\r\n")
            when (p) {
                is Part.Text -> line(listOf(safe(p.text)))
                is Part.Facts -> {
                    line(listOf(p.title))
                    p.rows.forEach { (n, c) -> line(listOf(safe(n), value(c, r.lang))) }
                }
                is Part.Table -> {
                    line(listOf(p.title))
                    line(p.columns.map { it.title })
                    p.rows.forEach { row -> line(row.map { value(it, r.lang) }) }
                    p.total?.let { t -> line(t.map { value(it, r.lang) }) }
                }
            }
        }
        w.flush()
    }

    private fun value(c: Cell, lang: Lang): String =
        when (c) {
            is Cell.Words -> safe(c.text)
            is Cell.Cash -> c.money?.plain()?.toPlainString().orEmpty()
            is Cell.Day -> c.date?.toString().orEmpty()
            is Cell.Count -> c.n?.toString().orEmpty()
            is Cell.Much -> c.text(lang)
            is Cell.Rate -> c.bp?.let { java.math.BigDecimal(it).movePointLeft(2).toPlainString() }.orEmpty()
        }

    /** A guest called "=1+1" must stay a name: spreadsheets run text that begins like a formula. */
    internal fun safe(s: String) = if (s.isNotEmpty() && s[0] in "=+-@\t\r") "'$s" else s

    private fun quote(s: String) =
        if (s.any { it == ',' || it == '"' || it == '\n' || it == '\r' }) "\"" + s.replace("\"", "\"\"") + "\"" else s
}

/**
 * A workbook in the open spreadsheet format, written without a library: one sheet for each report, real numbers and
 * dates, and lakhs and crores the Indian way.
 */
object Xlsx {
    fun write(reports: List<Report>, out: OutputStream) {
        require(reports.isNotEmpty())
        val names = names(reports.map { it.title })
        ZipOutputStream(out).let { z ->
            fun file(name: String, text: String) {
                z.putNextEntry(ZipEntry(name).apply { time = 315_532_800_000L })
                z.write(text.toByteArray())
                z.closeEntry()
            }
            file(
                "[Content_Types].xml",
                HEAD +
                    """<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types"><Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/><Default Extension="xml" ContentType="application/xml"/><Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/><Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/>""" +
                    names.indices.joinToString("") {
                        """<Override PartName="/xl/worksheets/sheet${it + 1}.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>"""
                    } +
                    "</Types>",
            )
            file(
                "_rels/.rels",
                HEAD +
                    """<Relationships xmlns="$REL"><Relationship Id="rId1" Type="$DOC/officeDocument" Target="xl/workbook.xml"/></Relationships>""",
            )
            file(
                "xl/workbook.xml",
                HEAD +
                    """<workbook xmlns="$MAIN" xmlns:r="$DOC"><sheets>""" +
                    names
                        .mapIndexed { i, n -> """<sheet name="${xml(n)}" sheetId="${i + 1}" r:id="rId${i + 1}"/>""" }
                        .joinToString("") +
                    "</sheets></workbook>",
            )
            file(
                "xl/_rels/workbook.xml.rels",
                HEAD +
                    """<Relationships xmlns="$REL">""" +
                    names.indices.joinToString("") {
                        """<Relationship Id="rId${it + 1}" Type="$DOC/worksheet" Target="worksheets/sheet${it + 1}.xml"/>"""
                    } +
                    """<Relationship Id="rId${names.size + 1}" Type="$DOC/styles" Target="styles.xml"/></Relationships>""",
            )
            file("xl/styles.xml", STYLES)
            reports.forEachIndexed { i, r -> file("xl/worksheets/sheet${i + 1}.xml", sheet(r)) }
            z.finish()
        }
    }

    private const val HEAD = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""" + "\n"
    private const val MAIN = "http://schemas.openxmlformats.org/spreadsheetml/2006/main"
    private const val DOC = "http://schemas.openxmlformats.org/officeDocument/2006/relationships"
    private const val REL = "http://schemas.openxmlformats.org/package/2006/relationships"
    // Styles by number: 0 plain, 1 title, 2 heading, 3 money, 4 date, 5 count, 6 bold, 7 bold money, 8 wrapped text, 9
    // percent.
    private const val RUPEES =
        """[&gt;=10000000]&quot;₹&quot;##\,##\,##\,##0.00;[&gt;=100000]&quot;₹&quot;##\,##\,##0.00;&quot;₹&quot;##,##0.00"""
    private const val STYLES =
        HEAD +
            """<styleSheet xmlns="$MAIN"><numFmts count="3"><numFmt numFmtId="164" formatCode="$RUPEES"/><numFmt numFmtId="165" formatCode="d\ mmm\ yyyy"/><numFmt numFmtId="166" formatCode="0.00&quot;%&quot;"/></numFmts><fonts count="3"><font><sz val="11"/><name val="Calibri"/></font><font><b/><sz val="15"/><name val="Calibri"/></font><font><b/><sz val="11"/><name val="Calibri"/></font></fonts><fills count="3"><fill><patternFill patternType="none"/></fill><fill><patternFill patternType="gray125"/></fill><fill><patternFill patternType="solid"><fgColor rgb="FFEBEBEF"/></patternFill></fill></fills><borders count="2"><border/><border><top style="thin"/></border></borders><cellStyleXfs count="1"><xf/></cellStyleXfs><cellXfs count="10"><xf/><xf fontId="1" applyFont="1"/><xf fontId="2" fillId="2" applyFont="1" applyFill="1" applyAlignment="1"><alignment wrapText="1" vertical="center"/></xf><xf numFmtId="164" applyNumberFormat="1"/><xf numFmtId="165" applyNumberFormat="1" applyAlignment="1"><alignment horizontal="left"/></xf><xf numFmtId="3" applyNumberFormat="1"/><xf fontId="2" borderId="1" applyFont="1" applyBorder="1"/><xf numFmtId="164" fontId="2" borderId="1" applyNumberFormat="1" applyFont="1" applyBorder="1"/><xf applyAlignment="1"><alignment wrapText="1" vertical="top"/></xf><xf numFmtId="166" applyNumberFormat="1"/></cellXfs></styleSheet>"""

    /** Excel allows 31 characters, no []:*?/\ and no name twice. */
    internal fun names(titles: List<String>): List<String> {
        val seen = HashSet<String>()
        return titles.map { t ->
            val base = t.map { if (it in "[]:*?/\\'") ' ' else it }.joinToString("").trim().take(28).ifBlank { "Sheet" }
            var n = base
            var i = 2
            while (!seen.add(n.lowercase())) n = "$base ${i++}"
            n
        }
    }

    private fun sheet(r: Report): String {
        val s = StringBuilder()
        var row = 0
        val wide = r.parts.filterIsInstance<Part.Table>().maxOfOrNull { it.columns.size } ?: 2
        fun line(cells: List<Pair<Cell, Int>>) {
            row++
            s.append("""<row r="$row">""")
            cells.forEachIndexed { i, (c, style) -> cell(s, address(i, row), c, style, r.lang) }
            s.append("</row>")
        }
        fun words(t: String, style: Int = 0) = line(listOf(Cell.Words(t) to style))
        words(r.title, 1)
        r.about.forEach { words(it) }
        words(r.made)
        var first = 0
        for (p in r.parts) {
            row++
            when (p) {
                is Part.Text -> words(p.text)
                is Part.Facts -> {
                    words(p.title, 6)
                    p.rows.forEach { (n, c) -> line(listOf(Cell.Words(n) to 0, c to 0)) }
                }
                is Part.Table -> {
                    words(p.title, 6)
                    line(p.columns.map { Cell.Words(it.title) to 2 })
                    if (first == 0) first = row
                    p.rows.forEach { l -> line(l.map { it to 0 }) }
                    p.total?.let { l -> line(l.map { it to 6 }) }
                }
            }
        }
        val widths =
            (0 until wide).joinToString("") { i ->
                val w =
                    r.parts
                        .filterIsInstance<Part.Table>()
                        .mapNotNull { t -> t.columns.getOrNull(i)?.weight }
                        .maxOrNull() ?: 1f
                """<col min="${i + 1}" max="${i + 1}" width="${(w * 16).coerceIn(10f, 60f)}" customWidth="1"/>"""
            }
        return HEAD +
            """<worksheet xmlns="$MAIN"><sheetViews><sheetView workbookViewId="0"${if (first > 0 && r.parts.count { it is Part.Table } == 1) """><pane ySplit="$first" topLeftCell="A${first + 1}" activePane="bottomLeft" state="frozen"/></sheetView>""" else "/>"}</sheetViews><cols>$widths</cols><sheetData>$s</sheetData></worksheet>"""
    }

    private fun cell(s: StringBuilder, at: String, c: Cell, style: Int, lang: Lang) {
        val bold = style == 6
        fun number(v: String, st: Int) {
            s.append("""<c r="$at" s="$st"><v>$v</v></c>""")
        }
        fun text(t: String) {
            if (t.isNotEmpty() || style != 0)
                s.append(
                    """<c r="$at" s="${if (style == 0) 8 else style}" t="inlineStr"><is><t xml:space="preserve">${xml(t)}</t></is></c>"""
                )
        }
        when (c) {
            is Cell.Words -> text(c.text)
            is Cell.Cash ->
                if (c.money == null) text(Format.UNKNOWN)
                else number(c.money.plain().toPlainString(), if (bold) 7 else 3)
            is Cell.Day ->
                if (c.date == null) text("") else number(ChronoUnit.DAYS.between(EPOCH, c.date).toString(), 4)
            is Cell.Count -> if (c.n == null) text(Format.UNKNOWN) else number(c.n.toString(), if (bold) 6 else 5)
            is Cell.Much -> text(c.text(lang))
            is Cell.Rate ->
                if (c.bp == null) text(Format.UNKNOWN)
                else number(java.math.BigDecimal(c.bp).movePointLeft(2).toPlainString(), 9)
        }
    }

    private val EPOCH = java.time.LocalDate.of(1899, 12, 30)

    internal fun address(column: Int, row: Int): String {
        var c = column
        var n = ""
        do {
            n = ('A' + c % 26) + n
            c = c / 26 - 1
        } while (c >= 0)
        return n + row
    }

    /** Characters XML doesn't allow at all would make the whole file unreadable. */
    internal fun xml(t: String) = buildString {
        for (ch in t) when {
            ch == '&' -> append("&amp;")
            ch == '<' -> append("&lt;")
            ch == '>' -> append("&gt;")
            ch == '"' -> append("&quot;")
            ch < ' ' && ch != '\t' && ch != '\n' && ch != '\r' -> append(' ')
            ch == '\uFFFE' || ch == '\uFFFF' -> append(' ')
            else -> append(ch)
        }
    }
}
