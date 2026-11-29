package com.game.tcg

import com.game.tcg.persistence.FileSaveStore
import com.game.tcg.persistence.InMemorySaveStore
import com.game.tcg.persistence.SaveCodec
import com.game.tcg.persistence.SaveStore
import com.game.tcg.persistence.SaveWriter
import com.game.tcg.ui.TcgGameViewModel
import com.game.tcg.ui.toGameSave
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import kotlin.random.Random

/**
 * v0.8.0 저장 파이프라인 — 디바운스 비동기 저장 · onStop 즉시 저장 · 손상 복원 백업.
 *
 * 사용자 제보: 자동전투 배속 중 상태가 자주 바뀌는데 그때마다 메인 스레드에서 파일을 쓰느라
 * 화면이 끊겼다. 이제 350ms 디바운스로 IO 스레드에서 한 번만 쓰고, onStop 은 saveNow() 로 확정한다.
 * 또 저장이 깨졌을 때 새 게임으로 **조용히 덮어쓰지 않고** `dual_gate_save.dat.bak` 으로 보존한다.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class SavePipelineAndRecoveryTest {

    @get:Rule
    val temp = TemporaryFolder()

    private fun newGame(
        store: InMemorySaveStore?,
        dispatcher: kotlinx.coroutines.CoroutineDispatcher? = null,
        debounce: Long = SaveWriter.DEFAULT_DEBOUNCE_MILLIS
    ) = TcgGameViewModel(
        random = Random(7),
        initialOwnedCardIds = listOf(3, 1, 2),
        introAlreadySeen = true,
        saveStore = store,
        saveDispatcher = dispatcher,
        saveDebounceMillis = debounce
    )

    // ── SaveWriter 단위 검증 ──────────────────────────────────────────────

    @Test
    fun `SaveWriter 는 디바운스 시간이 지나야 한 번만 쓴다`() = runTest {
        val store = InMemorySaveStore()
        val writer = SaveWriter(store, this, debounceMillis = 350L)
        var version = 1

        writer.schedule { "save-$version" }
        advanceTimeBy(200)
        runCurrent()
        assertEquals("아직 디바운스 시간이 안 지났으면 쓰지 않는다", 0, store.writeCount)

        version = 2
        writer.schedule { "save-$version" }   // 앞의 예약은 취소된다
        advanceTimeBy(349)
        runCurrent()
        assertEquals(0, store.writeCount)

        advanceTimeBy(2)
        runCurrent()
        assertEquals("마지막 상태 한 번만 쓴다", 1, store.writeCount)
        assertEquals("save-2", store.stored)
        assertFalse(writer.hasPending())
    }

    @Test
    fun `SaveWriter 는 같은 내용을 다시 쓰지 않는다`() = runTest {
        val store = InMemorySaveStore()
        val writer = SaveWriter(store, null)   // 동기 모드
        writer.schedule { "same" }
        writer.schedule { "same" }
        assertEquals(1, store.writeCount)
        assertEquals("same", store.stored)
    }

    @Test
    fun `saveNow 는 디바운스를 기다리지 않고 그 자리에서 쓴다`() = runTest {
        val store = InMemorySaveStore()
        val writer = SaveWriter(store, this, debounceMillis = 350L)
        writer.schedule { "delayed" }
        advanceTimeBy(100)
        writer.saveNow { "immediate" }
        assertEquals("즉시 저장", "immediate", store.stored)
        assertEquals(1, store.writeCount)

        // 이미 확정된 뒤 디바운스 예약이 따라서 덮어쓰지 않는다
        advanceTimeBy(400)
        runCurrent()
        assertEquals("immediate", store.stored)
        assertEquals(1, store.writeCount)
    }

    // ── ViewModel: 비동기 저장 · onStop 확정 ─────────────────────────────

    @Test
    fun `상태 변경 여러 번은 디바운스로 묶여 한 번만 저장된다`() = runTest {
        val store = InMemorySaveStore()
        val vm = newGame(store, StandardTestDispatcher(testScheduler))
        advanceUntilIdle()
        val before = store.writeCount

        repeat(6) { vm.trainForExp() }
        assertTrue("아직 쓰기 예약만 걸려 있어야 한다", vm.hasPendingSave())
        advanceTimeBy(200)
        runCurrent()
        assertEquals("디바운스 중에는 쓰지 않는다", before, store.writeCount)

        advanceTimeBy(200)
        runCurrent()
        assertEquals("마지막 상태 한 번만 저장", before + 1, store.writeCount)
        assertNotNull(store.stored)
        assertTrue(store.stored!!.startsWith(SaveCodec.HEADER))
    }

    @Test
    fun `onStop 의 saveNow 는 즉시 파일로 확정된다`() = runTest {
        val store = InMemorySaveStore()
        val vm = newGame(store, StandardTestDispatcher(testScheduler))
        advanceUntilIdle()
        val before = store.writeCount

        vm.trainForExp()
        vm.saveNow()
        assertEquals("저장이 그 자리에서 끝나야 한다", before + 1, store.writeCount)
        assertFalse(vm.hasPendingSave())
    }

    @Test
    fun `디바운스 저장본도 앱 재실행 시 그대로 복원된다`() = runTest {
        val store = InMemorySaveStore()
        val dispatcher = StandardTestDispatcher(testScheduler)
        val first = newGame(store, dispatcher)
        advanceUntilIdle()
        first.chooseEventA(talkWithLily = true)
        first.deployToParty(1, 4)
        advanceUntilIdle()   // 디바운스 저장 완료

        val second = newGame(store, dispatcher)
        advanceUntilIdle()
        assertEquals(first.uiState.value.eventAChoice, second.uiState.value.eventAChoice)
        assertEquals(first.uiState.value.party.map { it.card.id }, second.uiState.value.party.map { it.card.id })
        assertEquals(
            SaveCodec.encode(first.uiState.value.toGameSave()),
            SaveCodec.encode(second.uiState.value.toGameSave())
        )
    }

    // ── 손상된 저장 파일 보존 ────────────────────────────────────────────

    @Test
    fun `FileSaveStore 는 손상 원본을 bak 로 보존한다`() {
        val file = File(temp.newFolder("saves"), SaveStore.SAVE_FILE_NAME)
        file.writeText("DUALGATE-SAVE\nversion=1\n깨진줄", Charsets.UTF_8)
        val store = FileSaveStore(file)

        val first = store.backupBroken()
        assertEquals("dual_gate_save.dat.bak", first)
        assertEquals(
            "원본이 그대로 백업되어야 한다",
            "DUALGATE-SAVE\nversion=1\n깨진줄",
            File(file.parentFile, "dual_gate_save.dat.bak").readText(Charsets.UTF_8)
        )
        assertTrue("원본을 지우지 않는다", file.exists())

        // 두 번째 손상은 기존 백업을 덮어쓰지 않고 .bak2 로 밀어 낸다
        assertEquals("dual_gate_save.dat.bak2", store.backupBroken())
        assertTrue(File(file.parentFile, "dual_gate_save.dat.bak2").exists())
    }

    @Test
    fun `읽을 수 없는 저장은 백업만 하고 새 게임으로 덮어쓰지 않는다`() {
        val broken = "DUALGATE-SAVE\nversion=1\ncard=고장난|줄"
        val store = InMemorySaveStore(broken)
        val vm = newGame(store)

        val state = vm.uiState.value
        assertNotNull("복구 안내가 떠야 한다", state.saveRecoveryNotice)
        assertTrue("백업 파일 이름을 안내에 담는다", state.saveRecoveryNotice!!.contains("dual_gate_save.dat.bak"))
        assertEquals("원본 보존 호출", 1, store.backupCount)
        assertEquals("원본 그대로 백업", broken, store.backup)
        assertEquals("손상 원본을 덮어쓰지 않는다", 0, store.writeCount)

        // 사용자가 안내를 확인하기 전에는 어떤 상태 변경도 저장하지 않는다
        vm.trainForExp()
        assertEquals(0, store.writeCount)

        // 확인 후에야 새 진행이 저장된다
        vm.dismissSaveRecoveryNotice()
        assertNull(vm.uiState.value.saveRecoveryNotice)
        assertEquals(1, store.writeCount)
        assertTrue(store.stored!!.startsWith(SaveCodec.HEADER))
    }

    @Test
    fun `정상 저장은 백업을 만들지 않고 복원된다`() {
        val store = InMemorySaveStore()
        val first = newGame(store)
        first.trainForExp()
        val gold = first.uiState.value.gold

        val second = newGame(store)
        assertEquals(0, store.backupCount)
        assertNull(second.uiState.value.saveRecoveryNotice)
        assertEquals(gold, second.uiState.value.gold)
    }

    @Test
    fun `새 게임은 복구 안내도 함께 지운다`() {
        val store = InMemorySaveStore("DUALGATE-SAVE\nversion=1\n깨짐")
        val vm = newGame(store)
        assertNotNull(vm.uiState.value.saveRecoveryNotice)

        vm.resetGame()
        assertNull("새 게임을 고르면 안내가 사라진다", vm.uiState.value.saveRecoveryNotice)
        assertTrue("새 진행이 저장된다", store.writeCount > 0)
    }
}
