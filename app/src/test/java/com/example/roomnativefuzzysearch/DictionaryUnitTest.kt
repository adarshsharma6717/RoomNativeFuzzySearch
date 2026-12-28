package com.example.roomnativefuzzysearch

import com.example.roomnativefuzzysearch.ui.formatPartOfSpeech
import com.example.roomnativefuzzysearch.ui.parseSenses
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Fast JVM unit tests verifying SQL query generation thresholds and definition formatting helpers.
 */
class DictionaryUnitTest {

    @Test
    fun buildFuzzySearchQuery_shortInputUsesPrefixOnly() {
        val rawQuery = buildFuzzySearchQuery("ab")
        assertTrue(rawQuery.sql.contains("WHERE word LIKE ?"))
        assertFalse(rawQuery.sql.contains("levenshtein"))
    }

    @Test
    fun buildFuzzySearchQuery_longerInputUsesNativeLevenshtein() {
        val rawQuery = buildFuzzySearchQuery("dictonary")
        assertTrue(rawQuery.sql.contains("levenshtein(word, ?) <= ?"))
        assertTrue(rawQuery.sql.contains("LENGTH(word) BETWEEN ? AND ?"))
    }

    @Test
    fun formatPartOfSpeech_expandsCommonDictionaryAbbreviations() {
        assertEquals("noun", formatPartOfSpeech("n."))
        assertEquals("adjective", formatPartOfSpeech("a."))
        assertEquals("transitive verb", formatPartOfSpeech("v. t."))
        assertEquals("adverb", formatPartOfSpeech("adv."))
    }

    @Test
    fun parseSenses_splitsMultiSenseDefinitionsCleanly() {
        val senses = parseSenses("1. First meaning. • 2. Second meaning.")
        assertEquals(listOf("First meaning.", "Second meaning."), senses)
    }
}
