package com.game.tcg.core.engine

/**
 * 빈사(瀕死) 구조 규칙 — 2026-12-02 v0.9.0 대기열 `tcg-feature-near-death-retreat`.
 *
 * 사용자 요청 원문:
 * > "전투 중 캐릭터가 사망 위기(치명상/HP 임계 이하 또는 빈사 판정)에 빠졌을 때 즉시 사망 처리하지 않고
 * >  플레이어가 해당 캐릭터를 후퇴시킬지 계속 싸울지 선택할 수 있는 팝업/선택지 추가
 * >  (자동전투 중에도 정지·선택 가능하도록 확인)"
 *
 * 로그라이크 규칙상 이 게임에서 카드가 쓰러지면 **영구 상실**(기억·강화 초기화)이다.
 * 그래서 적의 일격이 치명타가 되는 순간 바로 상실시키지 않고,
 *
 *  1. HP 를 [SAVED_HP] 로 **붙잡아** 빈사 상태로 세우고([hpAfterEnemyHit])
 *  2. 잔여 HP 비율이 [HP_THRESHOLD_RATIO] 이하이면 플레이어에게 후퇴/계속 선택지를 띄운다([shouldAsk])
 *
 * 한 전투에서 같은 카드에게는 **한 번만** 묻는다 — 계속 싸우기를 고른 카드는
 * 다음 치명타부터 기존 규칙대로 쓰러진다(선택이 무한 반복되지 않는다).
 *
 * 화면 없이 검증할 수 있도록 판정만 이 파일에 모은다(JVM 단위 테스트 대상).
 */
object NearDeathRule {

    /** 이 비율 이하로 떨어지면 「사망 위기」로 본다 — 전장 카드 배지(위기)와 같은 기준 */
    const val HP_THRESHOLD_RATIO: Float = 0.15f

    /** 치명타를 붙잡아 두는 빈사 HP */
    const val SAVED_HP: Int = 1

    /** 잔여 HP 비율 (0~1) */
    fun hpRatio(hp: Int, maxHp: Int): Float =
        if (maxHp <= 0) 0f else (hp.toFloat() / maxHp).coerceIn(0f, 1f)

    /** 이번 피해가 치명타인지 (HP 가 0 이하로 내려간다) */
    fun isLethal(hp: Int, damage: Int): Boolean = hp - damage <= 0

    /**
     * 적의 피해 1회를 적용한 뒤의 HP.
     *
     * [guard] 가 켜져 있으면(아직 선택지를 묻지 않은 카드) 치명타를 0 이 아니라
     * [SAVED_HP] 로 붙잡아 **즉시 영구 상실을 막는다**. 꺼져 있으면 기존 규칙대로 0.
     */
    fun hpAfterEnemyHit(hp: Int, damage: Int, guard: Boolean = true): Int {
        val raw = hp - damage
        if (raw > 0) return raw
        return if (guard) SAVED_HP else 0
    }

    /**
     * 지금 이 카드에게 후퇴 선택지를 물어야 하는지.
     *
     *  - 이미 물은 카드([alreadyAsked])는 다시 묻지 않는다
     *  - 살아 있고(HP > 0) HP 비율이 [HP_THRESHOLD_RATIO] 이하일 때만 묻는다
     */
    fun shouldAsk(hp: Int, maxHp: Int, alreadyAsked: Boolean): Boolean =
        !alreadyAsked && hp > 0 && hpRatio(hp, maxHp) <= HP_THRESHOLD_RATIO

    /** 「계속 싸운다」를 고른 카드는 이번 전투에서 붙잡아 주지 않는다 — 다음 치명타는 그대로 사망 */
    fun guardFor(battleGuardDisabled: Boolean): Boolean = !battleGuardDisabled
}
