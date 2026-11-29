package com.game.tcg

import com.game.tcg.core.model.Element
import com.game.tcg.persistence.InMemorySaveStore
import com.game.tcg.ui.CollectionCatalog
import com.game.tcg.ui.TcgGameViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/**
 * v0.8.0 도감 검색 · 필터 · 즐겨찾기.
 *
 * - 이름/칭호/번호 부분 일치 검색
 * - 속성·성급·보유 필터와 함께 적용
 * - ⭐ 즐겨찾기 토글 + 저장 유지(앱 재실행)
 */
class CollectionSearchFavoriteTest {

    private val profiles = TcgGameViewModel.profiles()
    private val owned = setOf(1, 2, 3, 200)

    private fun newGame(store: InMemorySaveStore? = null) = TcgGameViewModel(
        random = Random(21),
        initialOwnedCardIds = listOf(3, 1, 2),
        introAlreadySeen = true,
        saveStore = store
    )

    // ── 검색 ────────────────────────────────────────────────────────────

    @Test
    fun `이름 부분 일치로 찾는다`() {
        val seraph = profiles.first { it.cardId == 1 }
        assertTrue("이름의 일부", CollectionCatalog.matchesQuery(seraph, "세라"))
        assertTrue("칭호의 일부", CollectionCatalog.matchesQuery(seraph, seraph.title.take(2)))
        assertTrue("번호 그대로", CollectionCatalog.matchesQuery(seraph, "1"))
        assertTrue("#번호 표기", CollectionCatalog.matchesQuery(seraph, "#1"))
        assertFalse("없는 이름", CollectionCatalog.matchesQuery(seraph, "존재하지않는이름"))
    }

    @Test
    fun `빈 검색어는 모두 통과하고 공백은 무시한다`() {
        assertTrue(CollectionCatalog.isEmptyQuery("   "))
        assertTrue(CollectionCatalog.matchesQuery(profiles.first(), "  "))
        val spaced = CollectionCatalog.applyFilters(profiles, query = "   ")
        assertEquals(profiles.size, spaced.size)
    }

    @Test
    fun `검색은 다른 필터와 함께 적용된다`() {
        val element = Element.FIRE
        val result = CollectionCatalog.applyFilters(
            profiles = profiles,
            element = element,
            query = "아",
            ownedOnly = false
        )
        assertTrue("결과는 모두 화염", result.all { it.element == element })
        assertTrue("결과는 모두 검색어 포함", result.all { CollectionCatalog.matchesQuery(it, "아") })
    }

    @Test
    fun `검색 결과가 없으면 빈 목록`() {
        val result = CollectionCatalog.applyFilters(profiles, query = "zzzz없는캐릭터")
        assertTrue(result.isEmpty())
    }

    // ── 즐겨찾기 필터 ────────────────────────────────────────────────────

    @Test
    fun `즐겨찾기만 보기 필터`() {
        val favorites = setOf(1, 200)
        val result = CollectionCatalog.applyFilters(
            profiles = profiles,
            favoritesOnly = true,
            favoriteIds = favorites
        )
        assertEquals(2, result.size)
        assertEquals(setOf(1, 200), result.map { it.cardId }.toSet())
    }

    @Test
    fun `즐겨찾기 토글은 더하고 빼며 번호를 유지한다`() {
        var set = emptySet<Int>()
        set = CollectionCatalog.toggleFavorite(set, 5)
        assertTrue(5 in set)
        set = CollectionCatalog.toggleFavorite(set, 9)
        assertEquals(setOf(5, 9), set)
        set = CollectionCatalog.toggleFavorite(set, 5)
        assertEquals(setOf(9), set)
        assertEquals("잘못된 번호는 무시", set, CollectionCatalog.toggleFavorite(set, 0))
    }

    @Test
    fun `즐겨찾기 우선 정렬은 별표 카드를 앞으로 모은다`() {
        val ordered = CollectionCatalog.orderFavoritesFirst(profiles.take(10), setOf(7, 9))
        assertEquals(listOf(7, 9), ordered.take(2).map { it.cardId })
    }

    // ── ViewModel · 저장 ────────────────────────────────────────────────

    @Test
    fun `즐겨찾기는 상태에 반영되고 앱을 다시 켜도 유지된다`() {
        val store = InMemorySaveStore()
        val first = newGame(store)
        first.toggleFavorite(3)
        first.toggleFavorite(200)
        assertEquals(setOf(3, 200), first.uiState.value.favoriteCardIds)

        val second = newGame(store)
        assertEquals("저장에서 복원", setOf(3, 200), second.uiState.value.favoriteCardIds)

        second.toggleFavorite(3)
        assertEquals(setOf(200), second.uiState.value.favoriteCardIds)
    }

    @Test
    fun `새 게임은 즐겨찾기를 초기화한다`() {
        val vm = newGame()
        vm.toggleFavorite(3)
        vm.toggleFavorite(9)
        assertTrue(vm.uiState.value.favoriteCardIds.isNotEmpty())

        vm.resetGame()
        assertTrue("새 게임은 별표도 지운다", vm.uiState.value.favoriteCardIds.isEmpty())
    }

    @Test
    fun `보유하지 않은 캐릭터도 즐겨찾기할 수 있다`() {
        val vm = newGame()
        vm.toggleFavorite(200)
        assertTrue("미보유 캐릭터도 별표 가능", 200 in vm.uiState.value.favoriteCardIds)
    }
}
