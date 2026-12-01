package com.alisttracker.data

import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * A tiny .xlsx writer (no library needed): styled header row, zebra rows, frozen header,
 * filters, column widths, dates and $ amounts as real Excel values, and a few formulas.
 */
object Xlsx {
    // Style ids, matching the cellXfs list in styles.xml below.
    const val S_DEFAULT = 0
    const val S_HEADER = 1
    const val S_TEXT = 2
    const val S_TEXT_ALT = 3
    const val S_DATE = 4
    const val S_DATE_ALT = 5
    const val S_MONEY = 6
    const val S_MONEY_ALT = 7
    const val S_PILL = 8
    const val S_CENTER = 9
    const val S_CENTER_ALT = 10
    const val S_TITLE = 11
    const val S_NOTE = 12
    const val S_LABEL = 13
    const val S_MONEY_BOLD = 14
    const val S_INT = 15
    const val S_INT_ALT = 16
    const val S_SEC = 17
    const val S_BOLD = 18
    const val S_DEC = 19

    /** value: null (empty), String, Number, or Date (a LocalDate). formula: optional, with value as the cached result. */
    class Cell(val value: Any?, val style: Int = S_TEXT, val formula: String? = null)

    /** A column chart. Refs look like Dashboard!$E$4:$E$9. Anchors are zero-based cell positions (column, row). */
    class Chart(
        val title: String,
        val catRef: String,
        val series: List<Series>,
        val fromCol: Int, val fromRow: Int, val toCol: Int, val toRow: Int,
        val horizontal: Boolean = false
    )
    class Series(val nameRef: String?, val valRef: String, val color: String)

    class Sheet(
        val name: String,
        val widths: List<Double>,
        val rows: List<List<Cell>>,
        val freezeHeader: Boolean = true,
        val filter: Boolean = true,
        val showGrid: Boolean = true,
        val charts: List<Chart> = emptyList()
    )

    private fun esc(s: String): String {
        val sb = StringBuilder(s.length + 8)
        for (ch in s) {
            when {
                ch == '&' -> sb.append("&amp;")
                ch == '<' -> sb.append("&lt;")
                ch == '>' -> sb.append("&gt;")
                ch == '"' -> sb.append("&quot;")
                ch == '\n' || ch == '\t' || ch == '\r' || ch.code >= 0x20 -> sb.append(ch)
                else -> {}
            }
        }
        return sb.toString()
    }

    private fun colName(i: Int): String {
        var n = i + 1
        val sb = StringBuilder()
        while (n > 0) { val r = (n - 1) % 26; sb.insert(0, ('A' + r)); n = (n - 1) / 26 }
        return sb.toString()
    }

    private fun cellXml(ref: String, c: Cell): String {
        val v = c.value
        val f = if (c.formula != null) "<f>${esc(c.formula)}</f>" else ""
        return when {
            v == null && c.formula == null -> "<c r=\"$ref\" s=\"${c.style}\"/>"
            v is java.time.LocalDate -> "<c r=\"$ref\" s=\"${c.style}\"><v>${v.toEpochDay() + 25569}</v></c>"
            v is Number -> "<c r=\"$ref\" s=\"${c.style}\">$f<v>${if (v is Double || v is Float) java.lang.String.format(java.util.Locale.US, "%.2f", v.toDouble()) else v.toString()}</v></c>"
            c.formula != null -> "<c r=\"$ref\" s=\"${c.style}\" t=\"str\">$f<v>${esc(v?.toString() ?: "")}</v></c>"
            else -> "<c r=\"$ref\" s=\"${c.style}\" t=\"inlineStr\"><is><t xml:space=\"preserve\">${esc(v.toString())}</t></is></c>"
        }
    }

    private fun sheetXml(s: Sheet): String {
        val sb = StringBuilder()
        sb.append("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>")
        sb.append("<worksheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\" xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\">")
        sb.append("<sheetViews><sheetView workbookViewId=\"0\"${if (s.showGrid) "" else " showGridLines=\"0\""}>")
        if (s.freezeHeader) sb.append("<pane ySplit=\"1\" topLeftCell=\"A2\" activePane=\"bottomLeft\" state=\"frozen\"/>")
        sb.append("</sheetView></sheetViews>")
        sb.append("<sheetFormatPr defaultRowHeight=\"15\"/>")
        sb.append("<cols>")
        s.widths.forEachIndexed { i, w -> sb.append("<col min=\"${i + 1}\" max=\"${i + 1}\" width=\"$w\" customWidth=\"1\"/>") }
        sb.append("</cols><sheetData>")
        s.rows.forEachIndexed { r, row ->
            sb.append("<row r=\"${r + 1}\">")
            row.forEachIndexed { c, cell -> sb.append(cellXml("${colName(c)}${r + 1}", cell)) }
            sb.append("</row>")
        }
        sb.append("</sheetData>")
        if (s.filter && s.rows.isNotEmpty() && s.rows[0].isNotEmpty())
            sb.append("<autoFilter ref=\"A1:${colName(s.rows[0].size - 1)}${s.rows.size}\"/>")
        if (s.charts.isNotEmpty()) sb.append("<drawing r:id=\"rId1\"/>")
        sb.append("</worksheet>")
        return sb.toString()
    }

    private const val STYLES = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
<numFmts count="2"><numFmt numFmtId="164" formatCode="mmm\ d&quot;, &quot;yyyy"/><numFmt numFmtId="165" formatCode="\$#,##0.00"/></numFmts>
<fonts count="5">
<font><sz val="10"/><name val="Arial"/></font>
<font><b/><sz val="10"/><color rgb="FFFFFFFF"/><name val="Arial"/></font>
<font><b/><sz val="16"/><color rgb="FF9C3134"/><name val="Arial"/></font>
<font><sz val="10"/><color rgb="FF555555"/><name val="Arial"/></font>
<font><b/><sz val="10"/><name val="Arial"/></font>
</fonts>
<fills count="4">
<fill><patternFill patternType="none"/></fill>
<fill><patternFill patternType="gray125"/></fill>
<fill><patternFill patternType="solid"><fgColor rgb="FF9C3134"/><bgColor indexed="64"/></patternFill></fill>
<fill><patternFill patternType="solid"><fgColor rgb="FFEDEEF6"/><bgColor indexed="64"/></patternFill></fill>
</fills>
<borders count="1"><border><left/><right/><top/><bottom/><diagonal/></border></borders>
<cellStyleXfs count="1"><xf numFmtId="0" fontId="0" fillId="0" borderId="0"/></cellStyleXfs>
<cellXfs count="20">
<xf numFmtId="0" fontId="0" fillId="0" borderId="0" xfId="0"/>
<xf numFmtId="0" fontId="1" fillId="2" borderId="0" xfId="0" applyFont="1" applyFill="1" applyAlignment="1"><alignment horizontal="center" vertical="center"/></xf>
<xf numFmtId="0" fontId="0" fillId="0" borderId="0" xfId="0" applyAlignment="1"><alignment vertical="center"/></xf>
<xf numFmtId="0" fontId="0" fillId="3" borderId="0" xfId="0" applyFill="1" applyAlignment="1"><alignment vertical="center"/></xf>
<xf numFmtId="164" fontId="0" fillId="0" borderId="0" xfId="0" applyNumberFormat="1" applyAlignment="1"><alignment horizontal="left" vertical="center"/></xf>
<xf numFmtId="164" fontId="0" fillId="3" borderId="0" xfId="0" applyNumberFormat="1" applyFill="1" applyAlignment="1"><alignment horizontal="left" vertical="center"/></xf>
<xf numFmtId="165" fontId="0" fillId="0" borderId="0" xfId="0" applyNumberFormat="1" applyAlignment="1"><alignment vertical="center"/></xf>
<xf numFmtId="165" fontId="0" fillId="3" borderId="0" xfId="0" applyNumberFormat="1" applyFill="1" applyAlignment="1"><alignment vertical="center"/></xf>
<xf numFmtId="0" fontId="1" fillId="2" borderId="0" xfId="0" applyFont="1" applyFill="1" applyAlignment="1"><alignment horizontal="center" vertical="center"/></xf>
<xf numFmtId="0" fontId="0" fillId="0" borderId="0" xfId="0" applyAlignment="1"><alignment horizontal="center" vertical="center"/></xf>
<xf numFmtId="0" fontId="0" fillId="3" borderId="0" xfId="0" applyFill="1" applyAlignment="1"><alignment horizontal="center" vertical="center"/></xf>
<xf numFmtId="0" fontId="2" fillId="0" borderId="0" xfId="0" applyFont="1"/>
<xf numFmtId="0" fontId="3" fillId="0" borderId="0" xfId="0" applyFont="1"/>
<xf numFmtId="0" fontId="4" fillId="3" borderId="0" xfId="0" applyFont="1" applyFill="1"/>
<xf numFmtId="165" fontId="4" fillId="0" borderId="0" xfId="0" applyFont="1" applyNumberFormat="1"/>
<xf numFmtId="1" fontId="0" fillId="0" borderId="0" xfId="0" applyNumberFormat="1" applyAlignment="1"><alignment horizontal="center" vertical="center"/></xf>
<xf numFmtId="1" fontId="0" fillId="3" borderId="0" xfId="0" applyNumberFormat="1" applyFill="1" applyAlignment="1"><alignment horizontal="center" vertical="center"/></xf>
<xf numFmtId="0" fontId="1" fillId="2" borderId="0" xfId="0" applyFont="1" applyFill="1" applyAlignment="1"><alignment horizontal="left" vertical="center" indent="1"/></xf>
<xf numFmtId="0" fontId="4" fillId="0" borderId="0" xfId="0" applyFont="1"/>
<xf numFmtId="2" fontId="4" fillId="0" borderId="0" xfId="0" applyFont="1" applyNumberFormat="1"/>
</cellXfs>
<cellStyles count="1"><cellStyle name="Normal" xfId="0" builtinId="0"/></cellStyles>
</styleSheet>"""

    private fun chartXml(c: Chart): String {
        val sb = StringBuilder()
        sb.append("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>")
        sb.append("<c:chartSpace xmlns:c=\"http://schemas.openxmlformats.org/drawingml/2006/chart\" xmlns:a=\"http://schemas.openxmlformats.org/drawingml/2006/main\" xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\">")
        sb.append("<c:chart><c:title><c:tx><c:rich><a:bodyPr/><a:p><a:pPr><a:defRPr sz=\"1200\" b=\"1\"/></a:pPr><a:r><a:rPr lang=\"en-US\" sz=\"1200\" b=\"1\"/><a:t>${esc(c.title)}</a:t></a:r></a:p></c:rich></c:tx><c:overlay val=\"0\"/></c:title>")
        sb.append("<c:autoTitleDeleted val=\"0\"/><c:plotArea><c:layout/>")
        sb.append("<c:barChart><c:barDir val=\"${if (c.horizontal) "bar" else "col"}\"/><c:grouping val=\"clustered\"/><c:varyColors val=\"0\"/>")
        c.series.forEachIndexed { i, se ->
            sb.append("<c:ser><c:idx val=\"$i\"/><c:order val=\"$i\"/>")
            if (se.nameRef != null) sb.append("<c:tx><c:strRef><c:f>${esc(se.nameRef)}</c:f></c:strRef></c:tx>")
            sb.append("<c:spPr><a:solidFill><a:srgbClr val=\"${se.color}\"/></a:solidFill></c:spPr><c:invertIfNegative val=\"0\"/>")
            sb.append("<c:cat><c:strRef><c:f>${esc(c.catRef)}</c:f></c:strRef></c:cat>")
            sb.append("<c:val><c:numRef><c:f>${esc(se.valRef)}</c:f></c:numRef></c:val></c:ser>")
        }
        sb.append("<c:gapWidth val=\"60\"/><c:axId val=\"111\"/><c:axId val=\"222\"/></c:barChart>")
        sb.append("<c:catAx><c:axId val=\"111\"/><c:scaling><c:orientation val=\"${if (c.horizontal) "maxMin" else "minMax"}\"/></c:scaling><c:delete val=\"0\"/><c:axPos val=\"${if (c.horizontal) "l" else "b"}\"/><c:numFmt formatCode=\"General\" sourceLinked=\"0\"/><c:tickLblPos val=\"nextTo\"/><c:crossAx val=\"222\"/><c:crosses val=\"autoZero\"/><c:auto val=\"1\"/><c:lblAlgn val=\"ctr\"/><c:lblOffset val=\"100\"/></c:catAx>")
        sb.append("<c:valAx><c:axId val=\"222\"/><c:scaling><c:orientation val=\"minMax\"/></c:scaling><c:delete val=\"0\"/><c:axPos val=\"${if (c.horizontal) "t" else "l"}\"/><c:majorGridlines/><c:numFmt formatCode=\"General\" sourceLinked=\"0\"/><c:tickLblPos val=\"nextTo\"/><c:crossAx val=\"111\"/><c:crosses val=\"${if (c.horizontal) "max" else "autoZero"}\"/></c:valAx>")
        sb.append("</c:plotArea>")
        if (c.series.size > 1) sb.append("<c:legend><c:legendPos val=\"b\"/><c:overlay val=\"0\"/></c:legend>")
        sb.append("<c:plotVisOnly val=\"1\"/><c:dispBlanksAs val=\"gap\"/></c:chart></c:chartSpace>")
        return sb.toString()
    }

    private fun drawingXml(charts: List<Chart>): String {
        val sb = StringBuilder()
        sb.append("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>")
        sb.append("<xdr:wsDr xmlns:xdr=\"http://schemas.openxmlformats.org/drawingml/2006/spreadsheetDrawing\" xmlns:a=\"http://schemas.openxmlformats.org/drawingml/2006/main\">")
        charts.forEachIndexed { i, c ->
            sb.append("<xdr:twoCellAnchor><xdr:from><xdr:col>${c.fromCol}</xdr:col><xdr:colOff>0</xdr:colOff><xdr:row>${c.fromRow}</xdr:row><xdr:rowOff>0</xdr:rowOff></xdr:from>")
            sb.append("<xdr:to><xdr:col>${c.toCol}</xdr:col><xdr:colOff>0</xdr:colOff><xdr:row>${c.toRow}</xdr:row><xdr:rowOff>0</xdr:rowOff></xdr:to>")
            sb.append("<xdr:graphicFrame macro=\"\"><xdr:nvGraphicFramePr><xdr:cNvPr id=\"${i + 2}\" name=\"Chart ${i + 1}\"/><xdr:cNvGraphicFramePr/></xdr:nvGraphicFramePr>")
            sb.append("<xdr:xfrm><a:off x=\"0\" y=\"0\"/><a:ext cx=\"0\" cy=\"0\"/></xdr:xfrm>")
            sb.append("<a:graphic><a:graphicData uri=\"http://schemas.openxmlformats.org/drawingml/2006/chart\"><c:chart xmlns:c=\"http://schemas.openxmlformats.org/drawingml/2006/chart\" xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\" r:id=\"rId${i + 1}\"/></a:graphicData></a:graphic></xdr:graphicFrame><xdr:clientData/></xdr:twoCellAnchor>")
        }
        sb.append("</xdr:wsDr>")
        return sb.toString()
    }

    fun write(out: OutputStream, sheets: List<Sheet>) {
        ZipOutputStream(out).use { z ->
            fun put(name: String, text: String) { z.putNextEntry(ZipEntry(name)); z.write(text.toByteArray(Charsets.UTF_8)); z.closeEntry() }
            val hdr = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>"
            put("[Content_Types].xml", hdr + "<Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\">" +
                "<Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/>" +
                "<Default Extension=\"xml\" ContentType=\"application/xml\"/>" +
                "<Override PartName=\"/xl/workbook.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml\"/>" +
                "<Override PartName=\"/xl/styles.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml\"/>" +
                sheets.indices.joinToString("") { "<Override PartName=\"/xl/worksheets/sheet${it + 1}.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml\"/>" } +
                sheets.withIndex().filter { it.value.charts.isNotEmpty() }.joinToString("") { "<Override PartName=\"/xl/drawings/drawing${it.index + 1}.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.drawing+xml\"/>" } +
                (1..sheets.sumOf { it.charts.size }).joinToString("") { "<Override PartName=\"/xl/charts/chart$it.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.drawingml.chart+xml\"/>" } +
                "</Types>")
            put("_rels/.rels", hdr + "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">" +
                "<Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument\" Target=\"xl/workbook.xml\"/></Relationships>")
            put("xl/workbook.xml", hdr + "<workbook xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\" xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\"><sheets>" +
                sheets.mapIndexed { i, s -> "<sheet name=\"${esc(s.name)}\" sheetId=\"${i + 1}\" r:id=\"rId${i + 1}\"/>" }.joinToString("") +
                "</sheets></workbook>")
            put("xl/_rels/workbook.xml.rels", hdr + "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">" +
                sheets.indices.joinToString("") { "<Relationship Id=\"rId${it + 1}\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet\" Target=\"worksheets/sheet${it + 1}.xml\"/>" } +
                "<Relationship Id=\"rId${sheets.size + 1}\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles\" Target=\"styles.xml\"/></Relationships>")
            put("xl/styles.xml", STYLES)
            var chartNo = 0
            sheets.forEachIndexed { i, s ->
                put("xl/worksheets/sheet${i + 1}.xml", sheetXml(s))
                if (s.charts.isNotEmpty()) {
                    put("xl/worksheets/_rels/sheet${i + 1}.xml.rels", hdr + "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\"><Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/drawing\" Target=\"../drawings/drawing${i + 1}.xml\"/></Relationships>")
                    put("xl/drawings/drawing${i + 1}.xml", drawingXml(s.charts))
                    val rels = StringBuilder(hdr + "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">")
                    s.charts.forEachIndexed { k, c ->
                        chartNo++
                        put("xl/charts/chart$chartNo.xml", chartXml(c))
                        rels.append("<Relationship Id=\"rId${k + 1}\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/chart\" Target=\"../charts/chart$chartNo.xml\"/>")
                    }
                    put("xl/drawings/_rels/drawing${i + 1}.xml.rels", rels.append("</Relationships>").toString())
                }
            }
        }
    }
}
