package com.inkwave.app

import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** Writes a real .pptx (PowerPoint) file: one slide per page with editable text boxes and pictures. No library needed. */
object PptxWriter {
    class Pic(val bytes: ByteArray, val ext: String, val x: Float, val y: Float, val w: Float, val h: Float)
    class Slide(val widthPt: Float, val heightPt: Float, val pics: List<Pic>, val boxes: List<PptxLayout.Box>)

    private fun emu(pt: Float): Long = Math.round(pt.coerceIn(0f, 4000f) * 12700.0)

    private const val NS = "xmlns:a=\"http://schemas.openxmlformats.org/drawingml/2006/main\" xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\" xmlns:p=\"http://schemas.openxmlformats.org/presentationml/2006/main\""
    private const val HEAD = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>"
    private const val GRP = "<p:nvGrpSpPr><p:cNvPr id=\"1\" name=\"\"/><p:cNvGrpSpPr/><p:nvPr/></p:nvGrpSpPr><p:grpSpPr><a:xfrm><a:off x=\"0\" y=\"0\"/><a:ext cx=\"0\" cy=\"0\"/><a:chOff x=\"0\" y=\"0\"/><a:chExt cx=\"0\" cy=\"0\"/></a:xfrm></p:grpSpPr>"
    private const val REL_NS = "http://schemas.openxmlformats.org/package/2006/relationships"
    private const val REL = "http://schemas.openxmlformats.org/officeDocument/2006/relationships"

    private fun rel(id: String, type: String, target: String) = "<Relationship Id=\"$id\" Type=\"$REL/$type\" Target=\"$target\"/>"

    fun write(slides: List<Slide>, out: OutputStream) {
        require(slides.isNotEmpty())
        val first = slides[0]
        ZipOutputStream(out).use { z ->
            fun put(name: String, data: ByteArray) { z.putNextEntry(ZipEntry(name)); z.write(data); z.closeEntry() }
            fun put(name: String, text: String) = put(name, text.toByteArray(Charsets.UTF_8))
            val types = StringBuilder("$HEAD<Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\"><Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/><Default Extension=\"xml\" ContentType=\"application/xml\"/><Default Extension=\"png\" ContentType=\"image/png\"/><Default Extension=\"jpeg\" ContentType=\"image/jpeg\"/>")
            types.append("<Override PartName=\"/ppt/presentation.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.presentationml.presentation.main+xml\"/>")
            types.append("<Override PartName=\"/ppt/slideMasters/slideMaster1.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.presentationml.slideMaster+xml\"/>")
            types.append("<Override PartName=\"/ppt/slideLayouts/slideLayout1.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.presentationml.slideLayout+xml\"/>")
            types.append("<Override PartName=\"/ppt/theme/theme1.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.theme+xml\"/>")
            for (i in slides.indices) types.append("<Override PartName=\"/ppt/slides/slide${i + 1}.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.presentationml.slide+xml\"/>")
            types.append("</Types>")
            put("[Content_Types].xml", types.toString())
            put("_rels/.rels", "$HEAD<Relationships xmlns=\"$REL_NS\">${rel("rId1", "officeDocument", "ppt/presentation.xml")}</Relationships>")

            val ids = StringBuilder()
            val prels = StringBuilder("$HEAD<Relationships xmlns=\"$REL_NS\">${rel("rId1", "slideMaster", "slideMasters/slideMaster1.xml")}${rel("rId2", "theme", "theme/theme1.xml")}")
            for (i in slides.indices) {
                ids.append("<p:sldId id=\"${256 + i}\" r:id=\"rIdS${i + 1}\"/>")
                prels.append(rel("rIdS${i + 1}", "slide", "slides/slide${i + 1}.xml"))
            }
            prels.append("</Relationships>")
            put("ppt/presentation.xml", "$HEAD<p:presentation $NS><p:sldMasterIdLst><p:sldMasterId id=\"2147483648\" r:id=\"rId1\"/></p:sldMasterIdLst><p:sldIdLst>$ids</p:sldIdLst><p:sldSz cx=\"${emu(first.widthPt)}\" cy=\"${emu(first.heightPt)}\"/><p:notesSz cx=\"6858000\" cy=\"9144000\"/></p:presentation>")
            put("ppt/_rels/presentation.xml.rels", prels.toString())

            put("ppt/slideMasters/slideMaster1.xml", "$HEAD<p:sldMaster $NS><p:cSld><p:bg><p:bgRef idx=\"1001\"><a:schemeClr val=\"bg1\"/></p:bgRef></p:bg><p:spTree>$GRP</p:spTree></p:cSld><p:clrMap bg1=\"lt1\" tx1=\"dk1\" bg2=\"lt2\" tx2=\"dk2\" accent1=\"accent1\" accent2=\"accent2\" accent3=\"accent3\" accent4=\"accent4\" accent5=\"accent5\" accent6=\"accent6\" hlink=\"hlink\" folHlink=\"folHlink\"/><p:sldLayoutIdLst><p:sldLayoutId id=\"2147483649\" r:id=\"rId1\"/></p:sldLayoutIdLst></p:sldMaster>")
            put("ppt/slideMasters/_rels/slideMaster1.xml.rels", "$HEAD<Relationships xmlns=\"$REL_NS\">${rel("rId1", "slideLayout", "../slideLayouts/slideLayout1.xml")}${rel("rId2", "theme", "../theme/theme1.xml")}</Relationships>")
            put("ppt/slideLayouts/slideLayout1.xml", "$HEAD<p:sldLayout $NS type=\"blank\" preserve=\"1\"><p:cSld name=\"Blank\"><p:spTree>$GRP</p:spTree></p:cSld><p:clrMapOvr><a:masterClrMapping/></p:clrMapOvr></p:sldLayout>")
            put("ppt/slideLayouts/_rels/slideLayout1.xml.rels", "$HEAD<Relationships xmlns=\"$REL_NS\">${rel("rId1", "slideMaster", "../slideMasters/slideMaster1.xml")}</Relationships>")
            put("ppt/theme/theme1.xml", THEME)

            var mediaN = 0
            for ((si, s) in slides.withIndex()) {
                val sp = StringBuilder()
                val srels = StringBuilder("$HEAD<Relationships xmlns=\"$REL_NS\">${rel("rId1", "slideLayout", "../slideLayouts/slideLayout1.xml")}")
                var id = 2
                // One PowerPoint file has one slide size (the first page). A page of another size is shrunk to fit and centred.
                val f = if (s.widthPt > 0f && s.heightPt > 0f) minOf(first.widthPt / s.widthPt, first.heightPt / s.heightPt) else 1f
                val ox = (first.widthPt - s.widthPt * f) / 2f
                val oy = (first.heightPt - s.heightPt * f) / 2f
                for (p in s.pics) {
                    mediaN++
                    val ext = if (p.ext == "png") "png" else "jpeg"
                    put("ppt/media/image$mediaN.$ext", p.bytes)
                    val rid = "rIdM$mediaN"
                    srels.append(rel(rid, "image", "../media/image$mediaN.$ext"))
                    sp.append("<p:pic><p:nvPicPr><p:cNvPr id=\"$id\" name=\"Picture $id\"/><p:cNvPicPr><a:picLocks noChangeAspect=\"1\"/></p:cNvPicPr><p:nvPr/></p:nvPicPr><p:blipFill><a:blip r:embed=\"$rid\"/><a:stretch><a:fillRect/></a:stretch></p:blipFill>")
                    sp.append("<p:spPr><a:xfrm><a:off x=\"${emu(ox + p.x * f)}\" y=\"${emu(oy + p.y * f)}\"/><a:ext cx=\"${emu(p.w * f)}\" cy=\"${emu(p.h * f)}\"/></a:xfrm><a:prstGeom prst=\"rect\"><a:avLst/></a:prstGeom></p:spPr></p:pic>")
                    id++
                }
                for (b in s.boxes) {
                    sp.append("<p:sp><p:nvSpPr><p:cNvPr id=\"$id\" name=\"Text $id\"/><p:cNvSpPr txBox=\"1\"/><p:nvPr/></p:nvSpPr><p:spPr><a:xfrm><a:off x=\"${emu(ox + b.x * f)}\" y=\"${emu(oy + b.y * f)}\"/><a:ext cx=\"${emu(b.w * f + 4f)}\" cy=\"${emu(b.h * f)}\"/></a:xfrm><a:prstGeom prst=\"rect\"><a:avLst/></a:prstGeom><a:noFill/></p:spPr>")
                    sp.append("<p:txBody><a:bodyPr wrap=\"none\" lIns=\"0\" tIns=\"0\" rIns=\"0\" bIns=\"0\" anchor=\"t\"><a:noAutofit/></a:bodyPr><a:lstStyle/>")
                    for (l in b.lines) {
                        val sz = Math.round((l.size * f).coerceIn(2f, 400f) * 100)
                        sp.append("<a:p><a:pPr><a:lnSpc><a:spcPts val=\"${Math.round((l.pitch * f).coerceIn(2f, 800f) * 100)}\"/></a:lnSpc><a:spcBef><a:spcPts val=\"0\"/></a:spcBef></a:pPr>")
                        sp.append("<a:r><a:rPr lang=\"en-US\" sz=\"$sz\"${if (l.bold) " b=\"1\"" else ""} dirty=\"0\"><a:solidFill><a:srgbClr val=\"000000\"/></a:solidFill><a:latin typeface=\"Calibri\"/><a:cs typeface=\"Calibri\"/></a:rPr><a:t>${DocxWriter.esc(l.text)}</a:t></a:r></a:p>")
                    }
                    sp.append("</p:txBody></p:sp>")
                    id++
                }
                srels.append("</Relationships>")
                put("ppt/slides/slide${si + 1}.xml", "$HEAD<p:sld $NS><p:cSld><p:spTree>$GRP$sp</p:spTree></p:cSld><p:clrMapOvr><a:masterClrMapping/></p:clrMapOvr></p:sld>")
                put("ppt/slides/_rels/slide${si + 1}.xml.rels", srels.toString())
            }
        }
    }

    private val THEME = "$HEAD<a:theme xmlns:a=\"http://schemas.openxmlformats.org/drawingml/2006/main\" name=\"InkWave\"><a:themeElements>" +
        "<a:clrScheme name=\"InkWave\"><a:dk1><a:srgbClr val=\"000000\"/></a:dk1><a:lt1><a:srgbClr val=\"FFFFFF\"/></a:lt1><a:dk2><a:srgbClr val=\"44546A\"/></a:dk2><a:lt2><a:srgbClr val=\"E7E6E6\"/></a:lt2>" +
        "<a:accent1><a:srgbClr val=\"4472C4\"/></a:accent1><a:accent2><a:srgbClr val=\"ED7D31\"/></a:accent2><a:accent3><a:srgbClr val=\"A5A5A5\"/></a:accent3><a:accent4><a:srgbClr val=\"FFC000\"/></a:accent4><a:accent5><a:srgbClr val=\"5B9BD5\"/></a:accent5><a:accent6><a:srgbClr val=\"70AD47\"/></a:accent6>" +
        "<a:hlink><a:srgbClr val=\"0563C1\"/></a:hlink><a:folHlink><a:srgbClr val=\"954F72\"/></a:folHlink></a:clrScheme>" +
        "<a:fontScheme name=\"InkWave\"><a:majorFont><a:latin typeface=\"Calibri\"/><a:ea typeface=\"\"/><a:cs typeface=\"\"/></a:majorFont><a:minorFont><a:latin typeface=\"Calibri\"/><a:ea typeface=\"\"/><a:cs typeface=\"\"/></a:minorFont></a:fontScheme>" +
        "<a:fmtScheme name=\"InkWave\"><a:fillStyleLst><a:solidFill><a:schemeClr val=\"phClr\"/></a:solidFill><a:solidFill><a:schemeClr val=\"phClr\"/></a:solidFill><a:solidFill><a:schemeClr val=\"phClr\"/></a:solidFill></a:fillStyleLst>" +
        "<a:lnStyleLst><a:ln w=\"6350\"><a:solidFill><a:schemeClr val=\"phClr\"/></a:solidFill></a:ln><a:ln w=\"12700\"><a:solidFill><a:schemeClr val=\"phClr\"/></a:solidFill></a:ln><a:ln w=\"19050\"><a:solidFill><a:schemeClr val=\"phClr\"/></a:solidFill></a:ln></a:lnStyleLst>" +
        "<a:effectStyleLst><a:effectStyle><a:effectLst/></a:effectStyle><a:effectStyle><a:effectLst/></a:effectStyle><a:effectStyle><a:effectLst/></a:effectStyle></a:effectStyleLst>" +
        "<a:bgFillStyleLst><a:solidFill><a:schemeClr val=\"phClr\"/></a:solidFill><a:solidFill><a:schemeClr val=\"phClr\"/></a:solidFill><a:solidFill><a:schemeClr val=\"phClr\"/></a:solidFill></a:bgFillStyleLst></a:fmtScheme>" +
        "</a:themeElements></a:theme>"
}
