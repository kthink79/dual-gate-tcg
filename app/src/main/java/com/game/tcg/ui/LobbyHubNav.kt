package com.game.tcg.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * 하단 4탭(허브) 내비게이션 — 2026-12-04 v0.9.4 사용자 요청
 * 「메뉴가 너무 복잡하다 — 3~4개 큰 탭으로 단순하게」.
 *
 * 이전에는 로비 좌·우에 5+5개 작은 버튼(측면 레일)이 서 있었고, 화면을 옮길 때마다
 * 로비로 돌아와 다시 찾아야 했다. 지금은 **로비와 모든 기능 화면 아래에 같은 4탭 바**가
 * 있어서 어디서든 한 번에 영역을 건넌다.
 *
 *  ⚔ 전투 · ⚒ 덱·성장 · 🃏 도감·탐험 · 🛒 상점
 *
 * 탭 높이·글씨는 [TcgType.LABEL] 이상으로 키워 손가락으로 누르기 쉽고,
 * 시스템 내비게이션 바 인셋([navigationBarsPadding])을 지켜 맨 아래 탭이 가려지지 않는다.
 */
@Composable
fun LobbyHubBar(
    current: LobbyDestination,
    modifier: Modifier = Modifier,
    urgentHubs: Set<LobbyHub> = emptySet(),
    onOpenScreen: (LobbyDestination) -> Unit
) {
    val currentHub = LobbyHub.of(current)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(TcgColors.Surface)
    ) {
        // 상단 얇은 구분선 — 화면 본문과 탭 바를 나눈다
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(TcgColors.Line)
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 6.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            LobbyHub.entries.forEach { hub ->
                val selected = hub == currentHub
                val accent = hubAccent(hub)
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (selected) accent.copy(alpha = 0.16f) else Color.Transparent)
                        .then(
                            if (selected) {
                                Modifier.border(1.dp, accent.copy(alpha = 0.75f), RoundedCornerShape(12.dp))
                            } else {
                                Modifier
                            }
                        )
                        .clickable { onOpenScreen(hub.home) }
                        .padding(vertical = 5.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(1.dp)
                ) {
                    Box {
                        Text(
                            hub.icon,
                            fontSize = 19.sp,
                            color = if (selected) accent else TcgColors.Muted
                        )
                        // 이 영역에 급한 알림이 있으면 오른쪽 위에 작은 점
                        if (hub in urgentHubs) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(TcgColors.Danger)
                            )
                        }
                    }
                    Text(
                        hub.label,
                        color = if (selected) accent else TcgColors.Muted,
                        fontSize = TcgType.LABEL.sp,
                        fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.SemiBold,
                        textAlign = TextAlign.Center,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

/**
 * 화면 위쪽 허브 서브탭 — 같은 허브의 다른 화면으로 바로 건넌다.
 *
 * 예) 스테이지 화면 위쪽에 「🗺 스테이지 · 👑 레이드 · 📖 시나리오 · ⚔ 이계 전투」.
 * 한 칸뿐인 허브(상점)에서는 아무것도 그리지 않는다.
 */
@Composable
fun HubSubTabBar(
    hub: LobbyHub,
    current: LobbyDestination,
    modifier: Modifier = Modifier,
    onOpenScreen: (LobbyDestination) -> Unit
) {
    if (hub.destinations.size <= 1) return
    val selectedIndex = hub.destinations.indexOf(current).coerceAtLeast(0)
    TcgIconTabBar(
        tabs = hub.tabs,
        selectedIndex = selectedIndex,
        modifier = modifier,
        accent = hubAccent(hub),
        onSelect = { index -> hub.destinations.getOrNull(index)?.let(onOpenScreen) }
    )
}

/** 허브별 강조색 — 탭·서브탭·점 표시가 같은 색을 쓴다 */
fun hubAccent(hub: LobbyHub): Color = when (hub) {
    LobbyHub.BATTLE -> TcgColors.Violet
    LobbyHub.GROWTH -> TcgColors.Gold
    LobbyHub.ARCHIVE -> TcgColors.Mana
    LobbyHub.SHOP -> TcgColors.Heal
}

/** 급한 알림이 있는 허브 집합 — 하단 탭의 빨간 점 표시용 (Compose 무관 로직) */
fun urgentHubsOf(alerts: List<LobbyAlert>): Set<LobbyHub> =
    alerts.filter { it.isUrgent }.mapNotNull { it.destination.hub }.toSet()

/**
 * 상단 한 줄 제목 — 아이콘 + 화면 이름만 크게.
 * (이전의 2줄 제목 + 긴 설명문(tagline)은 첫 화면을 텍스트로 채워 없앴다.
 * 어느 영역에 있는지는 아래 하단 탭과 서브탭이 함께 알려 준다)
 */
@Composable
fun HubBreadcrumb(
    current: LobbyDestination,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Text(current.icon, fontSize = TcgType.SECTION.sp)
        Text(
            current.label,
            color = TcgColors.Text,
            fontSize = TcgType.SECTION.sp,
            fontWeight = FontWeight.ExtraBold,
            maxLines = 1
        )
    }
}

/**
 * 상단 복귀 버튼 「⌂」 — 어떤 화면에서든 메인 로비로.
 */
@Composable
fun HubHomeButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(TcgColors.Violet.copy(alpha = 0.18f))
            .border(1.dp, TcgColors.Violet.copy(alpha = 0.6f), RoundedCornerShape(50))
            .clickable { onClick() }
            .padding(horizontal = 10.dp, vertical = 5.dp),
        contentAlignment = Alignment.Center
    ) {
        Text("⌂ 홈", color = TcgColors.Violet, fontSize = TcgType.LABEL.sp, fontWeight = FontWeight.Bold)
    }
}
