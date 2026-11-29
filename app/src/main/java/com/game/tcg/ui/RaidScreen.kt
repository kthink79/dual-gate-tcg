package com.game.tcg.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.game.tcg.core.engine.DeckSynergyEngine
import com.game.tcg.core.engine.WeeklyRaidEngine
import com.game.tcg.core.model.VisualState
import androidx.compose.ui.unit.sp

/**
 * 👑 주간 속성 보스 레이드 — 2026-11-29 v0.8.0 신규.
 *
 * 사용자 요청: *"주간 단위로 유리 속성이 바뀌는 보스 도전 모드(조각 보상)"*.
 *
 * 화면 구성 (위 → 아래)
 *  1. 이번 주 보스 카드 — 2:3 원화 · 이름·칭호 · 속성 배지
 *  2. 이번 주 유리 속성 + 추가 피해 · 남은 일수 · 격파 여부
 *  3. 보스 HP / 턴당 공격 / 첫 격파 조각 보상
 *  4. 내 덱 시너지 한 줄 + 출전 덱 전투력
 *  5. 「도전」 버튼 (격파 후에도 재도전 = 조각 1/3 + 골드)
 *
 * 주가 바뀌면 보스가 5속성 순환으로 바뀌고, 새 주의 첫 격파에 온전한 조각을 준다.
 */
@Composable
fun RaidScreen(
    state: TcgGameState,
    onStartRaid: () -> Unit,
    onOpenDeck: () -> Unit
) {
    val boss = state.raidBoss
    val cleared = state.isRaidClearedThisWeek
    val advantage = boss.advantageElement
    val accent = elementColor(boss.element)

    ScreenFrame {
        // ── 헤더: 주간 레이드 + 주차 + 남은 일수 ──
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "RAID",
                color = Color.White,
                fontSize = TcgType.TITLE.sp,
                fontWeight = FontWeight.Black,
                fontStyle = FontStyle.Italic
            )
            Spacer(Modifier.width(8.dp))
            Text("주간 속성 보스", color = TcgColors.Muted, fontSize = TcgType.LABEL.sp)
            Spacer(Modifier.weight(1f))
            Pill(if (cleared) "이번 주 격파" else "도전 가능", if (cleared) TcgColors.Heal else TcgColors.Gold, filled = true)
        }

        // ── ① 보스 카드 ──
        SectionCard(
            title = boss.displayName,
            badge = boss.element.displayName,
            accent = accent
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(
                    modifier = Modifier
                        .width(132.dp)
                        .aspectRatio(CardLayoutRules.TILE_ASPECT)
                        .clip(RoundedCornerShape(12.dp))
                        .background(TcgColors.SurfaceAlt)
                        .border(2.dp, accent.copy(alpha = 0.85f), RoundedCornerShape(12.dp))
                ) {
                    CardArtImage(
                        cardId = boss.cardId,
                        visual = VisualState.BATTLE,
                        contentDescription = boss.displayName,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize(),
                        targetWidthPx = 480
                    )
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(4.dp)
                            .clip(RoundedCornerShape(50))
                            .background(Color(0xD9120E1C))
                            .padding(horizontal = 7.dp, vertical = 2.dp)
                    ) {
                        Text("👑 BOSS", color = accent, fontSize = TcgType.TILE_MARK.sp, fontWeight = FontWeight.Bold)
                    }
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        boss.title,
                        color = TcgColors.Text,
                        fontSize = TcgType.BODY_SMALL.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2
                    )
                    Text(
                        "HP ${thousands(boss.maxHp)} · 턴당 공격 ${thousands(boss.atk)}",
                        color = TcgColors.Muted,
                        fontSize = TcgType.LABEL.sp
                    )
                    // 이번 주 유리 속성 — 이 속성으로 때리면 추가 피해
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "이번 주 유리 속성",
                            color = TcgColors.Muted,
                            fontSize = TcgType.LABEL.sp
                        )
                        Spacer(Modifier.width(6.dp))
                        if (advantage != null) {
                            Pill(
                                "${CollectionCatalog.elementBadge(advantage)} ${advantage.displayName} +${WeeklyRaidEngine.ADVANTAGE_BONUS_PERCENT}%",
                                elementColor(advantage),
                                filled = true
                            )
                        } else {
                            Pill("없음", TcgColors.Muted)
                        }
                    }
                    Text(
                        "보상 · 🧩 ${boss.name} 조각 +${boss.shardReward}" +
                            (if (cleared) " (재도전 +${(boss.shardReward / WeeklyRaidEngine.REPEAT_SHARD_DIVISOR).coerceAtLeast(1)})" else ""),
                        color = TcgColors.Gold,
                        fontSize = TcgType.LABEL.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        // ── ② 이번 주 안내 — 남은 일수 · 누적 ──
        SectionCard(title = "이번 주", badge = "W${state.raidWeekIndex}", accent = TcgColors.Mana) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                RaidStat("남은 일수", "${state.raidDaysLeft}일", TcgColors.Mana, Modifier.weight(1f))
                RaidStat("도전", "${state.raidAttempts}회", TcgColors.Violet, Modifier.weight(1f))
                RaidStat("격파", "${state.raidWins}회", TcgColors.Heal, Modifier.weight(1f))
            }
            Text(
                "같은 주에는 항상 같은 보스입니다. 주가 바뀌면 5속성 순환으로 다음 보스가 열립니다.",
                color = TcgColors.Muted,
                fontSize = TcgType.LABEL.sp,
                lineHeight = 15.sp
            )
        }

        // ── ③ 내 덱 시너지 ──
        SectionCard(title = "내 덱 시너지", badge = "공격 +${state.synergyAttackPercent}%", accent = TcgColors.Violet) {
            state.activeSynergies.forEach { synergy ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(synergy.icon, fontSize = TcgType.LABEL.sp)
                    Spacer(Modifier.width(6.dp))
                    Text(
                        "${synergy.name} · ${synergy.bonusLabel}",
                        color = TcgColors.Text,
                        fontSize = TcgType.LABEL.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            if (state.activeSynergies.isEmpty()) {
                Text(
                    DeckSynergyEngine.summaryLine(state.equippedCards),
                    color = TcgColors.Muted,
                    fontSize = TcgType.LABEL.sp
                )
            }
            Text(
                "유리 속성 ${advantage?.displayName ?: "—"} 로 덱을 짜면 상성 배율 위에 +${WeeklyRaidEngine.ADVANTAGE_BONUS_PERCENT}% 가 더 붙습니다.",
                color = TcgColors.Muted,
                fontSize = TcgType.LABEL.sp
            )
        }

        // ── ④ 도전 / 덱 편성 ──
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(16.dp))
                    .background(
                        Brush.horizontalGradient(
                            listOf(accent.copy(alpha = 0.9f), TcgColors.Violet.copy(alpha = 0.9f))
                        )
                    )
                    .border(1.dp, Color.White.copy(alpha = 0.35f), RoundedCornerShape(16.dp))
                    .clickable { onStartRaid() }
                    .padding(vertical = 14.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    if (cleared) "👑 재도전" else "⚔ 주간 보스 도전",
                    color = Color.White,
                    fontSize = TcgType.SECTION.sp,
                    fontWeight = FontWeight.Black
                )
            }
            Box(
                modifier = Modifier
                    .width(96.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(TcgColors.SurfaceAlt)
                    .border(1.dp, TcgColors.Line, RoundedCornerShape(16.dp))
                    .clickable { onOpenDeck() }
                    .padding(vertical = 14.dp),
                contentAlignment = Alignment.Center
            ) {
                Text("📜 덱 편성", color = TcgColors.Text, fontSize = TcgType.LABEL.sp, fontWeight = FontWeight.Bold)
            }
        }

        Text(
            "레이드 보스 격파 보상은 그 캐릭터의 조각 — 모아서 성장 화면의 연성으로 영입할 수 있습니다.",
            color = TcgColors.Muted,
            fontSize = TcgType.LABEL.sp,
            lineHeight = 15.sp
        )
    }
}

/** 레이드 통계 한 칸 */
@Composable
private fun RaidStat(label: String, value: String, accent: Color, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(accent.copy(alpha = 0.14f))
            .border(1.dp, accent.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(value, color = accent, fontSize = TcgType.NUMBER.sp, fontWeight = FontWeight.Black)
        Text(label, color = TcgColors.Muted, fontSize = TcgType.LABEL.sp)
    }
}

/** 1,000 단위 구분 (`42,000`) */
private fun thousands(value: Int): String {
    val digits = kotlin.math.abs(value).toString()
    val out = StringBuilder()
    digits.forEachIndexed { index, ch ->
        if (index > 0 && (digits.length - index) % 3 == 0) out.append(',')
        out.append(ch)
    }
    return (if (value < 0) "-" else "") + out
}
