package com.game.tcg

import com.game.tcg.core.engine.NearDeathRule
import com.game.tcg.core.model.CardCatalog
import com.game.tcg.core.model.Element
import com.game.tcg.core.model.VisualState
import com.game.tcg.ui.CharacterArtRegistry
import com.game.tcg.ui.LobbyDestination
import com.game.tcg.ui.TcgGameViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/**
 * 2026-12-02 v0.9.0 대기열 8건 중 전투 흐름 2건 검증.
 *
 *  - `tcg-feature-prebattle-scout` — 출전 전 상대 덱 확인 후 「전투 시작 / 철수」
 *  - `tcg-feature-near-death-retreat` — 사망 위기에서 즉시 상실 대신 「후퇴 / 계속」
 *
 * 그리고 같은 빌드에 탑재한 신규 6인(No.222~227), v0.9.1 신규 2인(No.228~229), v0.9.2 신규 3인(No.230~232)의 등록 상태를 함께 확인한다.
 */
class PrebattleScoutAndNearDeathTest {

    private fun vm(ids: List<Int> = listOf(3, 1, 2), seed: Int = 7) = TcgGameViewModel(
        random = Random(seed),
        initialOwnedCardIds = ids
    )

    // ──────────────────────────────────────────────────────────────
    // 1. 🛰 빈사 판정 규칙 (화면 없이)
    // ──────────────────────────────────────────────────────────────

    @Test
    fun `치명타는 1 HP 빈사로 붙잡고 이미 물은 카드는 그대로 쓰러진다`() {
        // 치명타 → 1 HP
        assertEquals(1, NearDeathRule.hpAfterEnemyHit(hp = 100, damage = 500, guard = true))
        assertEquals(0, NearDeathRule.hpAfterEnemyHit(hp = 100, damage = 500, guard = false))
        // 비치명타는 그대로 계산
        assertEquals(250, NearDeathRule.hpAfterEnemyHit(hp = 1000, damage = 750, guard = true))

        assertTrue(NearDeathRule.isLethal(hp = 100, damage = 100))
        assertFalse(NearDeathRule.isLethal(hp = 100, damage = 99))
    }

    @Test
    fun `HP 15퍼센트 이하일 때만 묻고 같은 카드에는 두 번 묻지 않는다`() {
        assertTrue("15% 정확히", NearDeathRule.shouldAsk(hp = 15, maxHp = 100, alreadyAsked = false))
        assertTrue("빈사 1 HP", NearDeathRule.shouldAsk(hp = 1, maxHp = 100, alreadyAsked = false))
        assertFalse("16% 는 아직", NearDeathRule.shouldAsk(hp = 16, maxHp = 100, alreadyAsked = false))
        assertFalse("이미 물음", NearDeathRule.shouldAsk(hp = 1, maxHp = 100, alreadyAsked = true))
        assertFalse("이미 쓰러짐", NearDeathRule.shouldAsk(hp = 0, maxHp = 100, alreadyAsked = false))
    }

    // ──────────────────────────────────────────────────────────────
    // 2. 🛰 출전 전 정찰
    // ──────────────────────────────────────────────────────────────

    @Test
    fun `스테이지 출전은 정찰 패널을 열고 전투 시작을 누르면 교전이 시작된다`() {
        val vm = vm()
        assertTrue(vm.startStageBattle(1))

        val scout = vm.uiState.value
        assertTrue("정찰 패널", scout.battleScoutOpen)
        assertEquals("전투 화면", LobbyDestination.BATTLE, scout.currentScreen)
        assertEquals("적 편성 미리보기", scout.unlockedDeckSize, scout.enemyUnits.size)
        assertTrue("상대 덱 카드 번호", scout.enemyUnits.all { it.cardId > 0 })
        assertTrue("정찰 안내", scout.statusMessage.contains("정찰"))

        vm.confirmBattleScout()
        val live = vm.uiState.value
        assertFalse("정찰 닫힘", live.battleScoutOpen)
        assertTrue("자동 전투 재개", live.isAutoBattle)
    }

    @Test
    fun `정찰에서 철수하면 교전 없이 스테이지 화면으로 돌아가고 덱은 그대로다`() {
        val vm = vm()
        val ownedBefore = vm.uiState.value.ownedCards.map { it.id }.toSet()
        val partyBefore = vm.uiState.value.party.map { it.card.id }.toSet()

        assertTrue(vm.startStageBattle(1))
        vm.cancelBattleScout()

        val s = vm.uiState.value
        assertFalse(s.battleScoutOpen)
        assertEquals("스테이지 화면 복귀", LobbyDestination.STAGE, s.currentScreen)
        assertNull("진행 중 스테이지 없음", s.activeStage)
        assertEquals(ownedBefore, s.ownedCards.map { it.id }.toSet())
        assertEquals(partyBefore, s.party.map { it.card.id }.toSet())
        assertTrue("카드 상실 없음", s.reincarnationPool.isEmpty())
        assertTrue("철수 기록", s.battleLog.any { it.contains("철수") })
    }

    @Test
    fun `레이드 정찰에서 철수하면 도전 횟수도 되돌아간다`() {
        val vm = vm()
        val attemptsBefore = vm.uiState.value.raidAttempts

        assertTrue(vm.startWeeklyRaidBattle())
        assertTrue(vm.uiState.value.isRaidBattle)
        assertEquals(attemptsBefore + 1, vm.uiState.value.raidAttempts)

        vm.cancelBattleScout()
        val s = vm.uiState.value
        assertEquals("도전 횟수 복구", attemptsBefore, s.raidAttempts)
        assertFalse(s.isRaidBattle)
        assertEquals(LobbyDestination.RAID, s.currentScreen)
    }

    // ──────────────────────────────────────────────────────────────
    // 3. 🩸 빈사 구조 — 후퇴 / 계속
    // ──────────────────────────────────────────────────────────────

    /** 빈사 선택지가 뜰 때까지 반격을 진행한다 (한 장짜리 덱 + 마왕전 = 피해가 한 장에 집중) */
    private fun advanceToNearDeath(vm: TcgGameViewModel): TcgGameViewModel {
        vm.startDemonLordBattle()
        vm.confirmBattleScout()
        var guard = 0
        while (vm.uiState.value.nearDeathPromptSlot < 0 &&
            vm.uiState.value.reincarnationPool.isEmpty() &&
            guard < 10
        ) {
            vm.nextTurn()
            guard++
        }
        return vm
    }

    @Test
    fun `사망 위기에 빠지면 즉시 상실되지 않고 빈사로 붙잡혀 선택지를 띄운다`() {
        val vm = advanceToNearDeath(vm(ids = listOf(3)))

        val s = vm.uiState.value
        assertTrue("빈사 선택지", s.isNearDeathPromptOpen)
        val member = s.nearDeathMember
        assertNotNull(member)
        assertTrue("빈사 HP 는 살아 있다", member!!.hp >= NearDeathRule.SAVED_HP)
        assertTrue("HP 비율 15% 이하", member.hpRatio <= NearDeathRule.HP_THRESHOLD_RATIO)
        assertFalse("자동 전투 정지", s.isAutoBattle)
        assertTrue("즉시 상실 없음", s.reincarnationPool.isEmpty())
        assertTrue("선택 안내", s.statusMessage.contains("빈사"))
    }

    @Test
    fun `빈사에서 후퇴하면 카드를 잃지 않고 대기열로 돌아간다`() {
        val vm = advanceToNearDeath(vm(ids = listOf(3)))
        val cardId = vm.uiState.value.nearDeathMember!!.card.id

        vm.nearDeathRetreat()

        val s = vm.uiState.value
        assertFalse(s.isNearDeathPromptOpen)
        assertTrue("상실 없음", s.reincarnationPool.isEmpty())
        assertTrue("보유 유지", s.ownedCards.any { it.id == cardId })
        assertTrue("대기열 복귀", s.battleReserve.any { it.id == cardId })
        assertTrue("편성에서 제외", s.party.none { it.card.id == cardId })
        assertTrue("후퇴 기록", s.battleLog.any { it.contains("빈사 구조") })
    }

    @Test
    fun `빈사에서 계속 싸우기를 고르면 다음 치명타에 상실된다`() {
        val vm = advanceToNearDeath(vm(ids = listOf(3)))
        val cardId = vm.uiState.value.nearDeathMember!!.card.id

        vm.nearDeathContinue()
        assertFalse(vm.uiState.value.isNearDeathPromptOpen)

        vm.nextTurn()
        val s = vm.uiState.value
        assertTrue("계속 싸운 카드는 쓰러진다", s.reincarnationPool.any { it.templateId == cardId })
        assertTrue("보유에서 제외", s.ownedCards.none { it.id == cardId })
    }

    // ──────────────────────────────────────────────────────────────
    // 4. 신규 6인 (No.222~227)
    // ──────────────────────────────────────────────────────────────

    @Test
    fun `신규 6인은 4종 아트와 함께 226명 로스터에 들어간다`() {
        assertEquals(226, CardCatalog.ROSTER_SIZE)
        assertEquals(226, CardCatalog.ALL.size)
        (222..227).forEach { id ->
            assertTrue("#$id 아트 등록", CharacterArtRegistry.hasArt(id))
            assertEquals(
                "#$id 4종 비주얼",
                4,
                VisualState.entries.count { CharacterArtRegistry.resId(id, it) != null }
            )
            assertTrue("#$id NEW 표시", CardCatalog.isNewWave(id))
        }
        assertEquals(Element.LIGHT, CardCatalog.require(227).element)
        assertEquals("루미나", CardCatalog.require(227).name)
        assertEquals(226, TcgGameViewModel.profiles().size)
    }

    @Test
    fun `v091 신규 2인 루비·시엘은 4종 아트와 함께 225명 로스터에 들어간다`() {
        listOf(228, 229).forEach { id ->
            assertTrue("#$id 아트 등록", CharacterArtRegistry.hasArt(id))
            assertEquals(
                "#$id 4종 비주얼",
                4,
                VisualState.entries.count { CharacterArtRegistry.resId(id, it) != null }
            )
            assertTrue("#$id NEW 표시", CardCatalog.isNewWave(id))
            assertEquals("#$id 친밀도 시드", CardCatalog.ROSTER_BOND_SEED, CardCatalog.require(id).bondSeed)
            assertTrue("#$id 칭호", CardCatalog.require(id).title.isNotBlank())
            assertTrue("#$id 스킬", CardCatalog.require(id).skill.isNotBlank())
        }
        assertEquals("루비", CardCatalog.require(228).name)
        assertEquals(Element.FIRE, CardCatalog.require(228).element)
        assertEquals("시엘", CardCatalog.require(229).name)
        assertEquals(Element.WIND, CardCatalog.require(229).element)
    }

    @Test
    fun `v092 신규 3인 베로니카·세레나·클로에는 4종 아트와 함께 225명 로스터에 들어간다`() {
        listOf(230, 231, 232).forEach { id ->
            assertTrue("#$id 아트 등록", CharacterArtRegistry.hasArt(id))
            assertEquals(
                "#$id 4종 비주얼",
                4,
                VisualState.entries.count { CharacterArtRegistry.resId(id, it) != null }
            )
            assertTrue("#$id NEW 표시", CardCatalog.isNewWave(id))
            assertEquals("#$id 친밀도 시드", CardCatalog.ROSTER_BOND_SEED, CardCatalog.require(id).bondSeed)
            assertTrue("#$id 칭호", CardCatalog.require(id).title.isNotBlank())
            assertTrue("#$id 스킬", CardCatalog.require(id).skill.isNotBlank())
        }
        assertEquals("베로니카", CardCatalog.require(230).name)
        assertEquals(Element.DARK, CardCatalog.require(230).element)
        assertEquals("세레나", CardCatalog.require(231).name)
        assertEquals(Element.ICE, CardCatalog.require(231).element)
        assertEquals("클로에", CardCatalog.require(232).name)
        assertEquals(Element.FIRE, CardCatalog.require(232).element)
        assertEquals(232, CardCatalog.ALL.last { it.id < 233 }.id)
    }

    @Test
    fun `v093 신규 233번 마리나는 4종 아트와 함께 226명 로스터에 들어간다`() {
        assertTrue("#233 아트 등록", CharacterArtRegistry.hasArt(233))
        assertEquals(
            "#233 4종 비주얼",
            4,
            VisualState.entries.count { CharacterArtRegistry.resId(233, it) != null }
        )
        assertTrue("#233 NEW 표시", CardCatalog.isNewWave(233))
        assertEquals("마리나", CardCatalog.require(233).name)
        assertEquals(Element.ICE, CardCatalog.require(233).element)
        assertEquals(CardCatalog.ROSTER_BOND_SEED, CardCatalog.require(233).bondSeed)
        assertTrue("#233 칭호", CardCatalog.require(233).title.isNotBlank())
        assertTrue("#233 스킬", CardCatalog.require(233).skill.isNotBlank())
        assertEquals(233, CardCatalog.ALL.last().id)
    }
}
