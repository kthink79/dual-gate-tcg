package com.game.tcg.persistence

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * 세이브 쓰기 스케줄러 — 2026-11-29 v0.8.0.
 *
 * 사용자 제보 계기: 자동전투 배속 중에는 상태가 아주 자주 바뀌는데, 그때마다 메인 스레드에서
 * 세이브 텍스트를 만들고 파일에 쓰다 보니 전투 연출이 끊겼다. 이제
 *
 *  · 상태 변경 → **[debounceMillis] 디바운스** 후 IO 스레드에서 한 번만 쓴다(연속 변경은 마지막 것만)
 *  · [saveNow] → 앱이 화면을 떠날 때(onStop) **즉시 동기로 확정**한다(프로세스가 곧 죽어도 남는다)
 *  · 같은 내용은 다시 쓰지 않는다([lastWritten])
 *
 * Android 에 의존하지 않으므로 JVM 단위 테스트에서 `TestScope` + 가상 시간으로 그대로 검증한다
 * (scope 를 넘기지 않으면 예전처럼 **동기 저장** — 기존 테스트·검증 경로가 결정적으로 동작한다).
 */
class SaveWriter(
    private val store: SaveStore?,
    private val scope: CoroutineScope? = null,
    private val debounceMillis: Long = DEFAULT_DEBOUNCE_MILLIS
) {

    private val lock = Any()

    /** 디바운스 대기 중인 쓰기 작업 */
    private var pending: Job? = null

    /** 마지막으로 저장소에 쓴 내용 (같은 내용 재쓰기 방지) */
    private var lastWritten: String? = null

    /** 비동기(디바운스) 저장 모드인지 — 화면이 「저장 중」 표시에 쓴다 */
    val isAsync: Boolean get() = scope != null && store != null

    /** 저장 대상이 있는지 */
    val isEnabled: Boolean get() = store != null

    /**
     * 상태 변경 알림 — 디바운스 후 한 번만 저장한다.
     * [encode] 는 상태 스냅샷을 캡처한 람다여야 한다(IO 스레드에서 호출된다).
     */
    fun schedule(encode: () -> String?) {
        if (store == null) return
        val target = scope
        if (target == null) {
            writeNow(encode)
            return
        }
        synchronized(lock) {
            pending?.cancel()
            pending = target.launch {
                delay(debounceMillis)
                writeNow(encode)
            }
        }
    }

    /**
     * 즉시 저장 — 화면 이탈(onStop)·가져오기 직후에 쓴다.
     * 디바운스 대기분을 버리고 **지금 상태를 그 자리에서** 확정한다.
     */
    fun saveNow(encode: () -> String?) {
        if (store == null) return
        synchronized(lock) {
            pending?.cancel()
            pending = null
        }
        writeNow(encode)
    }

    /** 복원해 온 원본 텍스트를 「이미 저장된 내용」으로 표시한다(재실행 직후 불필요한 쓰기 방지) */
    fun markPersisted(text: String?) {
        synchronized(lock) { lastWritten = text }
    }

    /** 아직 디바운스 대기 중인 쓰기가 있는지 (테스트·표시용) */
    fun hasPending(): Boolean = synchronized(lock) { pending?.isActive == true }

    /** 마지막으로 저장한 내용 (테스트용) */
    fun lastWrittenText(): String? = synchronized(lock) { lastWritten }

    private fun writeNow(encode: () -> String?) {
        val target = store ?: return
        val payload = runCatching(encode).getOrNull() ?: return
        synchronized(lock) {
            if (payload == lastWritten) return
            target.write(payload)
            lastWritten = payload
        }
    }

    companion object {
        /** 자동전투 배속 중에도 체감 저장 지연이 없도록 — 300~400ms 사이 */
        const val DEFAULT_DEBOUNCE_MILLIS: Long = 350L
    }
}
