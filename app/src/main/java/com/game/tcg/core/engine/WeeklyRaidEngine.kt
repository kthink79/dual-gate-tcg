package com.game.tcg.core.engine

import com.game.tcg.core.model.CardCatalog
import com.game.tcg.core.model.Element
import com.game.tcg.core.model.MidBossCatalog

/**
 * 주간 속성 보스 레이드 — 2026-11-29 v0.8.0 신규.
 *
 * 사용자 요청: *"주간 단위로 유리 속성이 바뀌는 보스 도전 모드(조각 보상)"*.
 *
 * 규칙
 *  - 주 단위(에포크 7일)로 보스가 **5속성 순환**한다 — 같은 주에는 항상 같은 보스다.
 *    (월요일 00:00 이 아니라 에포크 주 경계라 기기 시간대와 무관하게 모두 같은 보스를 본다)
 *  - 보스 속성에 **유리한 속성**으로 때리면 상성 배율(1.45~1.70배)에 더해
 *    [ADVANTAGE_BONUS_PERCENT]% 가 붙는다 — "이번 주는 이 속성으로 덱을 짜라"는 신호.
 *  - 보상은 **그 보스의 조각**(연성 재료)이다. 같은 주 첫 격파는 온전한 조각,
 *    재도전 격파는 1/3 조각 + 골드(파밍은 되지만 첫 격파만큼 크지 않다).
 *  - 보스는 이미 아트가 있는 카드(마왕 No.113 · 중간 보스 No.170~173)만 쓴다 —
 *    새 아트를 넣지 않아도 되고, 조각을 모으면 그 캐릭터를 연성으로 영입할 수 있다.
 *
 * Compose·Android 에 의존하지 않는 순수 계산이라 JVM 단위 테스트에서 그대로 검증한다.
 */
object WeeklyRaidEngine {

    /** 레이드 주 길이 (일) */
    const val WEEK_DAYS: Int = 7

    /** 이번 주 유리 속성으로 때릴 때 추가 피해 (%) — 상성 배율 위에 더해진다 */
    const val ADVANTAGE_BONUS_PERCENT: Int = 20

    /** 첫 격파 조각 보상 외에 매번 주는 골드 */
    const val CLEAR_REWARD_GOLD: Int = 900

    /** 첫 격파에 함께 주는 보석 */
    const val FIRST_CLEAR_REWARD_GEMS: Int = 8

    /** 재도전 격파 조각 = 첫 격파 조각 ÷ 이 값 */
    const val REPEAT_SHARD_DIVISOR: Int = 3

    /** 저장에 남기는 격파 주 기록 상한 (지난 주 기록은 밀려난다) */
    const val MAX_REMEMBERED_WEEKS: Int = 12

    /** 보스 1명 — 조각 보상 대상 카드 번호를 그대로 들고 있다 */
    data class RaidBoss(
        /** 아트·조각의 대상이 되는 카드 번호 (CardCatalog 또는 MidBossCatalog) */
        val cardId: Int,
        val name: String,
        val title: String,
        val element: Element,
        /** 보스 전체 HP — 한 덱으로 여러 턴에 걸쳐 깎는 양 */
        val maxHp: Int,
        /** 보스 카드 1장의 턴당 공격력 */
        val atk: Int,
        /** 첫 격파 조각 보상 */
        val shardReward: Int
    ) {
        /** 화면 제목 (`👑 선혈과 파멸의 폭군 카밀라`) */
        val displayName: String get() = "$title $name"

        /** 이 보스에게 유리한(때리면 강한) 속성 */
        val advantageElement: Element? get() = advantageElement(element)
    }

    /** 5속성 순환 보스 — 아트가 이미 있는 카드만 쓴다 */
    val BOSSES: List<RaidBoss> = listOf(
        RaidBoss(
            cardId = 113,
            name = "카밀라",
            title = "선혈과 파멸의 폭군",
            element = Element.FIRE,
            maxHp = 42_000,
            atk = 2_600,
            shardReward = 15
        ),
        RaidBoss(
            cardId = MidBossCatalog.PAPILIA.id,
            name = MidBossCatalog.PAPILIA.name,
            title = MidBossCatalog.PAPILIA.title,
            element = MidBossCatalog.PAPILIA.element,
            maxHp = 40_000,
            atk = 2_400,
            shardReward = 12
        ),
        RaidBoss(
            cardId = MidBossCatalog.NAIADRA.id,
            name = MidBossCatalog.NAIADRA.name,
            title = MidBossCatalog.NAIADRA.title,
            element = MidBossCatalog.NAIADRA.element,
            maxHp = 41_000,
            atk = 2_500,
            shardReward = 12
        ),
        RaidBoss(
            cardId = MidBossCatalog.SIGRUN.id,
            name = MidBossCatalog.SIGRUN.name,
            title = MidBossCatalog.SIGRUN.title,
            element = MidBossCatalog.SIGRUN.element,
            maxHp = 43_000,
            atk = 2_700,
            shardReward = 12
        ),
        RaidBoss(
            cardId = MidBossCatalog.ROSALIND.id,
            name = MidBossCatalog.ROSALIND.name,
            title = MidBossCatalog.ROSALIND.title,
            element = MidBossCatalog.ROSALIND.element,
            maxHp = 44_000,
            atk = 2_800,
            shardReward = 15
        )
    )

    /** 에포크 일 → 주 번호 (음수 일수도 안전하게 내림 나눗셈) */
    fun weekIndex(epochDay: Int): Int = Math.floorDiv(epochDay, WEEK_DAYS)

    /** 주 번호 → 이번 주 보스 (5명 순환) */
    fun bossForWeek(weekIndex: Int): RaidBoss =
        BOSSES[Math.floorMod(weekIndex, BOSSES.size)]

    /** 에포크 일 → 이번 주 보스 */
    fun bossForEpochDay(epochDay: Int): RaidBoss = bossForWeek(weekIndex(epochDay))

    /** 이번 주 보스에게 유리한 속성 (없으면 null — 빛·어둠은 서로 카운터라 항상 있다) */
    fun advantageElement(bossElement: Element): Element? =
        Element.entries.firstOrNull { it.isAdvantageAgainst(bossElement) }

    /** 이번 주 유리 속성으로 때릴 때의 추가 피해 % (아니면 0) */
    fun advantageBonusPercent(attackerElement: Element, bossElement: Element): Int =
        if (attackerElement.isAdvantageAgainst(bossElement)) ADVANTAGE_BONUS_PERCENT else 0

    /** 이번 주 남은 일수 (오늘 포함 — 주 마지막 날이면 1) */
    fun daysLeftInWeek(epochDay: Int): Int = WEEK_DAYS - Math.floorMod(epochDay, WEEK_DAYS)

    /** 이번 주 보스를 이미 격파했는지 */
    fun isClearedThisWeek(clearedWeeks: List<Int>, weekIndex: Int): Boolean =
        clearedWeeks.contains(weekIndex)

    /** 격파 주 기록에 이번 주를 더한다 (최근 [MAX_REMEMBERED_WEEKS]주만 유지) */
    fun withClearedWeek(clearedWeeks: List<Int>, weekIndex: Int): List<Int> =
        (clearedWeeks + weekIndex).distinct().sorted().takeLast(MAX_REMEMBERED_WEEKS)

    /** 격파 보상 — 이번 주 첫 격파인지에 따라 조각이 달라진다 */
    data class Reward(
        val shardCardId: Int,
        val shardCount: Int,
        val gold: Int,
        val gems: Int,
        val firstClear: Boolean
    ) {
        /** 결과 패널·로그에 쓰는 한 줄 */
        val label: String
            get() = buildList {
                add("🧩 조각 +$shardCount")
                add("🪙 ${gold}G")
                if (gems > 0) add("💎 $gems")
            }.joinToString(" · ")
    }

    /** 격파 보상 계산 */
    fun reward(boss: RaidBoss, firstClear: Boolean): Reward = Reward(
        shardCardId = boss.cardId,
        shardCount = if (firstClear) boss.shardReward else (boss.shardReward / REPEAT_SHARD_DIVISOR).coerceAtLeast(1),
        gold = CLEAR_REWARD_GOLD,
        gems = if (firstClear) FIRST_CLEAR_REWARD_GEMS else 0,
        firstClear = firstClear
    )

    /** 보스가 조각으로 영입 가능한 카드인지 (중간 보스는 심연 연성 대상) */
    fun isCraftable(cardId: Int): Boolean =
        CardCatalog.find(cardId) != null || MidBossCatalog.find(cardId) != null
}
