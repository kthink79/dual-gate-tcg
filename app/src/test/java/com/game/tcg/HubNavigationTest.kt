package com.game.tcg

import com.game.tcg.ui.LobbyAlert
import com.game.tcg.ui.LobbyDestination
import com.game.tcg.ui.LobbyHub
import com.game.tcg.ui.TcgGameViewModel
import com.game.tcg.ui.urgentHubsOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 2026-12-04 v0.9.4 — 메뉴 단순화(메인 탭 4개) 검증.
 *
 * 사용자 요청: 「UI와 메뉴 구성을 더 간단하고 직관적으로 — 3~4개 핵심 탭으로」.
 * 여기서는 Compose 없이 계산되는 내비게이션 구조만 고정한다.
 *
 *  · 하단 탭 4개 = ⚔ 전투 · ⚒ 덱·성장 · 🃏 도감·탐험 · 🛒 상점
 *  · 기존 10개 기능 화면은 **전부** 정확히 한 탭에 들어간다 (기능 손실 없음)
 *  · 탭을 누르면 그 탭의 첫 화면이 열린다
 */
class HubNavigationTest {

    @Test
    fun `하단 탭은 전투 덱성장 도감탐험 상점 네 개다`() {
        assertEquals(
            listOf("전투", "덱·성장", "도감·탐험", "상점"),
            LobbyHub.entries.map { it.label }
        )
        assertEquals(listOf("⚔", "⚒", "🃏", "🛒"), LobbyHub.entries.map { it.icon })
    }

    @Test
    fun `전투 탭은 스테이지 레이드 시나리오 이계 전투를 담는다`() {
        assertEquals(
            listOf(
                LobbyDestination.STAGE,
                LobbyDestination.RAID,
                LobbyDestination.SCENARIO,
                LobbyDestination.BATTLE
            ),
            LobbyHub.BATTLE.destinations
        )
        assertEquals(LobbyDestination.STAGE, LobbyHub.BATTLE.home)
        assertEquals(
            listOf("스테이지", "레이드", "시나리오", "이계 전투"),
            LobbyHub.BATTLE.tabs.map { it.second }
        )
    }

    @Test
    fun `덱성장 탭은 덱과 성장을 담는다`() {
        assertEquals(
            listOf(LobbyDestination.DECK, LobbyDestination.GROWTH),
            LobbyHub.GROWTH.destinations
        )
        assertEquals(LobbyDestination.DECK, LobbyHub.GROWTH.home)
    }

    @Test
    fun `도감탐험 탭은 도감 탐험 현실 소환을 담는다`() {
        assertEquals(
            listOf(
                LobbyDestination.COLLECTION,
                LobbyDestination.EXPLORATION,
                LobbyDestination.REAL_WORLD
            ),
            LobbyHub.ARCHIVE.destinations
        )
        assertEquals(LobbyDestination.COLLECTION, LobbyHub.ARCHIVE.home)
    }

    @Test
    fun `기존 기능 화면 열 개가 빠짐없이 한 탭씩에 들어간다`() {
        assertTrue("모든 기능 화면이 정확히 한 허브에 속한다", LobbyHub.coversEveryDestination())

        val covered = LobbyHub.entries.flatMap { it.destinations }.toSet()
        assertEquals(
            LobbyDestination.entries.filter { it != LobbyDestination.LOBBY }.toSet(),
            covered
        )
        // 실수로 두 탭에 중복 배치되지 않는다
        assertEquals(covered.size, LobbyHub.entries.sumOf { it.destinations.size })
    }

    @Test
    fun `화면에서 소속 탭을 찾을 수 있고 로비는 어느 탭도 아니다`() {
        assertEquals(LobbyHub.BATTLE, LobbyDestination.STAGE.hub)
        assertEquals(LobbyHub.BATTLE, LobbyDestination.BATTLE.hub)
        assertEquals(LobbyHub.GROWTH, LobbyDestination.DECK.hub)
        assertEquals(LobbyHub.GROWTH, LobbyDestination.GROWTH.hub)
        assertEquals(LobbyHub.ARCHIVE, LobbyDestination.COLLECTION.hub)
        assertEquals(LobbyHub.ARCHIVE, LobbyDestination.EXPLORATION.hub)
        assertEquals(LobbyHub.ARCHIVE, LobbyDestination.REAL_WORLD.hub)
        assertEquals(LobbyHub.SHOP, LobbyDestination.SHOP.hub)
        assertNull("메인 로비는 하단 탭에 속하지 않는다", LobbyDestination.LOBBY.hub)
    }

    @Test
    fun `탭의 첫 화면을 열면 그 화면에서 시작한다`() {
        val vm = TcgGameViewModel()
        LobbyHub.entries.forEach { hub ->
            vm.openScreen(hub.home)
            assertEquals(hub.home, vm.uiState.value.currentScreen)
            assertTrue(vm.uiState.value.statusMessage.startsWith("[${hub.home.label}]"))
        }
    }

    @Test
    fun `로비 이어서 전투 버튼은 앞 스테이지를 골라 스테이지 화면을 연다`() {
        val vm = TcgGameViewModel()
        val front = vm.uiState.value.frontStageNumber

        vm.continueCampaign()

        assertEquals(LobbyDestination.STAGE, vm.uiState.value.currentScreen)
        assertEquals("앞 스테이지가 선택된다", front, vm.uiState.value.selectedStageDefinition.number)
    }

    @Test
    fun `급한 알림이 있는 탭만 빨간 점으로 표시된다`() {
        val alerts = listOf(
            LobbyAlert("긴급 보급", LobbyDestination.STAGE, isUrgent = true),
            LobbyAlert("기억의 잔향", LobbyDestination.REAL_WORLD),
            LobbyAlert("주간 레이드", LobbyDestination.RAID)
        )

        assertEquals(setOf(LobbyHub.BATTLE), urgentHubsOf(alerts))
        assertEquals(
            "급하지 않은 알림은 표시하지 않는다",
            emptySet<LobbyHub>(),
            urgentHubsOf(alerts.filterNot { it.isUrgent })
        )
    }

    @Test
    fun `로비 기본 상태에서도 내비게이션 구조가 깨지지 않는다`() {
        val vm = TcgGameViewModel()
        val state = vm.uiState.value
        assertEquals(LobbyDestination.LOBBY, state.currentScreen)
        assertNotNull(state.lobbyHero)
        // 다음 스테이지 안내가 기본 경보로 남아 있다(탭 빨간 점 계산이 빈 리스트에서도 안전)
        assertTrue(state.lobbyAlerts.isNotEmpty())
        assertNotNull(urgentHubsOf(state.lobbyAlerts))
    }
}
