package com.game.tcg.persistence

import com.game.tcg.core.model.StageCatalog

/**
 * 세이브 **텍스트 내보내기 / 가져오기** — 2026-11-29 v0.8.0.
 *
 * 기존 텍스트 기반 [SaveCodec] 을 그대로 쓴다. 설정(정보) 패널에서
 *  · 「📤 내보내기」 = 현재 진행을 `DUALGATE-SAVE …` 텍스트로 만들어 클립보드에 복사
 *  · 「📥 가져오기」 = 붙여넣은 텍스트를 검사해 요약을 보여 주고, 확인하면 그 진행으로 복원
 *
 * 붙여넣은 텍스트는 남의 것이거나 잘린 것일 수 있으므로 **검사([inspect])와 적용([com.game.tcg.ui.TcgGameViewModel.importSaveText])을
 * 분리**한다. 검사는 순수 함수라 JVM 단위 테스트에서 그대로 검증한다.
 */
data class SaveImportPreview(
    /** 복원 가능한 세이브인지 */
    val valid: Boolean,
    /** 사람이 읽는 안내 — 성공이면 요약, 실패면 이유 */
    val message: String,
    /** 복원할 저장 모델 (검사 실패면 null) */
    val save: GameSave? = null
) {
    /** 복원 확인 버튼에 붙일 짧은 제목 */
    val title: String get() = if (valid) "이 세이브로 복원할까요?" else "복원할 수 없는 세이브"
}

object SaveTransfer {

    /** 가져오기 검사가 돌려주는 코드 (테스트 고정용) */
    enum class Code {
        OK,
        EMPTY,
        NOT_A_SAVE,
        CORRUPT,
        NO_CARDS
    }

    /** 마지막 검사 코드 → 상태 문구 (테스트가 읽는다) */
    private val MESSAGES: Map<Code, String> = mapOf(
        Code.EMPTY to "붙여넣은 텍스트가 비어 있습니다.",
        Code.NOT_A_SAVE to "듀얼 게이트 세이브가 아닙니다(첫 줄 ${SaveCodec.HEADER} 필요).",
        Code.CORRUPT to "세이브가 손상되었거나 지원하지 않는 버전입니다.",
        Code.NO_CARDS to "보유 카드가 하나도 없는 세이브라 복원할 수 없습니다."
    )

    /** 현재 진행 → 클립보드용 텍스트 */
    fun export(save: GameSave): String = SaveCodec.encode(save)

    /**
     * 붙여넣은 텍스트 검사.
     * - 앞뒤 공백·줄바꿈은 무시한다(메신저·메모에 붙였다 온 경우)
     * - 깨졌거나 다른 앱 파일이면 [SaveImportPreview.valid] = false + 이유
     */
    fun inspect(text: String?): SaveImportPreview {
        val trimmed = text?.trim().orEmpty()
        if (trimmed.isEmpty()) return SaveImportPreview(false, MESSAGES.getValue(Code.EMPTY))
        if (!trimmed.startsWith(SaveCodec.HEADER)) {
            return SaveImportPreview(false, MESSAGES.getValue(Code.NOT_A_SAVE))
        }
        val save = SaveCodec.decode(trimmed)
            ?: return SaveImportPreview(false, MESSAGES.getValue(Code.CORRUPT))
        if (save.cards.isEmpty()) return SaveImportPreview(false, MESSAGES.getValue(Code.NO_CARDS))
        return SaveImportPreview(true, summary(save), save)
    }

    /**
     * 복원 전에 보여 줄 한 줄/두 줄 요약 — 덮어쓰기 판단에 필요한 것만.
     * `보유 12명 · 🪙 3,500G · 💎 30 · 🗺 4/30 · ⚔ 5승`
     */
    fun summary(save: GameSave): String {
        val cleared = save.stageCleared.count { StageCatalog.find(it) != null }
        return buildString {
            append("보유 ").append(save.cards.size).append("명")
            append(" · 🪙 ").append(thousands(save.gold)).append("G")
            append(" · 💎 ").append(save.gems)
            append(" · 🗺 ").append(cleared).append('/').append(StageCatalog.TOTAL_STAGES)
            if (save.battleVictories > 0) append(" · ⚔ ").append(save.battleVictories).append("승")
            if (save.packTickets > 0) append(" · 🎟 ").append(save.packTickets)
        }
    }

    /** 1,000 단위 구분 */
    fun thousands(value: Int): String {
        val digits = kotlin.math.abs(value).toString()
        val out = StringBuilder()
        digits.forEachIndexed { index, ch ->
            if (index > 0 && (digits.length - index) % 3 == 0) out.append(',')
            out.append(ch)
        }
        return (if (value < 0) "-" else "") + out
    }
}
