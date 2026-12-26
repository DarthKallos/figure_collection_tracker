package com.example.figfolio.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class FigureCsvTest {

    private val rem = Figure(
        name = "Rem, \"Crystal Dress\"", character = "Rem", franchise = "Re:ZERO", type = "Scale figure",
        line = "", lineNumber = "1234-DX", maker = "Good Smile Company", scale = "1/7", barcode = "4580416940000",
        releaseDate = "2023-05", condition = BoxCondition.BOXED, quantity = 2, pricePaid = 189.5, value = 240.0,
        description = "Line one\nline two", infoUrl = "https://example.com/rem", imageUrl = "https://example.com/rem.jpg",
        status = FigureStatus.FOR_TRADE, notes = "=SUM(A1), 日本語", dateAdded = 0,
    )

    @Test fun exportReadsBackTheSame() {
        val back = FigureCsv.read(FigureCsv.write(listOf(rem)))!!.single()
        assertEquals(rem.copy(line = null, dateAdded = back.dateAdded), back)
    }

    @Test fun formulasAreMadeSafe() = assertTrue(FigureCsv.write(listOf(rem)).contains("\"'=SUM(A1), 日本語\""))

    @Test fun columnsInAnyOrderAndUnknownOnesIgnored() {
        val f = FigureCsv.read("Shoe size,maker,NAME\r\n9,Alter,Saber\r\n,,\r\n")!!.single()
        assertEquals("Saber", f.name)
        assertEquals("Alter", f.maker)
        assertEquals(FigureStatus.OWNED, f.status)
    }

    @Test fun otherFilesAreRejected() = assertNull(FigureCsv.read("Title,Author(s)\r\nDune,Frank Herbert"))

    @Test fun starterFileHasTheSavedMario() {
        val f = FigureCsv.read(File("src/main/assets/starter.csv").readText())!!.single()
        assertEquals("Mario - Super Smash Bros. Series", f.name)
        assertEquals("amiibo", f.type)
        assertEquals("Nintendo", f.maker)
        assertEquals("2014-11-21", f.releaseDate)
        assertEquals(FigureStatus.OWNED, f.status)
        assertEquals("https://amiibo.life/amiibo/super-smash-bros/mario", f.infoUrl)
    }

    @Test fun textList() = assertEquals(
        "Wanted (1 figure)\n\n• Miku from Vocaloid (Nendoroid #33, Sealed)\n",
        FigureCsv.text(
            listOf(Figure(name = "Miku", franchise = "Vocaloid", type = "Nendoroid", lineNumber = "33", condition = BoxCondition.SEALED)),
            "Wanted",
        ),
    )

    @Test fun prices() {
        assertEquals(24.99, parsePrice("$24.99")!!, 0.0)
        assertEquals(1299.0, parsePrice("1,299.00")!!, 0.0)
        assertEquals(1299.0, parsePrice("1,299")!!, 0.0)
        assertEquals(24.9, parsePrice("24,9")!!, 0.0)
        assertEquals(1299.5, parsePrice("1.299,50")!!, 0.0)
        assertNull(parsePrice(""))
    }

    @Test fun totalCountsOnlyFiguresInHand() {
        val list = listOf(rem, Figure(name = "a", value = 10.0), Figure(name = "b", value = 99.0, status = FigureStatus.WANTED))
        assertEquals(490.0, list.totalValue()!!, 0.0)
        assertNull(listOf(Figure(name = "c")).totalValue())
    }
}
