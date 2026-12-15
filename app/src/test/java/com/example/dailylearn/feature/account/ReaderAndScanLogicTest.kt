package com.example.dailylearn.feature.account

import com.example.dailylearn.feature.account.reader.PageTextSearch
import com.example.dailylearn.feature.account.reader.ReadingState
import com.example.dailylearn.feature.account.reader.ReadingStateMerge
import com.example.dailylearn.feature.account.reader.TextPages
import com.example.dailylearn.feature.account.scan.NormalizedPoint
import com.example.dailylearn.feature.account.scan.PageCorners
import com.example.dailylearn.feature.account.scan.ScanEdits
import com.example.dailylearn.feature.account.scan.ScanPage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReaderAndScanLogicTest {
    @Test
    fun paginatesTextAtWordBoundaries() {
        val text = (1..400).joinToString(" ") { "từ$it" }
        val pages = TextPages.paginate(text, pageCharacters = 200)
        assertTrue(pages.size > 1)
        assertTrue(pages.all { it.length <= 200 })
        assertEquals(text, pages.joinToString(" "))
        assertTrue(TextPages.paginate("  \n ").isEmpty())
    }

    @Test
    fun searchesPagesCaseInsensitively() {
        val pages = listOf("Định nghĩa đạo hàm.", "Quy tắc lũy thừa: d/dx(x^n). Ví dụ lũy THỪA bậc hai.")
        val hits = PageTextSearch.search(pages, "lũy thừa")
        assertEquals(1, hits.size)
        assertEquals(2, hits.single().pageNumber)
        assertEquals(2, hits.single().matchCount)
        assertTrue(PageTextSearch.search(pages, "tích phân").isEmpty())
        assertTrue(PageTextSearch.search(pages, "  ").isEmpty())
    }

    @Test
    fun mergesReadingStateByNewestSide() {
        val local = ReadingState(1, 5, positionUpdatedAtMillis = 200, bookmarks = listOf(2), bookmarksUpdatedAtMillis = 100)
        val remote = ReadingState(1, 9, positionUpdatedAtMillis = 150, bookmarks = listOf(3, 1), bookmarksUpdatedAtMillis = 300)
        val merged = ReadingStateMerge.merge(local, remote)!!
        assertEquals(5, merged.pageNumber)
        assertEquals(listOf(1, 3), merged.bookmarks)
        assertEquals(remote, ReadingStateMerge.merge(null, remote))
        assertNull(ReadingStateMerge.merge(null, null))
    }

    @Test
    fun validatesCorners() {
        assertTrue(PageCorners.FULL.isValid)
        val crossed = PageCorners.FULL.copy(topRight = NormalizedPoint(0f, 1f), bottomLeft = NormalizedPoint(1f, 0f))
        assertFalse(crossed.isValid)
        val tiny = PageCorners(NormalizedPoint(0.5f, 0.5f), NormalizedPoint(0.6f, 0.5f), NormalizedPoint(0.6f, 0.6f),
            NormalizedPoint(0.5f, 0.6f))
        assertFalse(tiny.isValid)
        assertEquals(NormalizedPoint(1f, 0f), PageCorners.FULL.with(0, NormalizedPoint(1.4f, -2f)).topLeft)
    }

    @Test
    fun rotatesReordersAndSizesPages() {
        assertEquals(90, ScanEdits.rotate(0, clockwise = true))
        assertEquals(270, ScanEdits.rotate(0, clockwise = false))
        assertEquals(0, ScanEdits.rotate(270, clockwise = true))
        val pages = listOf("a", "b", "c").map { ScanPage(it, it) }
        assertEquals(listOf("b", "a", "c"), ScanEdits.move(pages, "a", 1).map { it.pageId })
        assertEquals(listOf("c", "a", "b"), ScanEdits.move(pages, "c", -5).map { it.pageId })
        assertEquals(pages, ScanEdits.move(pages, "missing", 1))
        assertEquals(1000 to 2000, ScanEdits.correctedSize(PageCorners.FULL, 1000, 2000))
    }

    @Test
    fun contrastMatrixKeepsMidGreyAndAlpha() {
        val matrix = ScanEdits.contrastMatrix(2f)
        val grey = 128f * (matrix[0] + matrix[1] + matrix[2]) + matrix[4]
        assertEquals(128f, grey, 0.5f)
        assertEquals(1f, matrix[18], 0f)
    }
}
