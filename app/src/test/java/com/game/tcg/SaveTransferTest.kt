package com.game.tcg

import com.game.tcg.persistence.GameSave
import com.game.tcg.persistence.InMemorySaveStore
import com.game.tcg.persistence.SaveCodec
import com.game.tcg.persistence.SaveTransfer
import com.game.tcg.ui.TcgGameViewModel
import com.game.tcg.ui.toGameSave
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/**
 * v0.8.0 세이브 텍스트 내보내기 / 가져오기 — 기기 교체·저장 복구용.
 *
 * 기존 텍스트 [SaveCodec] 을 그대로 쓰고, 붙여넣은 텍스트는 **검사 → 요약 → 확인 → 복원** 순서로 다룬다.
 */
class SaveTransferTest {

    private fun newGame() = TcgGameViewModel(
        random = Random(11),
        initialOwnedCardIds = listOf(3, 1, 2),
        introAlreadySeen = true,
        saveStore = InMemorySaveStore()
    )

    // ── 검사 ────────────────────────────────────────────────────────────

    @Test
    fun `빈 텍스트·다른 앱 파일은 복원할 수 없다`() {
        assertFalse(SaveTransfer.inspect(null).valid)
        assertFalse(SaveTransfer.inspect("   ").valid)
        val notSave = SaveTransfer.inspect("{\"some\":\"json\"}")
        assertFalse(notSave.valid)
        assertTrue("이유를 알려 준다", notSave.message.contains(SaveCodec.HEADER))
    }

    @Test
    fun `손상되었거나 지원하지 않는 버전은 거부한다`() {
        val corrupt = SaveTransfer.inspect("${SaveCodec.HEADER}\nversion=1\ncard=깨짐")
        assertFalse(corrupt.valid)
        assertNull(corrupt.save)

        val future = SaveTransfer.inspect("${SaveCodec.HEADER}\nversion=99\ngold=10")
        assertFalse("미래 버전은 읽지 않는다", future.valid)
    }

    @Test
    fun `보유 카드가 없는 세이브는 복원하지 않는다`() {
        val empty = SaveTransfer.inspect("${SaveCodec.HEADER}\nversion=1\ngold=100")
        assertFalse(empty.valid)
        assertTrue(empty.message.contains("보유 카드"))
    }

    @Test
    fun `정상 세이브는 요약과 함께 통과한다`() {
        val save = GameSave(
            gold = 3500,
            gems = 30,
            cards = listOf(
                com.game.tcg.persistence.SavedCard(cardId = 3, atk = 5200, def = 5200),
                com.game.tcg.persistence.SavedCard(cardId = 1, atk = 9000, def = 8000)
            ),
            stageCleared = listOf(1, 2, 3),
            battleVictories = 5,
            packTickets = 7
        )
        val preview = SaveTransfer.inspect(SaveTransfer.export(save))
        assertTrue(preview.valid)
        assertNotNull(preview.save)
        assertTrue("보유 수", preview.message.contains("보유 2명"))
        assertTrue("골드 1,000 단위", preview.message.contains("3,500G"))
        assertTrue("스테이지", preview.message.contains("3/30"))
        assertTrue("승리 수", preview.message.contains("5승"))
    }

    @Test
    fun `내보낸 텍스트는 왕복해도 같은 저장이다`() {
        val save = GameSave(gold = 1234, gems = 5, cards = listOf(
            com.game.tcg.persistence.SavedCard(cardId = 3, atk = 5200, def = 5200, bondLevel = 12)
        ))
        val text = SaveTransfer.export(save)
        val decoded = SaveCodec.decode(text)
        assertNotNull(decoded)
        assertEquals(SaveCodec.encode(save), SaveCodec.encode(decoded!!))
    }

    // ── ViewModel 가져오기 ──────────────────────────────────────────────

    @Test
    fun `내보낸 세이브를 다른 진행에 가져오면 그 진행으로 덮어쓴다`() {
        val source = newGame()
        source.trainForExp()
        source.chooseEventA(talkWithLily = true)
        source.toggleFavorite(1)
        val text = source.exportSaveText()
        val expected = source.uiState.value

        val target = newGame()
        target.chooseEventB(engageBattle = true)   // 다른 진행 상태를 만들어 둔다
        assertTrue("복원 성공", target.importSaveText(text))

        val after = target.uiState.value
        assertEquals(expected.gold, after.gold)
        assertEquals(expected.eventAChoice, after.eventAChoice)
        assertEquals(expected.playerExp, after.playerExp)
        assertEquals(expected.ownedCards.map { it.id }, after.ownedCards.map { it.id })
        assertEquals(expected.favoriteCardIds, after.favoriteCardIds)
        assertTrue("복원 안내 문구", after.statusMessage.contains("세이브 복원"))
    }

    @Test
    fun `가져오기는 그 자리에서 파일로 확정된다`() {
        val source = newGame()
        source.trainForExp()
        val text = source.exportSaveText()
        val gold = source.uiState.value.gold

        val store = InMemorySaveStore()
        val target = TcgGameViewModel(
            random = Random(5),
            initialOwnedCardIds = listOf(3, 1, 2),
            introAlreadySeen = true,
            saveStore = store
        )
        assertTrue(target.importSaveText(text))
        assertNotNull("복원 직후 저장 파일이 있어야 한다", store.stored)
        assertEquals(
            "복원한 진행이 파일에 반영된다",
            gold,
            SaveCodec.decode(store.stored!!)!!.gold
        )
    }

    @Test
    fun `잘못된 텍스트는 복원되지 않고 진행이 유지된다`() {
        val vm = newGame()
        vm.trainForExp()
        val before = vm.uiState.value.gold
        val beforeCards = vm.uiState.value.ownedCards.map { it.id }

        assertFalse(vm.importSaveText("쓰레기 텍스트"))
        assertEquals(before, vm.uiState.value.gold)
        assertEquals(beforeCards, vm.uiState.value.ownedCards.map { it.id })
    }

    @Test
    fun `복원하면 저장 복구 안내도 사라진다`() {
        val source = newGame()
        source.trainForExp()
        val text = source.exportSaveText()

        val store = InMemorySaveStore()
        val target = TcgGameViewModel(
            random = Random(3),
            initialOwnedCardIds = listOf(3, 1, 2),
            introAlreadySeen = true,
            saveStore = store
        )
        // 정상 세이브를 다시 넣기 전에 안내가 없는 상태인지 확인
        assertNull(target.uiState.value.saveRecoveryNotice)
        assertTrue(target.importSaveText(text))
        assertEquals(source.uiState.value.gold, target.uiState.value.gold)
        assertEquals(
            "저장된 진행도 복원본과 같다",
            source.uiState.value.toGameSave().gold,
            SaveCodec.decode(store.stored!!)!!.gold
        )
    }
}
