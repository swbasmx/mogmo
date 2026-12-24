package com.swbasmx.mogmo.export

import java.io.OutputStream
import java.math.BigDecimal
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

object XlStyle {
    const val DEFAULT = 0
    const val TITLE = 1
    const val SUBTITLE = 2
    const val HEADER = 3
    const val LABEL = 4
    const val SECTION = 5
    const val MONEY = 6
    const val DATE = 7
    const val NORMAL = 8
    const val TOTAL_LABEL = 9
    const val TOTAL_MONEY = 10
    const val NOTE = 11
    const val PERCENT = 12
    const val CENTER = 13
    const val MONEY_BOLD = 14
    const val DATE_CENTER = 15
    const val INTEGER = 16
}

data class XlsxImage(
    val png: ByteArray,
    val row: Int,
    val col: Int,
    val widthEmu: Long,
    val heightEmu: Long
)

class SheetBuilder(val name: String) {

    private sealed interface Cell {
        val style: Int
        data class Text(val value: String, override val style: Int) : Cell
        data class Number(val value: Double, override val style: Int) : Cell
        data class Formula(val formula: String, val cached: Double, override val style: Int) : Cell
    }

    private val cells = sortedMapOf<Int, MutableMap<Int, Cell>>()
    private val merges = mutableListOf<String>()
    private val widths = mutableMapOf<Int, Double>()
    val images = mutableListOf<XlsxImage>()

    fun text(row: Int, col: Int, value: String, style: Int = XlStyle.DEFAULT) {
        put(row, col, Cell.Text(value, style))
    }

    fun number(row: Int, col: Int, value: Double, style: Int = XlStyle.NORMAL) {
        put(row, col, Cell.Number(value, style))
    }

    fun money(row: Int, col: Int, centavos: Long, style: Int = XlStyle.MONEY) {
        put(row, col, Cell.Number(centavos / 100.0, style))
    }

    fun percent(row: Int, col: Int, value: Double, style: Int = XlStyle.PERCENT) {
        put(row, col, Cell.Number(value / 100.0, style))
    }

    fun date(row: Int, col: Int, epochDay: Long, style: Int = XlStyle.DATE) {
        put(row, col, Cell.Number((epochDay + 25569).toDouble(), style))
    }

    fun formula(row: Int, col: Int, formula: String, cached: Double, style: Int) {
        put(row, col, Cell.Formula(formula, cached, style))
    }

    fun width(col: Int, value: Double) {
        widths[col] = value
    }

    fun merge(range: String) {
        merges.add(range)
        val (start, end) = parseRange(range)
        val style = cells[start.first]?.get(start.second)?.style ?: XlStyle.DEFAULT
        for (r in start.first..end.first) {
            for (c in start.second..end.second) {
                if (cells[r]?.get(c) == null) text(r, c, "", style)
            }
        }
    }

    private fun put(row: Int, col: Int, cell: Cell) {
        cells.getOrPut(row) { sortedMapOf() }[col] = cell
    }

    fun toXml(): String {
        val maxRow = cells.keys.maxOrNull() ?: 1
        val maxCol = cells.values.flatMap { it.keys }.maxOrNull() ?: 1
        val sb = StringBuilder()
        sb.append("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>")
        sb.append(
            "<worksheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\" " +
                "xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\">"
        )
        sb.append("<dimension ref=\"A1:${columnLetter(maxCol)}$maxRow\"/>")
        sb.append("<sheetViews><sheetView tabSelected=\"1\" workbookViewId=\"0\"></sheetView></sheetViews>")
        sb.append("<sheetFormatPr defaultRowHeight=\"15\"/>")
        if (widths.isNotEmpty()) {
            sb.append("<cols>")
            widths.toSortedMap().forEach { (col, width) ->
                sb.append(
                    "<col min=\"$col\" max=\"$col\" width=\"${formatNumber(width)}\" customWidth=\"1\"/>"
                )
            }
            sb.append("</cols>")
        }
        sb.append("<sheetData>")
        cells.toSortedMap().forEach { (row, rowCells) ->
            sb.append("<row r=\"$row\">")
            rowCells.toSortedMap().forEach { (col, cell) ->
                val ref = "${columnLetter(col)}$row"
                when (cell) {
                    is Cell.Text -> {
                        sb.append("<c r=\"$ref\" s=\"${cell.style}\" t=\"inlineStr\"><is><t xml:space=\"preserve\">")
                        sb.append(escapeXml(cell.value))
                        sb.append("</t></is></c>")
                    }

                    is Cell.Number -> {
                        sb.append("<c r=\"$ref\" s=\"${cell.style}\"><v>${formatNumber(cell.value)}</v></c>")
                    }

                    is Cell.Formula -> {
                        sb.append("<c r=\"$ref\" s=\"${cell.style}\"><f>")
                        sb.append(escapeXml(cell.formula))
                        sb.append("</f><v>${formatNumber(cell.cached)}</v></c>")
                    }
                }
            }
            sb.append("</row>")
        }
        sb.append("</sheetData>")
        if (merges.isNotEmpty()) {
            sb.append("<mergeCells count=\"${merges.size}\">")
            merges.forEach { sb.append("<mergeCell ref=\"$it\"/>") }
            sb.append("</mergeCells>")
        }
        sb.append("<pageMargins left=\"0.5\" right=\"0.5\" top=\"0.5\" bottom=\"0.5\" header=\"0.3\" footer=\"0.3\"/>")
        if (images.isNotEmpty()) {
            sb.append("<drawing r:id=\"rId1\"/>")
        }
        sb.append("</worksheet>")
        return sb.toString()
    }

    companion object {
        fun columnLetter(col: Int): String {
            var c = col
            val sb = StringBuilder()
            while (c > 0) {
                val rem = (c - 1) % 26
                sb.append(('A'.code + rem).toChar())
                c = (c - 1) / 26
            }
            return sb.reverse().toString()
        }

        fun parseRange(range: String): Pair<Pair<Int, Int>, Pair<Int, Int>> {
            val parts = range.split(":")
            val start = parseCell(parts[0])
            val end = if (parts.size > 1) parseCell(parts[1]) else start
            return start to end
        }

        private fun parseCell(cell: String): Pair<Int, Int> {
            val letters = cell.takeWhile { it.isLetter() }
            val digits = cell.dropWhile { it.isLetter() }
            var col = 0
            for (c in letters.uppercase()) {
                col = col * 26 + (c - 'A' + 1)
            }
            return (digits.toIntOrNull() ?: 1) to col
        }

        fun escapeXml(value: String): String = buildString {
            value.forEach { c ->
                when (c) {
                    '&' -> append("&amp;")
                    '<' -> append("&lt;")
                    '>' -> append("&gt;")
                    '"' -> append("&quot;")
                    '\'' -> append("&apos;")
                    else -> append(c)
                }
            }
        }

        fun formatNumber(value: Double): String {
            if (value.isNaN() || value.isInfinite()) return "0"
            return BigDecimal.valueOf(value).stripTrailingZeros().toPlainString()
        }

        fun sanitizeSheetName(name: String): String {
            val clean = name.replace(Regex("[\\\\/*?:\\[\\]]"), " ").trim().ifBlank { "Hoja" }
            return clean.take(31)
        }
    }
}

class XlsxWriter(
    private val sheets: List<SheetBuilder>,
    private val currencyFormat: String = "\"$\"#,##0.00"
) {

    fun write(output: OutputStream) {
        val zip = ZipOutputStream(output)
        val names = uniqueNames()
        val hasImages = sheets.any { it.images.isNotEmpty() }

        zip.put("[Content_Types].xml", contentTypes(names, hasImages))
        zip.put("_rels/.rels", rootRels())
        zip.put("docProps/core.xml", coreProps())
        zip.put("docProps/app.xml", appProps())
        zip.put("xl/workbook.xml", workbook(names))
        zip.put("xl/_rels/workbook.xml.rels", workbookRels(names))
        zip.put("xl/styles.xml", styles(currencyFormat))

        var drawingIndex = 0
        var mediaIndex = 0
        sheets.forEachIndexed { index, sheet ->
            val sheetNumber = index + 1
            zip.put("xl/worksheets/sheet$sheetNumber.xml", sheet.toXml())
            if (sheet.images.isNotEmpty()) {
                drawingIndex++
                val drawingNumber = drawingIndex
                val rels = StringBuilder()
                rels.append("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>")
                rels.append("<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">")
                val drawing = StringBuilder()
                drawing.append("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>")
                drawing.append(
                    "<xdr:wsDr xmlns:xdr=\"http://schemas.openxmlformats.org/drawingml/2006/spreadsheetDrawing\" " +
                        "xmlns:a=\"http://schemas.openxmlformats.org/drawingml/2006/main\" " +
                        "xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\">"
                )
                sheet.images.forEachIndexed { imageIndex, image ->
                    mediaIndex++
                    val mediaName = "image${drawingNumber}_${imageIndex + 1}.png"
                    zip.put("xl/media/$mediaName", image.png)
                    val relId = "rId${imageIndex + 1}"
                    rels.append(
                        "<Relationship Id=\"$relId\" " +
                            "Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/image\" " +
                            "Target=\"../media/$mediaName\"/>"
                    )
                    drawing.append(
                        "<xdr:oneCellAnchor>" +
                            "<xdr:from><xdr:col>${image.col}</xdr:col><xdr:colOff>0</xdr:colOff>" +
                            "<xdr:row>${image.row}</xdr:row><xdr:rowOff>0</xdr:rowOff></xdr:from>" +
                            "<xdr:ext cx=\"${image.widthEmu}\" cy=\"${image.heightEmu}\"/>" +
                            "<xdr:pic><xdr:nvPicPr><xdr:cNvPr id=\"${imageIndex + 1}\" name=\"Grafica${imageIndex + 1}\"/>" +
                            "<xdr:cNvPicPr/></xdr:nvPicPr>" +
                            "<xdr:blipFill><a:blip r:embed=\"$relId\"/><a:stretch><a:fillRect/></a:stretch></xdr:blipFill>" +
                            "<xdr:spPr><a:xfrm><a:off x=\"0\" y=\"0\"/><a:ext cx=\"${image.widthEmu}\" cy=\"${image.heightEmu}\"/></a:xfrm>" +
                            "<a:prstGeom prst=\"rect\"><a:avLst/></a:prstGeom></xdr:spPr></xdr:pic>" +
                            "<xdr:clientData/></xdr:oneCellAnchor>"
                    )
                }
                drawing.append("</xdr:wsDr>")
                rels.append("</Relationships>")
                zip.put("xl/drawings/drawing$drawingNumber.xml", drawing.toString())
                zip.put("xl/drawings/_rels/drawing$drawingNumber.xml.rels", rels.toString())
                zip.put(
                    "xl/worksheets/_rels/sheet$sheetNumber.xml.rels",
                    "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>" +
                        "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">" +
                        "<Relationship Id=\"rId1\" " +
                        "Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/drawing\" " +
                        "Target=\"../drawings/drawing$drawingNumber.xml\"/></Relationships>"
                )
            }
        }

        zip.finish()
        zip.flush()
    }

    private fun uniqueNames(): List<String> {
        val used = mutableSetOf<String>()
        return sheets.map { sheet ->
            var name = SheetBuilder.sanitizeSheetName(sheet.name)
            var suffix = 2
            while (!used.add(name.lowercase())) {
                val base = name.take(28)
                name = "$base $suffix"
                suffix++
            }
            name
        }
    }

    private fun contentTypes(names: List<String>, hasImages: Boolean): String {
        val sb = StringBuilder()
        sb.append("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>")
        sb.append("<Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\">")
        sb.append("<Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/>")
        sb.append("<Default Extension=\"xml\" ContentType=\"application/xml\"/>")
        if (hasImages) {
            sb.append("<Default Extension=\"png\" ContentType=\"image/png\"/>")
        }
        sb.append(
            "<Override PartName=\"/xl/workbook.xml\" " +
                "ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml\"/>"
        )
        names.indices.forEach { i ->
            sb.append(
                "<Override PartName=\"/xl/worksheets/sheet${i + 1}.xml\" " +
                    "ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml\"/>"
            )
        }
        sb.append(
            "<Override PartName=\"/xl/styles.xml\" " +
                "ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml\"/>"
        )
        sb.append(
            "<Override PartName=\"/docProps/core.xml\" " +
                "ContentType=\"application/vnd.openxmlformats-package.core-properties+xml\"/>"
        )
        sb.append(
            "<Override PartName=\"/docProps/app.xml\" " +
                "ContentType=\"application/vnd.openxmlformats-officedocument.extended-properties+xml\"/>"
        )
        sheets.count { it.images.isNotEmpty() }.let { count ->
            repeat(count) { index ->
                sb.append(
                    "<Override PartName=\"/xl/drawings/drawing${index + 1}.xml\" " +
                        "ContentType=\"application/vnd.openxmlformats-officedocument.drawing+xml\"/>"
                )
            }
        }
        sb.append("</Types>")
        return sb.toString()
    }

    private fun rootRels(): String =
        "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>" +
            "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">" +
            "<Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument\" Target=\"xl/workbook.xml\"/>" +
            "<Relationship Id=\"rId2\" Type=\"http://schemas.openxmlformats.org/package/2006/relationships/metadata/core-properties\" Target=\"docProps/core.xml\"/>" +
            "<Relationship Id=\"rId3\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/extended-properties\" Target=\"docProps/app.xml\"/>" +
            "</Relationships>"

    private fun coreProps(): String =
        "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>" +
            "<cp:coreProperties xmlns:cp=\"http://schemas.openxmlformats.org/package/2006/metadata/core-properties\" " +
            "xmlns:dc=\"http://purl.org/dc/elements/1.1/\" " +
            "xmlns:dcterms=\"http://purl.org/dc/terms/\" " +
            "xmlns:xsi=\"http://www.w3.org/2001/XMLSchema-instance\">" +
            "<dc:title>Finanzas</dc:title><dc:creator>Finanzas</dc:creator>" +
            "<cp:lastModifiedBy>Finanzas</cp:lastModifiedBy></cp:coreProperties>"

    private fun appProps(): String =
        "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>" +
            "<Properties xmlns=\"http://schemas.openxmlformats.org/officeDocument/2006/extended-properties\" " +
            "xmlns:vt=\"http://schemas.openxmlformats.org/officeDocument/2006/docPropsVTypes\">" +
            "<Application>Finanzas</Application></Properties>"

    private fun workbook(names: List<String>): String {
        val sb = StringBuilder()
        sb.append("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>")
        sb.append(
            "<workbook xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\" " +
                "xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\">"
        )
        sb.append("<sheets>")
        names.forEachIndexed { index, name ->
            sb.append("<sheet name=\"${SheetBuilder.escapeXml(name)}\" sheetId=\"${index + 1}\" r:id=\"rId${index + 1}\"/>")
        }
        sb.append("</sheets></workbook>")
        return sb.toString()
    }

    private fun workbookRels(names: List<String>): String {
        val sb = StringBuilder()
        sb.append("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>")
        sb.append("<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">")
        names.indices.forEach { index ->
            sb.append(
                "<Relationship Id=\"rId${index + 1}\" " +
                    "Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet\" " +
                    "Target=\"worksheets/sheet${index + 1}.xml\"/>"
            )
        }
        sb.append(
            "<Relationship Id=\"rId${names.size + 1}\" " +
                "Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles\" " +
                "Target=\"styles.xml\"/>"
        )
        sb.append("</Relationships>")
        return sb.toString()
    }

    private fun ZipOutputStream.put(name: String, content: String) {
        putNextEntry(ZipEntry(name))
        write(content.toByteArray(Charsets.UTF_8))
        closeEntry()
    }

    private fun ZipOutputStream.put(name: String, content: ByteArray) {
        putNextEntry(ZipEntry(name))
        write(content)
        closeEntry()
    }

    private fun styles(currencyFormat: String): String =
        STYLES.replace("__CURRENCY_FORMAT__", SheetBuilder.escapeXml(currencyFormat))

    companion object {
        private val STYLES = """
            <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
            <styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
              <numFmts count="4">
                <numFmt numFmtId="164" formatCode="__CURRENCY_FORMAT__"/>
                <numFmt numFmtId="165" formatCode="dd/mm/yyyy"/>
                <numFmt numFmtId="166" formatCode="0.0%"/>
                <numFmt numFmtId="167" formatCode="0"/>
              </numFmts>
              <fonts count="8">
                <font><sz val="11"/><color rgb="FF14342B"/><name val="Calibri"/></font>
                <font><b/><sz val="20"/><color rgb="FFFFFFFF"/><name val="Calibri"/></font>
                <font><i/><sz val="10"/><color rgb="FF6B7C72"/><name val="Calibri"/></font>
                <font><b/><sz val="10"/><color rgb="FFFFFFFF"/><name val="Calibri"/></font>
                <font><b/><sz val="9"/><color rgb="FF52796F"/><name val="Calibri"/></font>
                <font><b/><sz val="12"/><color rgb="FF1B4332"/><name val="Calibri"/></font>
                <font><i/><sz val="9"/><color rgb="FF8FA99A"/><name val="Calibri"/></font>
                <font><b/><sz val="11"/><color rgb="FF14342B"/><name val="Calibri"/></font>
              </fonts>
              <fills count="7">
                <fill><patternFill patternType="none"/></fill>
                <fill><patternFill patternType="gray125"/></fill>
                <fill><patternFill patternType="solid"><fgColor rgb="FF14342B"/><bgColor indexed="64"/></patternFill></fill>
                <fill><patternFill patternType="solid"><fgColor rgb="FF2D6A4F"/><bgColor indexed="64"/></patternFill></fill>
                <fill><patternFill patternType="solid"><fgColor rgb="FFEAF4EE"/><bgColor indexed="64"/></patternFill></fill>
                <fill><patternFill patternType="solid"><fgColor rgb="FFF1F8F4"/><bgColor indexed="64"/></patternFill></fill>
                <fill><patternFill patternType="solid"><fgColor rgb="FFD8F3DC"/><bgColor indexed="64"/></patternFill></fill>
              </fills>
              <borders count="3">
                <border><left/><right/><top/><bottom/><diagonal/></border>
                <border><left/><right/><top/><bottom style="thin"><color rgb="FFDCEAE1"/></bottom><diagonal/></border>
                <border><left style="thin"><color rgb="FF8FA99A"/></left><right style="thin"><color rgb="FF8FA99A"/></right><top style="thin"><color rgb="FF8FA99A"/></top><bottom style="thin"><color rgb="FF8FA99A"/></bottom><diagonal/></border>
              </borders>
              <cellStyleXfs count="1"><xf numFmtId="0" fontId="0" fillId="0" borderId="0"/></cellStyleXfs>
              <cellXfs count="17">
                <xf numFmtId="0" fontId="0" fillId="0" borderId="0" xfId="0"/>
                <xf numFmtId="0" fontId="1" fillId="2" borderId="0" xfId="0" applyFont="1" applyFill="1" applyAlignment="1"><alignment horizontal="center" vertical="center" wrapText="1"/></xf>
                <xf numFmtId="0" fontId="2" fillId="0" borderId="0" xfId="0" applyFont="1"/>
                <xf numFmtId="0" fontId="3" fillId="3" borderId="2" xfId="0" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="center" vertical="center" wrapText="1"/></xf>
                <xf numFmtId="0" fontId="4" fillId="5" borderId="2" xfId="0" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="left" vertical="center" wrapText="1"/></xf>
                <xf numFmtId="0" fontId="5" fillId="4" borderId="0" xfId="0" applyFont="1" applyFill="1" applyAlignment="1"><alignment horizontal="left" vertical="center"/></xf>
                <xf numFmtId="164" fontId="0" fillId="0" borderId="0" xfId="0" applyNumberFormat="1" applyAlignment="1"><alignment horizontal="right"/></xf>
                <xf numFmtId="165" fontId="0" fillId="0" borderId="0" xfId="0" applyNumberFormat="1" applyAlignment="1"><alignment horizontal="center"/></xf>
                <xf numFmtId="0" fontId="0" fillId="0" borderId="0" xfId="0" applyAlignment="1"><alignment horizontal="left" vertical="center" wrapText="1"/></xf>
                <xf numFmtId="0" fontId="7" fillId="6" borderId="2" xfId="0" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="left" vertical="center"/></xf>
                <xf numFmtId="164" fontId="7" fillId="6" borderId="2" xfId="0" applyNumberFormat="1" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="right"/></xf>
                <xf numFmtId="0" fontId="6" fillId="0" borderId="0" xfId="0" applyFont="1" applyAlignment="1"><alignment wrapText="1"/></xf>
                <xf numFmtId="166" fontId="0" fillId="0" borderId="0" xfId="0" applyNumberFormat="1" applyAlignment="1"><alignment horizontal="right"/></xf>
                <xf numFmtId="0" fontId="0" fillId="0" borderId="0" xfId="0" applyAlignment="1"><alignment horizontal="center" vertical="center"/></xf>
                <xf numFmtId="164" fontId="7" fillId="0" borderId="0" xfId="0" applyNumberFormat="1" applyFont="1" applyAlignment="1"><alignment horizontal="right"/></xf>
                <xf numFmtId="165" fontId="0" fillId="0" borderId="0" xfId="0" applyNumberFormat="1" applyAlignment="1"><alignment horizontal="center"/></xf>
                <xf numFmtId="167" fontId="0" fillId="0" borderId="0" xfId="0" applyNumberFormat="1" applyAlignment="1"><alignment horizontal="center"/></xf>
              </cellXfs>
              <cellStyles count="1"><cellStyle name="Normal" xfId="0" builtinId="0"/></cellStyles>
            </styleSheet>
        """.trimIndent()
    }
}
