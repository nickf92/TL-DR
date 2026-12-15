package it.tldl.app.ui

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * The screens take their texts from res/values/strings.xml: no text written straight into
 * a composable or an activity. Texts built from data (dates, durations, model names) and the
 * service's notification texts stay in Kotlin, where the unit tests check them.
 */
class NoHardcodedUiTextTest {

    private val sources = listOf(
        "MainActivity.kt",
        "TransparentShareActivity.kt",
        "ui/TranscriptionBottomSheet.kt",
        "ui/HistoryHome.kt",
        "ui/SettingsParts.kt",
        "ui/Wordmark.kt",
    ).map { File("src/main/java/it/tldl/app/$it") }

    /**
     * A UI call given a string literal that starts with a capital letter, e.g. Text("Copia").
     * Animation labels ("contentStateTransition") start lowercase and are not shown.
     */
    private val literalText = Regex(
        """(Text|Image|showSnackbar|SettingsSection|setTitle|setPositiveButton|setNegativeButton|createChooser)\(\s*(\w+\s*,\s*)?"\p{Lu}""" +
            """|(contentDescription|title|label|description|placeholder|message|actionLabel|onClickLabel)\s*=\s*"\p{Lu}""" +
            """|Toast\.makeText\([^,]+,\s*"\p{Lu}"""
    )

    @Test
    fun `screens have no text written in the code`() {
        val found = sources.flatMap { file ->
            assertTrue("Missing ${file.path}", file.exists())
            // The previews at the end of a file may use sample data.
            file.readLines().takeWhile { !it.trimStart().startsWith("@Preview") }.mapIndexedNotNull { index, line ->
                if (literalText.containsMatchIn(line)) "${file.name}:${index + 1}: ${line.trim()}" else null
            }
        }
        assertTrue("Texts to move to strings.xml:\n" + found.joinToString("\n"), found.isEmpty())
    }
}
