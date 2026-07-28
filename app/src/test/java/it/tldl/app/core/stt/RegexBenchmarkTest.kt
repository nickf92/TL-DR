package it.tldl.app.core.stt

import org.junit.Test

class RegexBenchmarkTest {
    @Test
    fun benchmark() {
        val text = "ehm ciao come stai? ah, io bene. diciamo che oggi è una bella giornata."

        // Warmup
        for (i in 0..1000) {
            var cleaned = text
            cleaned = cleaned.replace(Regex("(?i)(?<=^|[\\s,.?!])(ehm|ehmm|ah|umm?|cioè|mmm?|eh|praticamente|diciamo|insomma|guardi|senta|tipo)(?=$|[\\s,.?!])[\\s,]*"), "")
            cleaned = cleaned.replace(Regex("\\s+([,.?!])"), "$1")
            cleaned = cleaned.replace(Regex("([,.?!])([^\\s0-9])"), "$1 $2")
            cleaned = cleaned.replace(Regex("(^|[.?!]\\s+)([a-zàèéìòù])")) { match ->
                match.groupValues[1] + match.groupValues[2].uppercase()
            }
            cleaned = cleaned.replace(Regex("\\s+"), " ").trim()
        }

        val fillerRegexPre = Regex("(?i)(?<=^|[\\s,.?!])(ehm|ehmm|ah|umm?|cioè|mmm?|eh|praticamente|diciamo|insomma|guardi|senta|tipo)(?=$|[\\s,.?!])[\\s,]*")
        val punct1Pre = Regex("\\s+([,.?!])")
        val punct2Pre = Regex("([,.?!])([^\\s0-9])")
        val capPre = Regex("(^|[.?!]\\s+)([a-zàèéìòù])")
        val spacePre = Regex("\\s+")

        for (i in 0..1000) {
            var cleaned = text
            cleaned = cleaned.replace(fillerRegexPre, "")
            cleaned = cleaned.replace(punct1Pre, "$1")
            cleaned = cleaned.replace(punct2Pre, "$1 $2")
            cleaned = cleaned.replace(capPre) { match ->
                match.groupValues[1] + match.groupValues[2].uppercase()
            }
            cleaned = cleaned.replace(spacePre, " ").trim()
        }

        val startOld = System.nanoTime()
        for (i in 0..10000) {
            var cleaned = text
            cleaned = cleaned.replace(Regex("(?i)(?<=^|[\\s,.?!])(ehm|ehmm|ah|umm?|cioè|mmm?|eh|praticamente|diciamo|insomma|guardi|senta|tipo)(?=$|[\\s,.?!])[\\s,]*"), "")
            cleaned = cleaned.replace(Regex("\\s+([,.?!])"), "$1")
            cleaned = cleaned.replace(Regex("([,.?!])([^\\s0-9])"), "$1 $2")
            cleaned = cleaned.replace(Regex("(^|[.?!]\\s+)([a-zàèéìòù])")) { match ->
                match.groupValues[1] + match.groupValues[2].uppercase()
            }
            cleaned = cleaned.replace(Regex("\\s+"), " ").trim()
        }
        val endOld = System.nanoTime()
        println("Old: ${(endOld - startOld) / 1000000} ms")


        val startNew = System.nanoTime()
        for (i in 0..10000) {
            var cleaned = text
            cleaned = cleaned.replace(fillerRegexPre, "")
            cleaned = cleaned.replace(punct1Pre, "$1")
            cleaned = cleaned.replace(punct2Pre, "$1 $2")
            cleaned = cleaned.replace(capPre) { match ->
                match.groupValues[1] + match.groupValues[2].uppercase()
            }
            cleaned = cleaned.replace(spacePre, " ").trim()
        }
        val endNew = System.nanoTime()
        println("New: ${(endNew - startNew) / 1000000} ms")
    }
}
