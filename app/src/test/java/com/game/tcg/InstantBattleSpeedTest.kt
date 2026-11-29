package com.game.tcg

import com.game.tcg.persistence.InMemorySaveStore
import com.game.tcg.ui.BattleAutoDecor
import com.game.tcg.ui.BattleSpeed
import com.game.tcg.ui.TcgGameViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/**
 * v0.8.0 자동전투 「연출 끄기(즉시 결과)」 — 빠른 파밍용 3단계 배속.
 *
 * `1x → 2x → 즉시(컷인·타격 연출 생략) → 1x` 순환하고, 선택은 저장되어 앱을 다시 켜도 유지된다.
 */
class InstantBattleSpeedTest {

    private fun newGame(store: InMemorySaveStore? = null) = TcgGameViewModel(
        random = Random(41),
        initialOwnedCardIds = listOf(3, 1, 2),
        introAlreadySeen = true,
        saveStore = store
    )

    @Test
    fun `배속은 3단계로 순환한다`() {
        assertEquals(BattleSpeed.X2, BattleSpeed.X1.toggled())
        assertEquals(BattleSpeed.INSTANT, BattleSpeed.X2.toggled())
        assertEquals(BattleSpeed.X1, BattleSpeed.INSTANT.toggled())
    }

    @Test
    fun `즉시 모드만 컷인 연출을 생략한다`() {
        assertTrue(BattleSpeed.X1.showsCutIn)
        assertTrue(BattleSpeed.X2.showsCutIn)
        assertFalse("즉시 모드는 컷인 없음", BattleSpeed.INSTANT.showsCutIn)
    }

    @Test
    fun `즉시 모드는 스텝 간격이 가장 짧다`() {
        val instant = BattleAutoDecor.stepIntervalMillis(BattleSpeed.INSTANT)
        val x2 = BattleAutoDecor.stepIntervalMillis(BattleSpeed.X2)
        val x1 = BattleAutoDecor.stepIntervalMillis(BattleSpeed.X1)
        assertEquals(BattleSpeed.INSTANT_STEP_MILLIS, instant)
        assertTrue("즉시 < 2x", instant < x2)
        assertTrue("2x < 1x", x2 < x1)
        assertTrue(
            "즉시 모드의 연출 시간도 짧다",
            BattleAutoDecor.effectMillis(BattleSpeed.INSTANT) < BattleAutoDecor.effectMillis(BattleSpeed.X1)
        )
    }

    @Test
    fun `라벨 해석과 버튼 문구`() {
        assertEquals(BattleSpeed.INSTANT, BattleSpeed.ofLabel("즉시"))
        assertEquals(BattleSpeed.INSTANT, BattleSpeed.ofLabel("instant"))
        assertEquals(BattleSpeed.X2, BattleSpeed.ofLabel("2x"))
        assertEquals("모르는 라벨은 1x", BattleSpeed.X1, BattleSpeed.ofLabel("???"))
        assertEquals("⚡ 즉시", BattleSpeed.INSTANT.buttonLabel)
        assertEquals("⏩ 2x", BattleSpeed.X2.buttonLabel)
    }

    @Test
    fun `자동 전투 힌트에 연출 끄기가 표시된다`() {
        val hint = BattleAutoDecor.autoHint(true, BattleSpeed.INSTANT)
        assertTrue("연출 끄기 문구", hint.contains("연출 끄기"))
        assertTrue("자동 힌트는 배속별로 다르다", hint != BattleAutoDecor.autoHint(true, BattleSpeed.X2))
    }

    @Test
    fun `즉시 모드 선택은 저장되어 재실행 후에도 유지된다`() {
        val store = InMemorySaveStore()
        val first = newGame(store)
        first.setBattleSpeed(BattleSpeed.INSTANT)
        assertEquals(BattleSpeed.INSTANT, first.uiState.value.battleSpeed)

        val second = newGame(store)
        assertEquals("배속 저장", BattleSpeed.INSTANT, second.uiState.value.battleSpeed)
    }

    @Test
    fun `즉시 모드에서도 자동 전투로 전투가 끝까지 진행된다`() {
        val vm = newGame()
        vm.startStageBattle(1)
        vm.setBattleSpeed(BattleSpeed.INSTANT)
        assertTrue(vm.uiState.value.isAutoBattle)
        var guard = 0
        while (vm.uiState.value.enemyHp > 0 && guard < 80) {
            guard += 1
            if (vm.uiState.value.aliveSurvivorCount == 0) break
            vm.autoBattleStep()
        }
        assertEquals("연출 없이도 결과는 같다", 0, vm.uiState.value.enemyHp)
    }

    @Test
    fun `연출 끄기 상태 문구`() {
        val vm = newGame()
        vm.setBattleSpeed(BattleSpeed.INSTANT)
        assertTrue(
            vm.uiState.value.statusMessage.contains("연출 끄기") ||
                vm.uiState.value.statusMessage.contains("즉시")
        )
        vm.toggleBattleSpeed()
        assertEquals("즉시 다음은 1x", BattleSpeed.X1, vm.uiState.value.battleSpeed)
    }
}
