package de.fembiond.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CategoryGuessTest {
    private fun cat(text: String) = CategoryGuess.guess(text)?.first

    @Test
    fun bodyComplaintsAreNotFiledUnderMind() {
        assertEquals(Category.BODY, cat("diffuse Gliederschmerzen"))
        assertEquals(Category.BODY, cat("Schweißausbrüche"))
        assertEquals(Category.BODY, cat("Durchfall"))
        assertEquals(Category.BODY, cat("Wadenkrämpfe"))
        assertEquals(Category.BODY, cat("Übelkeit am Morgen"))
    }

    @Test
    fun moodWordsGoToMind() {
        assertEquals(Category.MIND, cat("Zukunftsangst"))
        assertEquals(Category.MIND, cat("Grübeln"))
        assertEquals(Category.MIND, cat("weinerlich"))
    }

    @Test
    fun circumstancesGoToLife() {
        assertEquals(Category.LIFE, cat("Überstunden"))
        assertEquals(Category.LIFE, cat("Streit mit Partner"))
    }

    @Test
    fun unknownWordsGetNoSuggestion() {
        assertNull(cat("Xyz"))
        assertNull(cat("ab"))
    }

    @Test
    fun onlyOfferedCategoriesAreSuggested() {
        // im Unruhe-Dialog stehen nur die Unruhe-Kategorien zur Wahl
        assertNull(CategoryGuess.guess("Kopfschmerzen", listOf(Category.PANIC_SYMPTOM)))
    }

    @Test
    fun diarrheaAndConstipationAreTermsOfTheirOwn() {
        val labels = Lexicon.entries.associateBy { it.label }
        assertEquals(Category.BODY, labels.getValue("Durchfall").category)
        assertEquals(Category.BODY, labels.getValue("Verstopfung").category)
        assertEquals(false, labels.getValue("Verdauungsprobleme").synonyms.any { it == "durchfall" || it == "verstopfung" })
    }
}
