package com.example.figfolio.lookup

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class LookupTest {

    private val amiibo = AmiiboCatalog.parse(File("src/main/assets/amiibo.json").readText())

    @Test fun nendoroidTitle() {
        val p = TitleParser.parse("Good Smile Company Nendoroid 1234-DX Hatsune Miku")
        assertEquals("Nendoroid", p.type)
        assertEquals("1234-DX", p.lineNumber)
        assertEquals("Good Smile Company", p.maker)
    }

    @Test fun funkoTitle() {
        val p = TitleParser.parse("Funko POP! Animation: Naruto - Kakashi Hatake #182 Vinyl Figure", "Funko")
        assertEquals("Funko Pop!", p.type)
        assertEquals("Pop! Animation", p.line)
        assertEquals("182", p.lineNumber)
    }

    @Test fun scaleTitle() {
        val p = TitleParser.parse("Re:ZERO Rem Crystal Dress Ver. 1/7 Scale Figure by Alter")
        assertEquals("1/7", p.scale)
        assertEquals("Scale figure", p.type)
        assertEquals("Alter", p.maker)
    }

    @Test fun plainTitleGuessesNothing() = assertEquals(TitleParser.Parsed(), TitleParser.parse("Totoro"))

    @Test fun amiiboNarrowedBySeries() {
        val hits = AmiiboCatalog.search(amiibo, "Mario Super Smash Bros amiibo")
        assertEquals("Mario - Super Smash Bros.", hits.first().name)
        assertEquals("2014-11-21", hits.first().releaseDate)
    }

    @Test fun amiiboNeedsTheCharacter() {
        assertTrue(AmiiboCatalog.search(amiibo, "Rem Nendoroid").isEmpty())
        assertTrue(AmiiboCatalog.search(amiibo, "Metroid series").isEmpty().not()) // Metroid is also a character
        assertTrue(AmiiboCatalog.search(amiibo, "splatoon").isEmpty())
    }

    @Test fun sayingAmiiboListsAWholeSeries() {
        val splatoon = AmiiboCatalog.search(amiibo, "splatoon amiibo")
        // Also finds the Inkling from the Smash Bros. series
        assertEquals(amiibo.filter { "Splatoon" in "${it.franchise} ${it.line}" }.toSet(), splatoon.toSet())
        assertEquals(amiibo.size, AmiiboCatalog.search(amiibo, "amiibo").size)
    }

    @Test fun barcodes() {
        assertTrue(FigureLookup.isBarcode("4580416 940000"))
        assertTrue(FigureLookup.isBarcode("889698473941"))
        assertFalse(FigureLookup.isBarcode("Nendoroid 1234"))
        assertFalse(FigureLookup.isBarcode("1234"))
    }

    @Test fun nameSearchDropsOtherProducts() {
        val body = """{"code":"OK","items":[
            {"title":"Naruto Mug","category":"Kitchen","upc":"1"},
            {"title":"Naruto Uzumaki","brand":"Banpresto","category":"Toys & Games > Toys > Action Figures","upc":"2",
             "images":["http://a.com/x.jpg"]}]}"""
        val only = BarcodeDatabase.parse(body, onlyFigures = true)!!.single()
        assertEquals("Naruto Uzumaki", only.name)
        assertEquals("Banpresto", only.maker)
        assertEquals("https://a.com/x.jpg", only.images.single())
        assertEquals(2, BarcodeDatabase.parse(body, onlyFigures = false)!!.size)
        assertNull(BarcodeDatabase.parse("<html>", false))
    }

    @Test fun nameSearchKeepsFiguresWithoutACategory() {
        val body = """{"items":[{"title":"Power Rangers Lightning Collection Zeo Gold Ranger","upc":"1"},
            {"title":"Power Rangers T-Shirt","upc":"2"}]}"""
        val c = BarcodeDatabase.parse(body, onlyFigures = true)!!.single()
        assertEquals("Power Rangers Lightning Collection", c.line)
        assertEquals("Hasbro", c.maker)
    }

    @Test fun lineNamesAreSearchedWithTheirBrand() {
        assertEquals("Power Rangers Lightning Collection", BarcodeDatabase.searchText("Lightning Collection"))
        assertEquals("Star Wars Black Series Luke", BarcodeDatabase.searchText("Star Wars Black Series Luke"))
        assertEquals("Marvel Legends", BarcodeDatabase.searchText("Marvel Legends"))
        assertEquals("Kakashi figure", BarcodeDatabase.searchText("Kakashi"))
    }

    @Test fun pageWithProductData() {
        val html = """<html><head><title>x</title>
            <meta content="Shop &amp; Co" property='og:site_name'>
            <script type="application/ld+json">{"@context":"https://schema.org","@graph":[{"@type":"BreadcrumbList"},
            {"@type":["Product"],"name":"Nendoroid 33 Miku","brand":{"@type":"Brand","name":"Good Smile"},
            "gtin13":"4582191960000","image":["/img/miku.jpg"],"description":"<p>Cute &amp; small</p>"}]}</script></head></html>"""
        val c = PageReader.parse(html, "https://www.shop.com/item/1")!!
        assertEquals("Nendoroid 33 Miku", c.name)
        assertEquals("Good Smile", c.maker)
        assertEquals("33", c.lineNumber)
        assertEquals("4582191960000", c.barcode)
        assertEquals("https://www.shop.com/img/miku.jpg", c.images.single())
        assertEquals("Cute & small", c.description)
        assertEquals("shop.com", c.source)
    }

    @Test fun pageWithOnlyPreviewTags() {
        val html = """<meta property="og:title" content="Rem 1/7 - Crystal Dress | Shop.com"/><meta property="og:image" content="http://cdn.com/r.png">"""
        val c = PageReader.parse(html, "https://shop.com/r")!!
        assertEquals("Rem 1/7 - Crystal Dress", c.name)
        assertEquals("https://cdn.com/r.png", c.images.single())
    }

    @Test fun titlesWithDashesKeepTheirEnd() =
        assertEquals("Mario - Super Smash Bros.", PageReader.parse("<title>Mario - Super Smash Bros.</title>", "https://a.b/")!!.name)

    @Test fun emptyPage() = assertNull(PageReader.parse("<html></html>", "https://a.b/"))

    @Test fun linksInSharedText() {
        assertEquals("https://a.com/x?y=1", PageReader.findLink("Look at this: https://a.com/x?y=1."))
        assertNull(PageReader.findLink("no link"))
    }
}
