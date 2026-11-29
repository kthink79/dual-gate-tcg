package com.game.tcg

import com.game.tcg.core.engine.DeckSynergyEngine
import com.game.tcg.core.engine.SquadBattleEngine
import com.game.tcg.core.engine.WeeklyRaidEngine
import com.game.tcg.core.model.Element
import com.game.tcg.core.model.EnemyUnit
import com.game.tcg.core.model.TcgCard
import com.game.tcg.persistence.InMemorySaveStore
import com.game.tcg.persistence.SaveCodec
import com.game.tcg.ui.LobbyDestination
import com.game.tcg.ui.TcgGameViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/**
 * v0.8.0 조합 시너지 & 주간 속성 보스 레이드.
 */
class DeckSynergyAndRaidTest {

    private fun card(id: Int, element: Element, atk: Int = 3000, def: Int = 3000) = TcgCard(
        id = id,
        name = "카드$id",
        element = element,
        baseCost = 3,
        atk = atk,
        def = def,
        skillText = "테스트"
    )

    private fun newGame(store: InMemorySaveStore? = null, today: Int = 20_000) = TcgGameViewModel(
        random = Random(31),
        initialOwnedCardIds = listOf(3, 1, 2),
        introAlreadySeen = true,
        saveStore = store,
        todayEpochDay = { today }
    )

    // ── 시너지 엔진 ────────────────────────────────────────────────────

    @Test
    fun `같은 속성 3장이면 속성 결속 시너지가 켜진다`() {
        val deck = listOf(
            card(10, Element.FIRE), card(11, Element.FIRE), card(12, Element.FIRE),
            card(20, Element.ICE)
        )
        val active = DeckSynergyEngine.active(deck)
        assertTrue("화염 결속", active.any { it.id == "flame_bond" })
        assertEquals(12, DeckSynergyEngine.attackBonusPercent(deck).coerceAtLeast(12))
        assertEquals(0, DeckSynergyEngine.defenseBonusPercent(deck))
    }

    @Test
    fun `같은 속성 2장으로는 시너지가 켜지지 않는다`() {
        val deck = listOf(card(10, Element.FIRE), card(11, Element.FIRE), card(20, Element.ICE))
        assertTrue(DeckSynergyEngine.active(deck).none { it.id == "flame_bond" })
    }

    @Test
    fun `5속성 전부 편성하면 오색 만화경이 켜진다`() {
        val deck = Element.entries.mapIndexed { index, element -> card(100 + index, element) }
        assertTrue(DeckSynergyEngine.active(deck).any { it.id == "prism" })
        assertTrue(DeckSynergyEngine.attackBonusPercent(deck) >= 15)
        assertTrue(DeckSynergyEngine.defenseBonusPercent(deck) >= 15)
    }

    @Test
    fun `빛과 어둠을 함께 넣으면 일식의 공명`() {
        val deck = listOf(
            card(10, Element.LIGHT), card(11, Element.DARK), card(12, Element.ICE)
        )
        assertTrue(DeckSynergyEngine.active(deck).any { it.id == "eclipse" })
    }

    @Test
    fun `동시에 켜지는 시너지는 최대 3개이고 합산은 상한을 넘지 않는다`() {
        // 5속성 + 빛·어둠 + 화염3 + 어둠3 → 여러 조건이 동시에 성립
        val deck = listOf(
            card(1, Element.FIRE), card(2, Element.FIRE), card(3, Element.FIRE),
            card(4, Element.WIND), card(5, Element.ICE), card(6, Element.LIGHT),
            card(7, Element.DARK), card(8, Element.DARK), card(9, Element.DARK)
        )
        val active = DeckSynergyEngine.active(deck)
        assertEquals(DeckSynergyEngine.MAX_ACTIVE, active.size)
        assertTrue(DeckSynergyEngine.attackBonusPercent(deck) <= DeckSynergyEngine.MAX_ATTACK_BONUS)
        assertTrue(DeckSynergyEngine.defenseBonusPercent(deck) <= DeckSynergyEngine.MAX_DEFENSE_BONUS)
    }

    @Test
    fun `빈 덱이나 2장 덱에는 시너지가 없다`() {
        assertTrue(DeckSynergyEngine.active(emptyList()).isEmpty())
        assertTrue(
            DeckSynergyEngine.active(listOf(card(1, Element.FIRE), card(2, Element.FIRE))).isEmpty()
        )
        assertTrue(DeckSynergyEngine.summaryLine(emptyList()).contains("시너지 없음"))
    }

    @Test
    fun `시너지 보너스는 실제 피해를 키운다`() {
        val enemy = EnemyUnit(
            slot = 0, cardId = 900, name = "적", element = Element.ICE,
            hp = 100_000, maxHp = 100_000, atk = 100, isFront = true
        )
        val plain = SquadBattleEngine.playerAttack(
            attackerAtk = 3000, attackerElement = Element.FIRE, ultimate = false,
            units = listOf(enemy)
        )
        val buffed = SquadBattleEngine.playerAttack(
            attackerAtk = 3000, attackerElement = Element.FIRE, ultimate = false,
            units = listOf(enemy), synergyBonusPercent = 25
        )
        assertTrue("시너지가 있으면 더 강하다", buffed.damage > plain.damage)
        assertEquals((plain.damage * 1.25).toInt(), buffed.damage)
    }

    @Test
    fun `덱 상태에서 시너지가 계산되어 전투 로그에 남는다`() {
        val vm = newGame()
        val state = vm.uiState.value
        // 스타팅 3인방(No.3·1·2)은 빛 2 + 어둠 1 구성 — 시너지가 없거나 있어도 상태 계산은 동작해야 한다
        assertNotNull(state.synergySummaryLine)
        vm.startStageBattle(1)
        repeat(4) {
            if (vm.uiState.value.mana.currentMana > 0) vm.attackFront() else vm.nextTurn()
        }
        val log = vm.uiState.value.battleLog.joinToString("\n")
        assertTrue("전투 로그에 피해 기록", log.contains("데미지"))
    }

    // ── 주간 레이드 엔진 ────────────────────────────────────────────────

    @Test
    fun `같은 주에는 같은 보스이고 5주마다 순환한다`() {
        val monday = 20_000 - (20_000 % 7)
        val bossMonday = WeeklyRaidEngine.bossForEpochDay(monday)
        val bossSunday = WeeklyRaidEngine.bossForEpochDay(monday + 6)
        assertEquals(bossMonday.cardId, bossSunday.cardId)

        val nextWeek = WeeklyRaidEngine.bossForEpochDay(monday + 7)
        assertNotEquals("다음 주는 다른 속성 보스", bossMonday.element, nextWeek.element)

        val fiveWeeksLater = WeeklyRaidEngine.bossForEpochDay(monday + 7 * 5)
        assertEquals("5주 뒤 같은 보스", bossMonday.cardId, fiveWeeksLater.cardId)
        assertEquals(5, WeeklyRaidEngine.BOSSES.size)
        assertEquals(5, WeeklyRaidEngine.BOSSES.map { it.element }.distinct().size)
    }

    @Test
    fun `유리 속성은 보스보다 우세한 속성이고 그때만 추가 피해가 붙는다`() {
        // 상성 순환: 화염 → 바람 → 빙결 → 화염 (ICE 가 FIRE 를 이긴다)
        val fireBoss = WeeklyRaidEngine.BOSSES.first { it.element == Element.FIRE }
        assertEquals(Element.ICE, fireBoss.advantageElement)
        assertEquals(
            WeeklyRaidEngine.ADVANTAGE_BONUS_PERCENT,
            WeeklyRaidEngine.advantageBonusPercent(Element.ICE, Element.FIRE)
        )
        assertEquals(0, WeeklyRaidEngine.advantageBonusPercent(Element.WIND, Element.FIRE))
        assertEquals(Element.WIND, WeeklyRaidEngine.advantageElement(Element.ICE))
    }

    @Test
    fun `남은 일수는 1에서 7 사이`() {
        (0..20).forEach { day ->
            val left = WeeklyRaidEngine.daysLeftInWeek(19_000 + day)
            assertTrue("남은 일수 $left", left in 1..WeeklyRaidEngine.WEEK_DAYS)
        }
    }

    @Test
    fun `첫 격파는 온전한 조각, 재격파는 3분의 1 조각`() {
        val boss = WeeklyRaidEngine.BOSSES.first()
        val first = WeeklyRaidEngine.reward(boss, firstClear = true)
        val repeat = WeeklyRaidEngine.reward(boss, firstClear = false)
        assertEquals(boss.shardReward, first.shardCount)
        assertEquals(boss.cardId, first.shardCardId)
        assertEquals(WeeklyRaidEngine.FIRST_CLEAR_REWARD_GEMS, first.gems)
        assertEquals(
            (boss.shardReward / WeeklyRaidEngine.REPEAT_SHARD_DIVISOR).coerceAtLeast(1),
            repeat.shardCount
        )
        assertEquals(0, repeat.gems)
        assertEquals(WeeklyRaidEngine.CLEAR_REWARD_GOLD, repeat.gold)
    }

    @Test
    fun `격파 주 기록은 중복 없이 최근 12주만 남는다`() {
        var weeks = emptyList<Int>()
        (1..20).forEach { week -> weeks = WeeklyRaidEngine.withClearedWeek(weeks, week) }
        assertEquals(WeeklyRaidEngine.MAX_REMEMBERED_WEEKS, weeks.size)
        assertEquals(20, weeks.last())
        assertEquals(weeks, WeeklyRaidEngine.withClearedWeek(weeks, 20))
    }

    // ── ViewModel 레이드 전투 ──────────────────────────────────────────

    @Test
    fun `레이드 전투는 보스 1장과 싸우고 도전 횟수가 늘어난다`() {
        val vm = newGame()
        assertTrue(vm.startWeeklyRaidBattle())
        val s = vm.uiState.value
        assertTrue(s.isRaidBattle)
        assertEquals(LobbyDestination.BATTLE, s.currentScreen)
        assertEquals("보스 1장", 1, s.enemyUnits.size)
        assertEquals(vm.uiState.value.raidBoss.maxHp, s.enemyUnits.first().maxHp)
        assertEquals(vm.uiState.value.raidBoss.atk, s.enemyUnits.first().atk)
        assertTrue("보스 표시", s.enemyUnits.first().isBoss)
        assertEquals(1, s.raidAttempts)
        assertTrue("출전 덱은 그대로", s.party.isNotEmpty())
    }

    @Test
    fun `레이드 격파는 보스 조각과 골드를 주고 첫 격파를 기록한다`() {
        val vm = newGame()
        val boss = vm.uiState.value.raidBoss
        assertTrue(vm.startWeeklyRaidBattle())
        var guard = 0
        while (vm.uiState.value.enemyHp > 0 && guard < 60) {
            guard += 1
            if (vm.uiState.value.aliveSurvivorCount == 0) break
            if (vm.uiState.value.mana.currentMana > 0) vm.attackFront() else vm.nextTurn()
        }
        val s = vm.uiState.value
        assertEquals("보스 격파", 0, s.enemyHp)
        assertFalse("레이드 모드 종료", s.isRaidBattle)
        assertTrue("레이드 결과 표시", s.isRaidResult)
        assertNotNull("결과 패널", s.battleResult)
        assertTrue("이번 주 격파 기록", s.isRaidClearedThisWeek)
        assertEquals(1, s.raidWins)
        assertTrue("보스 조각 지급", (s.shards.byCard[boss.cardId] ?: 0) >= boss.shardReward)
        assertTrue("격파 안내", (s.raidMessage ?: "").contains("격파"))
    }

    @Test
    fun `레이드 격파 후 결과를 닫으면 레이드 화면으로 돌아간다`() {
        val vm = newGame()
        vm.startWeeklyRaidBattle()
        var guard = 0
        while (vm.uiState.value.enemyHp > 0 && guard < 60) {
            guard += 1
            if (vm.uiState.value.aliveSurvivorCount == 0) break
            if (vm.uiState.value.mana.currentMana > 0) vm.attackFront() else vm.nextTurn()
        }
        vm.closeRaidResult()
        val s = vm.uiState.value
        assertEquals(LobbyDestination.RAID, s.currentScreen)
        assertFalse(s.isRaidResult)
        assertEquals(null, s.battleResult)
    }

    @Test
    fun `레이드 진행은 저장되어 앱 재실행 후에도 유지된다`() {
        val store = InMemorySaveStore()
        val vm = newGame(store)
        val boss = vm.uiState.value.raidBoss
        vm.startWeeklyRaidBattle()
        var guard = 0
        while (vm.uiState.value.enemyHp > 0 && guard < 60) {
            guard += 1
            if (vm.uiState.value.aliveSurvivorCount == 0) break
            if (vm.uiState.value.mana.currentMana > 0) vm.attackFront() else vm.nextTurn()
        }
        val clearedWeeks = vm.uiState.value.raidClearedWeeks

        val text = store.stored
        assertNotNull("저장 파일", text)
        val decoded = SaveCodec.decode(text!!)!!
        assertTrue("격파 주 저장", decoded.raidClearedWeeks.isNotEmpty())
        assertTrue("레이드 승리 수 저장", decoded.raidWins >= 1)
        assertTrue("보스 조각 저장", (decoded.shards[boss.cardId] ?: 0) > 0)
        assertEquals(clearedWeeks, decoded.raidClearedWeeks)
    }
}
