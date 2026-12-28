package com.example.figfolio.lookup

/**
 * Shop titles pack everything into one line: "Funko POP! Animation: Naruto - Kakashi #182",
 * "Good Smile Company Nendoroid 1234 Hatsune Miku", "1/7 Scale Figure Rem".
 * This picks out the type, line, number, maker and scale.
 * Anything it misses can be filled in when reviewing the figure.
 */
object TitleParser {

    data class Parsed(
        val type: String? = null,
        val line: String? = null,
        val lineNumber: String? = null,
        val maker: String? = null,
        val scale: String? = null,
    )

    private class Range(val pattern: Regex, val type: String, val line: String?, val maker: String?)

    private fun rx(p: String) = Regex(p, RegexOption.IGNORE_CASE)

    // First match wins, so specific names come before general ones
    private val ranges = listOf(
        Range(rx("""\bnendoroid\s+doll\b"""), "Nendoroid", "Nendoroid Doll", "Good Smile Company"),
        Range(rx("""\bnendoroid\b"""), "Nendoroid", "Nendoroid", "Good Smile Company"),
        Range(rx("""\bfigma\b"""), "figma", "figma", "Max Factory"),
        Range(rx("""\bpop\s*up\s*parade\b"""), "Prize or budget figure", "POP UP PARADE", "Good Smile Company"),
        Range(rx("""\bfunko\b.*\bpop\b|\bpop!"""), "Funko Pop!", "Pop!", "Funko"),
        Range(rx("""\bamiibo\b"""), "amiibo", "amiibo", "Nintendo"),
        Range(rx("""\bs\.?\s?h\.?\s?figuarts\b"""), "Action figure", "S.H.Figuarts", "Bandai"),
        Range(rx("""\bmarvel legends\b"""), "Action figure", "Marvel Legends", "Hasbro"),
        Range(rx("""\bblack series\b"""), "Action figure", "Star Wars: The Black Series", "Hasbro"),
        Range(rx("""\blightning collection\b"""), "Action figure", "Power Rangers Lightning Collection", "Hasbro"),
        Range(rx("""\bmafex\b"""), "Action figure", "MAFEX", "Medicom Toy"),
        Range(rx("""\brevoltech\b"""), "Action figure", "Revoltech", "Kaiyodo"),
        Range(rx("""\bichiban\s*kuji\b"""), "Prize or budget figure", "Ichiban Kuji", "Bandai"),
        Range(rx("""\bfiguarts\s*zero\b"""), "Statue", "Figuarts ZERO", "Bandai"),
        Range(rx("""\bartfx\b"""), "Statue", "ARTFX", "Kotobukiya"),
        Range(rx("""\bportrait\.?\s*of\.?\s*pirates\b"""), "Scale figure", "Portrait.Of.Pirates", "MegaHouse"),
        Range(rx("""\b(?:gunpla|(?:hg|mg|rg|pg)\s+1/\d+|high grade|master grade|real grade|perfect grade)\b"""), "Model kit", "Gunpla", "Bandai"),
        Range(rx("""\bhot toys\b"""), "Action figure", null, "Hot Toys"),
        Range(rx("""\bneca\b"""), "Action figure", null, "NECA"),
        Range(rx("""\bmcfarlane\b"""), "Action figure", null, "McFarlane Toys"),
        Range(rx("""\bmodel kit\b"""), "Model kit", null, null),
        Range(rx("""\baction figures?\b"""), "Action figure", null, null),
        Range(rx("""\bstatue\b"""), "Statue", null, null),
        Range(rx("""\bprize figure\b"""), "Prize or budget figure", null, null),
    )

    private val makers = listOf(
        "Good Smile Company", "Max Factory", "Kotobukiya", "Alter", "MegaHouse", "Banpresto", "Bandai",
        "Aniplex", "FREEing", "Phat Company", "FuRyu", "SEGA", "Taito", "Kaiyodo", "Medicom Toy", "Hasbro",
        "Mattel", "Funko", "Nintendo", "NECA", "McFarlane Toys", "Hot Toys", "Sideshow", "Square Enix",
        "First 4 Figures", "Prime 1 Studio", "Iron Studios", "Diamond Select", "Jazwares", "Super7",
        "Threezero", "Storm Collectibles", "Wave", "Myethos", "Union Creative", "Orange Rouge", "Youtooz",
    )

    private val scale = Regex("""\b1\s*[/:]\s*(\d{1,3})\b""")
    private val hashNumber = Regex("""#\s?(\d{1,5}(?:-?[A-Za-z]{1,3})?)\b""")
    private val nendoNumber = rx("""\b(?:nendoroid|figma)\s+(?:no\.?\s*|#\s*)?(\d{1,4}(?:-?DX|[ab])?)\b""")
    private val popLine = rx("""\bpop!?\s+([A-Za-z&'. ]{2,24}?)\s*:""")

    fun parse(title: String, brand: String? = null): Parsed {
        val range = ranges.firstOrNull { it.pattern.containsMatchIn(title) }
        val number = nendoNumber.find(title)?.groupValues?.get(1) ?: hashNumber.find(title)?.groupValues?.get(1)
        val line = if (range?.type == "Funko Pop!") {
            popLine.find(title)?.groupValues?.get(1)?.trim()?.let { "Pop! $it" } ?: range.line
        } else {
            range?.line
        }
        val foundScale = scale.find(title)?.let { "1/" + it.groupValues[1] }
        val maker = brand?.trim()?.takeIf { it.isNotEmpty() && !it.equals("unknown", true) && !it.equals("n/a", true) }
            ?: makers.firstOrNull { Regex("""\b${Regex.escape(it)}\b""", RegexOption.IGNORE_CASE).containsMatchIn(title) }
            ?: range?.maker
        return Parsed(
            type = range?.type ?: if (foundScale != null) "Scale figure" else null,
            line = line,
            lineNumber = number,
            maker = maker,
            scale = foundScale,
        )
    }
}
