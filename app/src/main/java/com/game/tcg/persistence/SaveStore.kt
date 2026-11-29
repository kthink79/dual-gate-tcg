package com.game.tcg.persistence

import java.io.File

/**
 * 진행 상태 저장소 — 저장 문자열 한 덩어리를 읽고/쓰고/지운다.
 *
 * 실제 앱은 [FileSaveStore] (앱 내부 저장소 `context.filesDir`), 단위 테스트는
 * [InMemorySaveStore] 를 쓴다.
 */
interface SaveStore {
    /** 저장된 문자열 (없거나 읽을 수 없으면 null) */
    fun read(): String?

    /** 저장 (실패해도 예외를 던지지 않는다 — 게임 진행을 막지 않기 위해) */
    fun write(text: String)

    /** 저장 내용 삭제 (새 게임 시작) */
    fun clear()

    /**
     * 2026-11-29 v0.8.0 — **읽을 수 없는 저장 파일을 지우지 않고 보존**한다.
     *
     * 복원에 실패했을 때 호출한다. 새 게임으로 조용히 덮어써 플레이 기록을 잃는 대신,
     * 원본을 `dual_gate_save.dat.bak`(이미 있으면 `.bak2` …) 으로 남겨 두고 안내 배너를 띄운다.
     *
     * @return 실제로 만든 백업 파일 이름 (보존할 원본이 없거나 실패하면 null)
     */
    fun backupBroken(): String? = null

    companion object {
        /** 앱 내부 저장소에 두는 세이브 파일 이름 */
        const val SAVE_FILE_NAME: String = "dual_gate_save.dat"

        /** 손상된 원본을 보존할 때 쓰는 접미사 — `dual_gate_save.dat.bak` */
        const val BACKUP_SUFFIX: String = ".bak"

        /** 백업 이름 후보 — `.bak` 이 이미 있으면 `.bak2` … `.bak9` 로 밀어 낸다(기존 백업 보존) */
        fun backupNameCandidates(base: String = SAVE_FILE_NAME): List<String> =
            listOf(base + BACKUP_SUFFIX) + (2..9).map { "$base$BACKUP_SUFFIX$it" }
    }
}

/**
 * 앱 내부 저장소 파일에 저장한다. (줄 단위 키=값 텍스트 · UTF-8 · 직렬화는 [SaveCodec])
 *
 * 임시 파일에 먼저 쓴 뒤 이름을 바꿔치기해, 저장 도중 앱이 죽어도 **반쯤 쓰인 파일**이 남지 않는다.
 */
class FileSaveStore(file: File) : SaveStore {

    private val saveFile: File = file
    private val tempFile: File = File(file.parentFile, file.name + ".tmp")

    override fun read(): String? = runCatching {
        if (saveFile.exists()) saveFile.readText(Charsets.UTF_8) else null
    }.getOrNull()

    override fun write(text: String) {
        runCatching {
            saveFile.parentFile?.mkdirs()
            tempFile.writeText(text, Charsets.UTF_8)
            if (!tempFile.renameTo(saveFile)) {
                // 이름 바꾸기 실패(플랫폼 차이) → 직접 덮어쓰고 임시 파일 정리
                saveFile.writeText(text, Charsets.UTF_8)
                tempFile.delete()
            }
        }
    }

    override fun clear() {
        runCatching {
            if (saveFile.exists()) saveFile.delete()
            if (tempFile.exists()) tempFile.delete()
        }
    }

    /**
     * 손상된 원본 보존 — 원본 파일을 그대로 복사해 `dual_gate_save.dat.bak` 로 남긴다.
     * 이미 백업이 있으면 `.bak2` … 로 밀어 내 **이전 백업도 지우지 않는다**.
     */
    override fun backupBroken(): String? = runCatching {
        if (!saveFile.exists() || saveFile.length() <= 0L) return@runCatching null
        val parent = saveFile.parentFile ?: return@runCatching null
        val target = SaveStore.backupNameCandidates(saveFile.name)
            .map { File(parent, it) }
            .firstOrNull { !it.exists() }
            ?: return@runCatching null
        saveFile.copyTo(target, overwrite = false)
        target.name
    }.getOrNull()
}

/** 테스트·검증용 메모리 저장소 (앱이 꺼졌다 켜지는 상황은 같은 인스턴스를 넘겨 재현한다) */
class InMemorySaveStore(initial: String? = null) : SaveStore {

    var stored: String? = initial
        private set

    /** write/clear 가 몇 번 일어났는지 (불필요한 저장이 없는지 검증용) */
    var writeCount: Int = 0
        private set

    /** [backupBroken] 이 보존한 원본 (없으면 null) — 손상 복원 테스트가 확인한다 */
    var backup: String? = null
        private set

    /** [backupBroken] 호출 횟수 */
    var backupCount: Int = 0
        private set

    override fun read(): String? = stored

    override fun write(text: String) {
        stored = text
        writeCount += 1
    }

    override fun clear() {
        stored = null
    }

    override fun backupBroken(): String? {
        backupCount += 1
        val text = stored ?: return null
        backup = text
        return SaveStore.SAVE_FILE_NAME + SaveStore.BACKUP_SUFFIX
    }
}
