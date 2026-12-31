package com.bedrock.addonsmanager

import androidx.compose.ui.graphics.Color
import com.bedrock.addonsmanager.core.curseforge.CurseForgeClient
import com.bedrock.addonsmanager.core.curseforge.CurseForgeRepository
import com.bedrock.addonsmanager.data.model.WorldPackEntry
import com.bedrock.addonsmanager.data.source.ModRepository
import com.bedrock.addonsmanager.data.source.RemoteFileEntry
import com.bedrock.addonsmanager.ui.screens.formatIsoDateShort
import com.bedrock.addonsmanager.ui.screens.formatWorldModifiedDate
import com.bedrock.addonsmanager.ui.theme.bestOnColor
import com.bedrock.addonsmanager.ui.theme.contrastRatio
import com.bedrock.addonsmanager.ui.viewmodel.CurseForgeBrowseViewModel
import com.bedrock.addonsmanager.ui.viewmodel.CurseForgeDetailViewModel
import com.bedrock.addonsmanager.ui.viewmodel.MainViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

class RefactorLogicTest {

    @Test
    fun parseRetryAfter_secondsAndGarbage() {
        val now = 1_700_000_000_000L
        assertEquals(30, CurseForgeClient.parseRetryAfterValue("30", now))
        assertEquals(1, CurseForgeClient.parseRetryAfterValue("0", now))
        assertEquals(60, CurseForgeClient.parseRetryAfterValue(null, now))
        assertEquals(60, CurseForgeClient.parseRetryAfterValue("soon", now))
    }

    @Test
    fun parseRetryAfter_httpDate() {
        val now = Instant.parse("2026-12-31T12:00:00Z").toEpochMilli()
        val future = DateTimeFormatter.RFC_1123_DATE_TIME.format(
            Instant.ofEpochMilli(now + 90_000).atZone(ZoneOffset.UTC)
        )
        assertEquals(90, CurseForgeClient.parseRetryAfterValue(future, now))
        val past = DateTimeFormatter.RFC_1123_DATE_TIME.format(
            Instant.ofEpochMilli(now - 90_000).atZone(ZoneOffset.UTC)
        )
        assertEquals(60, CurseForgeClient.parseRetryAfterValue(past, now))
    }

    @Test
    fun cacheMaxAge_rewritesUncacheableOnly() {
        assertEquals(600, CurseForgeClient.cacheMaxAgeSeconds("/v1/categories", null))
        assertEquals(600, CurseForgeClient.cacheMaxAgeSeconds("/v1/games/78022/versions", "private"))
        assertEquals(120, CurseForgeClient.cacheMaxAgeSeconds("/v1/mods/search", "no-store"))
        assertEquals(120, CurseForgeClient.cacheMaxAgeSeconds("/v1/mods/1", "no-cache"))
        assertNull(CurseForgeClient.cacheMaxAgeSeconds("/v1/mods/search", "public, max-age=300"))
    }

    @Test
    fun semVerComparator_descending() {
        val sorted = listOf("1.20.1", "1.21", "1.9.0", "1.21.2", "2.0")
            .sortedWith(CurseForgeClient.SemVerComparator())
        assertEquals(listOf("2.0", "1.21.2", "1.21", "1.20.1", "1.9.0"), sorted)
    }

    @Test
    fun searchKey_normalizesQuery() {
        val repo = CurseForgeRepository()
        val a = repo.buildSearchKey("  Dragon   Mod ", 0, listOf(2, 1), listOf("1.21"), 0, 20, "2", "desc")
        val b = repo.buildSearchKey("dragon mod", 0, listOf(1, 2), listOf("1.21"), 0, 20, "2", "desc")
        assertEquals(a, b)
    }

    @Test
    fun directorySignature_sensitiveToMetadata() {
        val base = listOf(
            RemoteFileEntry("a", "/a", true, lastModified = 100, size = 0),
            RemoteFileEntry("b.mcpack", "/b.mcpack", false, lastModified = 200, size = 42)
        )
        val same = base.map { it.copy() }
        assertEquals(
            ModRepository.computeDirectorySignature(base),
            ModRepository.computeDirectorySignature(same)
        )
        assertNotEquals(
            ModRepository.computeDirectorySignature(base),
            ModRepository.computeDirectorySignature(base.map { it.copy(size = it.size + 1) })
        )
        assertNotEquals(
            ModRepository.computeDirectorySignature(base),
            ModRepository.computeDirectorySignature(base.reversed())
        )
    }

    @Test
    fun mergeWorldPackEntries_noOpAndChanges() {
        val existing = listOf(
            WorldPackEntry(packId = "aaa", version = listOf(1, 0, 0), subpack = "hd"),
            WorldPackEntry(packId = "bbb", version = listOf(2, 0, 0))
        )
        // Activating an already-active pack and deactivating an absent one is a no-op.
        assertEquals(
            existing,
            ModRepository.mergeWorldPackEntries(
                existing,
                packsToActivate = listOf("aaa" to listOf(1, 0, 0)),
                deactivateUuids = setOf("missing")
            )
        )
        val merged = ModRepository.mergeWorldPackEntries(
            existing,
            packsToActivate = listOf("ccc" to listOf(3, 1, 0)),
            deactivateUuids = setOf("bbb")
        )
        assertEquals(listOf("aaa", "ccc"), merged.map { it.packId })
        assertEquals("hd", merged.first().subpack)
    }

    @Test
    fun staleOrFresh_keepsStaleOnFailure() {
        assertEquals(listOf(1), MainViewModel.staleOrFresh(Result.success(listOf(1)), listOf(9)))
        assertEquals(
            listOf(9),
            MainViewModel.staleOrFresh(Result.failure(RuntimeException("x")), listOf(9))
        )
    }

    @Test
    fun paginationMath() {
        assertEquals(0, CurseForgeBrowseViewModel.indexForPage(0))
        assertEquals(40, CurseForgeBrowseViewModel.indexForPage(2))
        assertEquals(1, CurseForgeBrowseViewModel.calculateTotalPages(0, 20))
        assertEquals(3, CurseForgeBrowseViewModel.calculateTotalPages(41, 20))
        assertEquals(500, CurseForgeBrowseViewModel.calculateTotalPages(999_999, 20))
    }

    @Test
    fun extractYouTubeIds_dedupes() {
        val html = """
            <iframe src="https://www.youtube.com/embed/abcdefghijk"></iframe>
            <a href="https://youtu.be/abcdefghijk">again</a>
            https://www.youtube.com/watch?v=12345678901
        """.trimIndent()
        assertEquals(
            listOf("abcdefghijk", "12345678901"),
            CurseForgeDetailViewModel.extractYouTubeIds(html)
        )
        assertTrue(CurseForgeDetailViewModel.extractYouTubeIds("").isEmpty())
    }

    @Test
    fun bestOnColor_picksHigherContrast() {
        assertEquals(Color.White, bestOnColor(Color.Black))
        assertEquals(Color.Black, bestOnColor(Color.White))
        // Mid-tone emerald: black text beats white (white was ~2.5:1).
        val emerald = Color(0xFF10B981)
        assertEquals(Color.Black, bestOnColor(emerald))
        assertTrue(contrastRatio(emerald, Color.Black) > contrastRatio(emerald, Color.White))
    }

    @Test
    fun formatIsoDateShort_localizedAndFallback() {
        assertEquals(
            "12/31/26",
            formatIsoDateShort("2026-12-31T10:15:00Z", Locale.US)
        )
        assertEquals("not-a-date", formatIsoDateShort("not-a-dateT10:00", Locale.US))
    }

    @Test
    fun formatWorldModifiedDate_usesLocaleAndZone() {
        val epoch = Instant.parse("2026-12-31T12:00:00Z").toEpochMilli()
        val formatted = formatWorldModifiedDate(epoch, Locale.US, ZoneId.of("UTC"))
        assertTrue(formatted.contains("2026"))
        assertTrue(formatted.contains("Dec"))
    }
}
