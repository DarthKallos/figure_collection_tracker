package com.example.figfolio.lookup

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ProductSearchTest {

    @get:Rule val folder = TemporaryFolder()

    private val day = 24 * 60 * 60 * 1000L
    private var time = 1_800_000_000_000L
    private val asked = mutableListOf<String>()
    private var answer: (String) -> Web.Response = { found }
    private var key = ""

    private val found = Web.Response(200, """{"code":"OK","items":[{"title":"Funko Pop! Rem Vinyl Figure","upc":"889698473941",
        "images":["https://x.test/a.jpg"],"offers":[{"merchant":"SomeShop"}]}]}""")
    private val nothing = Web.Response(200, """{"code":"OK","total":0,"items":[]}""")
    private val dailyLimit = Web.Response(429, """{"code":"EXCEED_LIMIT"}""", mapOf("retry-after" to "38230.427"))
    private val tooFast = Web.Response(429, """{"code":"TOO_FAST"}""", mapOf("Retry-After" to "0.5"))
    private val backupHit = Web.Response(200, """{"success":true,"items":[
        {"barcode":"1","title":"Rem mug","description":""},{"barcode":"2","title":"Rem figure","description":""}]}""")

    private fun cache(max: Int = 300, bytes: Long = 5_000_000) = LookupCache(folder.root, max, bytes) { time }
    private fun search() = ProductSearch(cache(), { key }, { time }) { url, _ -> asked += url; answer(url) }

    @Test fun repeatsAreFreeEvenAfterARestart() = runBlocking {
        val first = search().byName("Rem  Nendoroid")
        assertEquals(first, search().byName("rem nendoroid "))
        assertEquals(1, asked.size)
        assertEquals(listOf("https://x.test/a.jpg"), first.candidates.single().images)
        assertFalse(folder.root.listFiles()!!.single().readText().contains("SomeShop"))
    }

    @Test fun missesAreAskedAgainSooner() = runBlocking {
        answer = { nothing }
        val s = search()
        s.byBarcode("1"); s.byBarcode("1")
        assertEquals(1, asked.size)
        time += 4 * day
        s.byBarcode("1")
        assertEquals(2, asked.size)
    }

    @Test fun oldAnswersAreRefreshedOrReusedWhenLimited() = runBlocking {
        val s = search()
        s.byName("rem")
        time += 61 * day
        answer = { dailyLimit }
        val again = s.byName("rem")
        assertEquals(2, asked.size)
        assertEquals(1, again.candidates.size)
        assertNull(again.problem)
    }

    @Test fun problemsAreNotRemembered() = runBlocking {
        val s = search()
        for (bad in listOf(dailyLimit, Web.Response(0, ""), Web.Response(500, ""), Web.Response(200, "<html>Sign in</html>"))) {
            answer = { bad }
            assertNotNull(s.byBarcode("1").problem)
        }
        answer = { found }
        assertEquals(1, s.byBarcode("1").candidates.size)
    }

    @Test fun saysWhichDailyLimitWasHit() = runBlocking {
        answer = { dailyLimit }
        assertTrue(search().byName("rem").problem!!.startsWith("You've used today's free name searches."))
        assertTrue(search().byBarcode("1").problem!!.startsWith("You've used today's free barcode lookups."))
        assertEquals(2, asked.size)
    }

    @Test fun waitsOutAShortLimit() = runBlocking {
        answer = { if (asked.size == 1) tooFast else found }
        val waits = mutableListOf<Int>()
        assertEquals(1, search().byBarcode("1", waits::add).candidates.size)
        assertEquals(2, waits.first())
        assertEquals(2, asked.size)
    }

    @Test fun spacesOutRequests() = runBlocking {
        val pacer = Pacer(2, 400)
        val waits = mutableListOf<Int>()
        val start = System.currentTimeMillis()
        repeat(2) { pacer.take(waits::add) }
        assertTrue(waits.isEmpty())
        pacer.take(waits::add)
        assertTrue(System.currentTimeMillis() - start >= 400)
        assertFalse(waits.isEmpty())
    }

    @Test fun backupIsOnlyUsedWithAKeyAndWhenNeeded() = runBlocking {
        answer = { if ("upcdatabase.org" in it) backupHit else dailyLimit }
        assertTrue(search().byName("rem").candidates.isEmpty())
        assertEquals(1, asked.size)
        key = "k"
        val hits = search().byName("rem")
        assertEquals(listOf("Rem figure", "Rem mug"), hits.candidates.map { it.name })
        assertNull(hits.problem)

        asked.clear()
        answer = { found }
        search().byName("kakashi")
        assertEquals(1, asked.size)
    }

    @Test fun backupProblems() = runBlocking {
        key = "k"
        answer = { if ("upcdatabase.org" in it) Web.Response(403, "{}") else nothing }
        assertTrue(search().byBarcode("1").problem!!.contains("Settings"))
        answer = { if ("upcdatabase.org" in it) Web.Response(404, "{}") else nothing }
        assertEquals(LookupResult(emptyList()), search().byBarcode("1"))
        // Both answers are now remembered
        val before = asked.size
        search().byBarcode("1")
        assertEquals(before, asked.size)
    }

    @Test fun backupProduct() {
        val c = UpcDatabase.parse("""{"success":"true","barcode":"0111222333446","title":"Hatsune Miku Nendoroid 33",
            "brand":"Good Smile Company","images":["http://x.test/m.jpg"]}""")!!.single()
        assertEquals("https://x.test/m.jpg", c.images.single())
        assertEquals("0111222333446", c.barcode)
        assertNull(UpcDatabase.parse("""{"success":false}"""))
    }

    @Test fun keyCheck() = runBlocking {
        assertNull(ProductSearch.checkFallbackKey("k") { _, _ -> Web.Response(404, "") })
        assertNotNull(ProductSearch.checkFallbackKey("k") { _, _ -> Web.Response(403, "") })
        assertNotNull(ProductSearch.checkFallbackKey("k") { _, _ -> Web.Response(200, "<html>") })
    }

    @Test fun cacheClearsTheLeastRecentlyUsed() {
        val c = cache(max = 3)
        for (k in listOf("a", "b", "c")) { c.put(k, k, false); time += 5000 }
        c.get("a"); time += 5000
        c.put("d", "d", false)
        assertNull(c.get("b"))
        assertEquals("a", c.get("a")!!.body)
        assertEquals(3, folder.root.listFiles()!!.size)
    }

    @Test fun cacheStaysUnderItsSize() {
        val c = cache(bytes = 2_000)
        repeat(20) { c.put("k$it", "x".repeat(500), false); time += 5000 }
        assertTrue(folder.root.listFiles()!!.sumOf { it.length() } <= 2_000)
        assertNotNull(c.get("k19"))
    }
}
