package com.example

import com.example.ai.KadixAiRepository
import com.example.data.catalog.KadixCatalog
import com.example.data.model.AppThemeMode
import com.example.data.model.LanguagePref
import com.example.data.model.MemoryCategory
import com.example.data.model.ResponseStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class KadixAiUnitTest {

    @Test
    fun `explore categories include all six required domains`() {
        val ids = KadixCatalog.exploreCategories.map { it.id }.toSet()
        assertEquals(
            setOf("education", "productivity", "writing", "creativity", "business", "technology"),
            ids
        )
        assertTrue(KadixCatalog.exploreCategories.all { it.prompts.isNotEmpty() })
    }

    @Test
    fun `home suggested prompts match expected count`() {
        assertEquals(5, KadixCatalog.homeSuggestedPrompts.size)
    }

    @Test
    fun `memory candidate detection triggers only on explicit user context statements`() {
        val repo = KadixAiRepository()
        val candidate = repo.detectMemoryCandidate("Please remember that my project is KADIX AI Android.")
        assertNotNull(candidate)
        assertEquals(MemoryCategory.PROJECT, candidate?.category)

        val bengaliCandidate = repo.detectMemoryCandidate("মনে রেখো আমি বাংলায় উত্তর পছন্দ করি।")
        assertNotNull(bengaliCandidate)
        assertEquals(MemoryCategory.LANGUAGE, bengaliCandidate?.category)

        val ordinaryQuestion = repo.detectMemoryCandidate("What is the capital of Bangladesh?")
        assertNull(ordinaryQuestion)
    }

    @Test
    fun `enum safe parsers fall back cleanly on unknown values`() {
        assertEquals(AppThemeMode.DARK, AppThemeMode.fromName("UNKNOWN"))
        assertEquals(LanguagePref.AUTO, LanguagePref.fromCode("fr"))
        assertEquals(ResponseStyle.BALANCED, ResponseStyle.fromCode("invalid"))
        assertEquals(MemoryCategory.GENERAL, MemoryCategory.fromCode("unknown"))
    }
}
