package dev.kobbler.app.ui.dashboard

import dev.kobbler.app.data.LanguageChoice
import dev.kobbler.app.data.TitleChoices
import dev.kobbler.app.data.TitleFilter
import dev.kobbler.app.data.TitleList
import kotlin.test.Test
import kotlin.test.assertEquals

class LanguageFilterTest {
    private val languages = listOf(LanguageChoice("en", "English"), LanguageChoice("ja", "Japanese"))

    private fun field(usual: String, now: TitleFilter) =
        moreFields(now, TitleChoices(languages = languages, defaultLanguage = usual)).filterIsInstance<FilterField.Pick<TitleFilter>>().single { it.title == "Language" }

    @Test
    fun itOpensOnTheServersLanguageAndOnlyAsksForAnother() {
        for (list in TitleList.entries) for ((usual, said) in listOf("en" to "English", "ja" to "Japanese", "any" to "Any language")) {
            val opened = field(usual, TitleFilter(list))
            assertEquals(said, listOf(opened).said(emptyMap()), "on its heading")
            assertEquals(said to false, opened.value to opened.narrowed, "$list in $usual")
            assertEquals(said, opened.choices.first().label)
            assertEquals(setOf("English", "Japanese", "Any language"), opened.choices.map { it.label }.toSet())
            for (choice in opened.choices) {
                val asked = mapOf("English" to "en", "Japanese" to "ja", "Any language" to "any").getValue(choice.label).takeIf { it != usual }
                assertEquals(asked, choice.filter.params()["language"], "${choice.label} in $usual")
                assertEquals(choice.label to (asked != null), field(usual, choice.filter).let { it.value to it.narrowed })
            }
        }
    }
}
