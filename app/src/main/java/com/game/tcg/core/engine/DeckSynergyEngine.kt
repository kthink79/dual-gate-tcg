package com.game.tcg.core.engine

import com.game.tcg.core.model.CardCatalog
import com.game.tcg.core.model.Element
import com.game.tcg.core.model.TcgCard

/**
 * 조합 시너지 — 2026-11-29 v0.8.0 신규.
 *
 * 사용자 요청: *"특정 속성/테마 조합 덱 편성 시 전투 버프가 켜지는 시너지 시스템"*.
 *
 * 규칙
 *  - 편성된 출전 덱(전열+후열, 살아 있는지와 무관하게 **편성 자체**)을 보고 조건을 판정한다
 *    → 덱을 짜는 순간 버프가 결정되므로 플레이어가 미리 계획할 수 있다.
 *  - 조건을 만족한 시너지 중 **공격+방어 합이 큰 순서로 최대 [MAX_ACTIVE]개**만 켜진다(중첩 제한).
 *  - 합산 보너스는 각각 [MAX_ATTACK_BONUS]% / [MAX_DEFENSE_BONUS]% 를 넘지 않는다(밸런스 상한).
 *  - 상성 배율(최대 1.70)에 비해 작게 잡아, 시너지는 "한 끗" 이되 조합을 고민할 이유는 되게 한다.
 *
 * Compose·Android 에 의존하지 않는 순수 계산이라 JVM 단위 테스트에서 그대로 검증한다.
 */
data class DeckSynergy(
    val id: String,
    /** 화면에 보이는 이름 (`🔥 화염 결속`) */
    val name: String,
    val icon: String,
    /** 조건 설명 (`화염 카드 3장 이상`) */
    val condition: String,
    val attackBonusPercent: Int,
    val defenseBonusPercent: Int,
    /** 조건 판정 — 편성 카드 목록을 받아 만족 여부를 돌려준다 */
    val matches: (List<TcgCard>) -> Boolean
) {
    /** 공격+방어 합 (정렬·표시용) */
    val totalBonusPercent: Int get() = attackBonusPercent + defenseBonusPercent

    /** `공격 +12% · 방어 +6%` */
    val bonusLabel: String
        get() = buildList {
            if (attackBonusPercent > 0) add("공격 +$attackBonusPercent%")
            if (defenseBonusPercent > 0) add("방어 +$defenseBonusPercent%")
        }.ifEmpty { listOf("효과 없음") }.joinToString(" · ")
}

object DeckSynergyEngine {

    /** 시너지가 의미를 가지려면 최소 이만큼은 편성되어야 한다 */
    const val MIN_DECK_CARDS: Int = 3

    /** 동시에 켜지는 시너지 최대 수 (전부 켜지면 밸런스가 무너진다) */
    const val MAX_ACTIVE: Int = 3

    /** 공격 보너스 합산 상한 */
    const val MAX_ATTACK_BONUS: Int = 30

    /** 방어 보너스 합산 상한 */
    const val MAX_DEFENSE_BONUS: Int = 25

    /** 3대 마왕 번호 — 「마왕의 서약」 시너지가 본다 */
    val DEMON_LORD_IDS: List<Int> = CardCatalog.DEMON_LORD_IDS

    /** 신세대(No.201 이후) 구간 — 「신세대 개척자」 시너지가 본다 */
    val NEW_GEN_RANGE: IntRange = 201..221

    private fun count(cards: List<TcgCard>, element: Element): Int =
        cards.count { it.element == element }

    private fun countIds(cards: List<TcgCard>, ids: Collection<Int>): Int =
        cards.count { it.id in ids }

    /**
     * 시너지 목록 — 순서는 표시 순서(밸런스 동률일 때 위쪽이 먼저 켜진다).
     * 조건은 모두 **카드 수** 기준이라 덱 크기(9~12장)와 무관하게 동작한다.
     */
    val RULES: List<DeckSynergy> = listOf(
        DeckSynergy(
            id = "flame_bond",
            name = "화염 결속",
            icon = "🔥",
            condition = "화염 3장 이상",
            attackBonusPercent = 12,
            defenseBonusPercent = 0,
            matches = { cards -> count(cards, Element.FIRE) >= 3 }
        ),
        DeckSynergy(
            id = "gale_chain",
            name = "질풍 연격",
            icon = "🌪",
            condition = "바람 3장 이상",
            attackBonusPercent = 10,
            defenseBonusPercent = 3,
            matches = { cards -> count(cards, Element.WIND) >= 3 }
        ),
        DeckSynergy(
            id = "frost_guard",
            name = "빙결 수호진",
            icon = "❄",
            condition = "빙결 3장 이상",
            attackBonusPercent = 0,
            defenseBonusPercent = 12,
            matches = { cards -> count(cards, Element.ICE) >= 3 }
        ),
        DeckSynergy(
            id = "radiant_choir",
            name = "성광의 성가",
            icon = "✨",
            condition = "빛 3장 이상",
            attackBonusPercent = 8,
            defenseBonusPercent = 6,
            matches = { cards -> count(cards, Element.LIGHT) >= 3 }
        ),
        DeckSynergy(
            id = "abyss_pact",
            name = "심연의 서약",
            icon = "🌑",
            condition = "어둠 3장 이상",
            attackBonusPercent = 11,
            defenseBonusPercent = 0,
            matches = { cards -> count(cards, Element.DARK) >= 3 }
        ),
        DeckSynergy(
            id = "eclipse",
            name = "일식의 공명",
            icon = "🌓",
            condition = "빛과 어둠을 함께 편성",
            attackBonusPercent = 8,
            defenseBonusPercent = 8,
            matches = { cards ->
                count(cards, Element.LIGHT) >= 1 && count(cards, Element.DARK) >= 1
            }
        ),
        DeckSynergy(
            id = "prism",
            name = "오색 만화경",
            icon = "🌈",
            condition = "5속성 전부 편성",
            attackBonusPercent = 15,
            defenseBonusPercent = 15,
            matches = { cards ->
                cards.isNotEmpty() && Element.entries.all { element -> count(cards, element) >= 1 }
            }
        ),
        DeckSynergy(
            id = "fate_trio",
            name = "창세의 삼인방",
            icon = "🕊",
            condition = "No.1·2·3 함께 편성",
            attackBonusPercent = 10,
            defenseBonusPercent = 10,
            matches = { cards -> CardCatalog.STARTER_IDS.all { id -> countIds(cards, listOf(id)) >= 1 } }
        ),
        DeckSynergy(
            id = "demon_vow",
            name = "마왕의 서약",
            icon = "👑",
            condition = "마왕 + 같은 속성 3장 이상(마왕 포함)",
            attackBonusPercent = 13,
            defenseBonusPercent = 0,
            matches = { cards ->
                DEMON_LORD_IDS.any { lordId ->
                    val lord = cards.firstOrNull { it.id == lordId } ?: return@any false
                    count(cards, lord.element) >= 3
                }
            }
        ),
        DeckSynergy(
            id = "new_gen",
            name = "신세대 개척자",
            icon = "🌟",
            condition = "No.201 이후 3장 이상",
            attackBonusPercent = 9,
            defenseBonusPercent = 9,
            matches = { cards -> cards.count { it.id in NEW_GEN_RANGE } >= 3 }
        )
    )

    /**
     * 지금 편성에 켜진 시너지 — 조건 충족 + 강한 순 최대 [MAX_ACTIVE]개.
     * 정렬은 (공격+방어) 내림차순 → 같은 값이면 [RULES] 순서.
     */
    fun active(cards: List<TcgCard>): List<DeckSynergy> {
        if (cards.size < MIN_DECK_CARDS) return emptyList()
        return RULES.withIndex()
            .filter { (_, rule) -> rule.matches(cards) }
            .sortedWith(
                compareByDescending<IndexedValue<DeckSynergy>> { it.value.totalBonusPercent }
                    .thenBy { it.index }
            )
            .take(MAX_ACTIVE)
            .map { it.value }
    }

    /** 켜진 시너지의 공격 보너스 합 (상한 [MAX_ATTACK_BONUS]) */
    fun attackBonusPercent(cards: List<TcgCard>): Int =
        active(cards).sumOf { it.attackBonusPercent }.coerceAtMost(MAX_ATTACK_BONUS)

    /** 켜진 시너지의 방어 보너스 합 (상한 [MAX_DEFENSE_BONUS]) */
    fun defenseBonusPercent(cards: List<TcgCard>): Int =
        active(cards).sumOf { it.defenseBonusPercent }.coerceAtMost(MAX_DEFENSE_BONUS)

    /** 아직 조건을 못 채운 시너지 — 편성 화면의 「다음 목표」 안내에 쓴다 */
    fun inactive(cards: List<TcgCard>): List<DeckSynergy> {
        val on = active(cards).map { it.id }.toSet()
        return RULES.filter { it.id !in on }
    }

    /** 한 줄 요약 (`🔥 화염 결속 · 🌈 오색 만화경 → 공격 +27% · 방어 +15%`) */
    fun summaryLine(cards: List<TcgCard>): String {
        val on = active(cards)
        if (on.isEmpty()) return "시너지 없음 — 같은 속성 3장 또는 5속성 조합을 노려 보세요."
        return on.joinToString(" · ") { "${it.icon} ${it.name}" } +
            " → 공격 +${attackBonusPercent(cards)}%" +
            (if (defenseBonusPercent(cards) > 0) " · 방어 +${defenseBonusPercent(cards)}%" else "")
    }
}
