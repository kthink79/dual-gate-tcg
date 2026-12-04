package com.game.tcg.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.game.tcg.core.model.Element
import com.game.tcg.core.model.StageCatalog
import com.game.tcg.core.model.VisualState

/**
 * 메인 로비 — 캐릭터 중심 화면.
 *
 * 2026-11-16 사용자 요청(실기기 스크린샷) 반영:
 *  - 상단은 **1줄**만 — 차원 에너지 · 재화 3종 · 음소거 아이콘 · 「📊 정보」 버튼.
 *    (스테이지·덱 전투력·보유 인원·정신 상태·자동 저장·인트로 다시보기·새 게임은
 *     [LobbyInfoOverlay] 패널로 옮겨 캐릭터 얼굴/상반신을 가리지 않게 했다.)
 *  - 하단 캐릭터 정보도 이름·칭호·호감도·4종 비주얼(전투·일상·데이트·미니어처)·캐릭터 전환만 남겨 컴팩트하게 정돈.
 *  - 좌·우 측면 레일의 서브메뉴 6종은 그대로.
 *
 * 2026-11-20 사용자 요청(태블릿 가로 실기 스크린샷) 반영:
 *  - 대표 캐릭터 원화(2:3)가 가로 화면에서 Crop 으로 채워지며 **머리가 잘리던 문제**를
 *    [AmbientCharacterBackdrop] 으로 교체 — 좌우는 같은 원화의 블러 앰비언트,
 *    중앙은 2:3 그대로 잘림 없이.
 *  - 태블릿 대화면에서 좌우 레일·상단 재화 바·하단 캐릭터 패널이 구석에 작게 몰리지 않도록
 *    [ResponsiveLayout.uiScale] 배율을 글자·여백·버튼 크기에 곱한다(휴대폰은 1.0 그대로).
 *
 * 2026-12-04 v0.9.4 — 메뉴 단순화:
 *  - 좌·우 측면 레일 10개를 없애고 **하단 4탭(허브) 바**로 대체했다([LobbyHubBar]).
 *    탭 순서: ⚔ 전투 · ⚒ 덱·성장 · 🃏 도감·탐험 · 🛒 상점 — 모든 화면에서 같은 위치다.
 *  - 캐릭터 이름 바로 위에 **「▶ 이어서 전투」** 큰 버튼을 두어, 로비을 열면 할 일이 한눈에 보인다.
 *  - 해금 조건·진행 안내 같은 긴 설명문은 걷어내고 카드 그림과 큰 글씨만 남겼다.
 */
@Composable
fun MainLobbyScreen(
    state: TcgGameState,
    audioManager: com.game.tcg.audio.AudioManager? = null,
    audioSettings: com.game.tcg.audio.AudioSettings? = null,
    onOpenScreen: (LobbyDestination) -> Unit,
    /** 「▶ 이어서 전투」 — 앞 스테이지를 골라 둔 채 스테이지 화면을 연다 (v0.9.4) */
    onContinueCampaign: () -> Unit = {},
    onSelectHero: (Int) -> Unit,
    onCycleHero: (Int) -> Unit,
    onSelectVisual: (VisualState) -> Unit,
    onReplayIntro: () -> Unit = {},
    /** 「새 게임」 — 확인 다이얼로그에서 승인했을 때만 불린다 */
    onResetGame: () -> Unit = {},
    /** 「📊 정보」 패널 열기 / 닫기 */
    onOpenInfo: () -> Unit = {},
    onCloseInfo: () -> Unit = {},
    /** 상단 음소거 아이콘 — BGM·SFX 를 함께 끄고 켠다 */
    onToggleBgm: () -> Unit = {},
    onToggleSfx: () -> Unit = {},
    // 2026-11-29 v0.8.0 — 저장 복구 배너 · 세이브 텍스트 내보내기/가져오기
    /** 저장 파일을 읽지 못했을 때 뜨는 배너의 「확인」 */
    onDismissSaveNotice: () -> Unit = {},
    /** 📤 현재 진행을 텍스트로 (클립보드 복사용) */
    onExportSaveText: () -> String = { "" },
    /** 📥 붙여넣은 텍스트 검사 */
    onInspectSaveText: (String?) -> com.game.tcg.persistence.SaveImportPreview =
        { com.game.tcg.persistence.SaveTransfer.inspect(it) },
    /** 📥 검사된 텍스트로 복원 (성공하면 true) */
    onImportSaveText: (String) -> Boolean = { false }
) {
    val hero = state.lobbyHero
    val profile = state.lobbyHeroProfile
    val roster = state.lobbyRoster
    val settings = audioSettings ?: state.audioSettings
    val muted = !settings.bgmEnabled && !settings.sfxEnabled

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(TcgColors.Background)
    ) {
        // 태블릿·대화면 배율 — 휴대폰(짧은 변 ≤420dp)은 1.0 이라 기존 화면과 동일
        val uiScale = ResponsiveLayout.uiScale(maxWidth.value, maxHeight.value)
        // 2026-11-28 v0.6.1 — 높이가 낮은 가로 모드(폰 가로 등)에서는 하단 패널·좌우 레일이 겹친다
        val short = ResponsiveLayout.isShortViewport(maxHeight.value)

        // ── 중앙 대형 캐릭터 아트 (화면의 주인공) — 가로 화면에서도 머리 잘림 없이 ──
        AmbientCharacterBackdrop(
            cardId = hero.id,
            visual = state.lobbyVisual,
            contentDescription = "${hero.name} 대표 캐릭터",
            modifier = Modifier.fillMaxSize(),
            targetWidthPx = 1080
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            Color(0xB30B0A12),
                            Color(0x0A0B0A12),
                            Color(0x1A0B0A12),
                            Color(0xF20B0A12)
                        )
                    )
                )
        )

        // 좌우 레일·상단 재화 바·하단 캐릭터 패널 — 태블릿 배율을 한 번에 적용한다
        ScaledHud(uiScale) {
        // ── ① 최상단 1줄: 차원·재화 요약 + 음소거 + 📊 정보 ──
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .padding(horizontal = 8.dp, vertical = if (short) 4.dp else 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            // 좁은 화면에서도 🔊·📊 가 밀려나지 않도록 요약 칩 줄만 가로 스크롤에 담는다
            Row(
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(rememberScrollState()),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                // 좁은 화면에서도 재화 4종 + 정보 버튼이 한 줄에 들어가도록 제목은 아이콘만 남긴다
                LobbySummaryChip("🎴", TcgColors.Violet)
                LobbyInfoPanel.topSummary(state).forEach { entry ->
                    LobbySummaryChip(entry.line, entry.tone.color())
                }
            }
            // 작은 음소거 아이콘 — 누르면 BGM·SFX 를 함께 끄고 켠다
            Box(
                modifier = Modifier
                    .width(28.dp)
                    .height(24.dp)
                    .clip(RoundedCornerShape(50))
                    .background(Color(0x99120E1C))
                    .border(1.dp, TcgColors.Line, RoundedCornerShape(50))
                    .clickable {
                        if (muted) {
                            if (!settings.bgmEnabled) onToggleBgm()
                            if (!settings.sfxEnabled) onToggleSfx()
                        } else {
                            if (settings.bgmEnabled) onToggleBgm()
                            if (settings.sfxEnabled) onToggleSfx()
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                Text(if (muted) "🔇" else "🔊", fontSize = TcgType.LABEL.sp)
            }
            // 📊 정보 — 상세 정보·설정·경보·인트로 다시보기·새 게임이 모두 여기로
            val alertCount = LobbyInfoPanel.alertCount(state)
            val urgent = LobbyInfoPanel.hasUrgentAlert(state)
            val infoColor = if (urgent) TcgColors.Danger else TcgColors.Violet
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(infoColor.copy(alpha = 0.22f))
                    .border(1.dp, infoColor.copy(alpha = 0.8f), RoundedCornerShape(50))
                    .clickable { onOpenInfo() }
                    .padding(horizontal = 9.dp, vertical = 4.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        LobbyInfoPanel.BUTTON_LABEL,
                        color = if (urgent) TcgColors.Danger else TcgColors.Text,
                        fontSize = TcgType.LABEL.sp,
                        fontWeight = FontWeight.Bold
                    )
                    if (alertCount > 0) {
                        Spacer(Modifier.width(3.dp))
                        Text("$alertCount", color = infoColor, fontSize = TcgType.LABEL.sp, fontWeight = FontWeight.ExtraBold)
                    }
                }
            }
        }

        // 2026-12-04 v0.9.4 — 좌·우 측면 레일(5+5개 작은 버튼)은 없어졌다.
        //  같은 10개 화면이 화면 아래 **하단 4탭 바**와 각 화면 위쪽 **서브탭**으로 옮겨졌다.
        //  (MainActivity 의 bottomBar 가 [LobbyHubBar] 를 그린다)

        // ── 하단: ▶ 이어서 전투 + 캐릭터 패널 (컴팩트 — 캐릭터 비중 최대화) ──
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
                .padding(horizontal = 12.dp, vertical = if (short) 4.dp else 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(if (short) 3.dp else 6.dp)
        ) {
            // ── ▶ 이어서 전투 — 로비에서 가장 먼저 보이는 핵심 액션 ──
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(50))
                    .background(Brush.horizontalGradient(listOf(TcgColors.Violet, TcgColors.Abyss)))
                    .border(1.dp, TcgColors.Gold.copy(alpha = 0.55f), RoundedCornerShape(50))
                    .clickable { onContinueCampaign() }
                    .padding(vertical = if (short) 8.dp else 11.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "▶ 이어서 전투",
                    color = Color(0xFF120E1C),
                    fontSize = 16.sp,
                    fontWeight = FontWeight.ExtraBold
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    "${state.frontStageNumber}번 · ${state.stageCleared.size}/${StageCatalog.TOTAL_STAGES}",
                    color = Color(0xFF1F1730),
                    fontSize = TcgType.LABEL.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            // 이름 + 칭호 (한 덩어리로)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                Pill(hero.element.displayName, elementColor(hero.element))
                if (profile?.isDemonLord == true) Pill("마왕", TcgColors.Danger, filled = true)
                Text(
                    profile?.displayName ?: hero.name,
                    color = TcgColors.Text,
                    fontSize = if (short) 18.sp else 21.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            if (!short) {
                Text(
                    profile?.title ?: hero.skillText,
                    color = TcgColors.Violet.copy(alpha = 0.95f),
                    fontSize = TcgType.LABEL.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
            // 호감도 · 전투력 · 상태 (한 줄)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                Pill("❤ ${state.lobbyHeroBond}/100", TcgColors.Gold)
                Pill("${hero.starLevel}★ ATK ${hero.atk}", TcgColors.Muted)
                if (state.combatPenalty.totalStacks > 0) {
                    Pill("🌫 ${state.combatPenalty.totalStacks}", TcgColors.Danger)
                }
                if (hero.isMemoryReset) {
                    Pill("🧩 ${hero.memoryFragments}/${com.game.tcg.core.model.TcgCard.MEMORY_FRAGMENT_TARGET}", TcgColors.Abyss)
                }
            }
            Box(modifier = Modifier.width(170.dp)) {
                StatBar(ratio = state.lobbyHeroBond / 100f, color = TcgColors.Gold, height = 5)
            }
            // 4종 비주얼 전환 (전투 · 일상 · 데이트 · 미니어처)
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ChipButton("① 전투", state.lobbyVisual == VisualState.BATTLE) {
                    onSelectVisual(VisualState.BATTLE)
                }
                ChipButton(
                    if (state.isLobbyCasualLookUnlocked) "② 일상" else "② 일상 🔒",
                    state.lobbyVisual == VisualState.CASUAL_CUTE,
                    if (state.isLobbyCasualLookUnlocked) TcgColors.Heal else TcgColors.Muted
                ) {
                    onSelectVisual(VisualState.CASUAL_CUTE)
                }
                ChipButton(
                    if (state.isLobbyDateLookUnlocked) "③ 데이트" else "③ 데이트 🔒",
                    state.lobbyVisual == VisualState.ROMANTIC_DATE,
                    TcgColors.Gold
                ) {
                    onSelectVisual(VisualState.ROMANTIC_DATE)
                }
                ChipButton(
                    "④ 미니어처",
                    state.lobbyVisual == VisualState.MINIATURE,
                    TcgColors.Abyss
                ) {
                    onSelectVisual(VisualState.MINIATURE)
                }
            }

            // 캐릭터 좌우 전환
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                HeroCycleButton("◀") { onCycleHero(-1) }
                Spacer(Modifier.width(8.dp))
                // 170명 이름 칩은 화면에 보이는 만큼만 구성한다(작은 기기 프레임 드롭 방지)
                LazyRow(
                    modifier = Modifier.weight(1f, fill = false),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    items(roster, key = { it }) { id ->
                        val chipProfile = TcgGameViewModel.profileOf(id)
                        ChipButton(
                            label = chipProfile?.displayName ?: "#$id",
                            selected = id == state.lobbyHeroId,
                            accent = elementColor(chipProfile?.element ?: Element.LIGHT)
                        ) {
                            onSelectHero(id)
                        }
                    }
                }
                Spacer(Modifier.width(8.dp))
                HeroCycleButton("▶") { onCycleHero(1) }
            }
            // 2026-12-04 v0.9.4 — 긴 해금·진행 설명문(「대표 캐릭터 1/3 · 일상 30 / 데이트 70 해금 · …」)은
            //  화면을 텍스트로 채워서 삭제했다. 지금은 이름·호감도·전투력과 비주얼 탭만 남긴다.
        }

        }

        // ── 🗂 저장 복구 안내 배너 (2026-11-29 v0.8.0) ──
        //    저장 파일을 읽을 수 없어 새 게임으로 시작한 경우, 원본은 .bak 으로 보관됨을 알리고
        //    사용자가 확인해야 새 진행이 파일로 저장된다.
        state.saveRecoveryNotice?.let { notice ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .padding(start = 8.dp, end = 8.dp, top = if (short) 32.dp else 38.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xF23E1A00))
                    .border(1.5.dp, TcgColors.Danger.copy(alpha = 0.8f), RoundedCornerShape(12.dp))
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("⚠", color = TcgColors.Danger, fontSize = TcgType.SECTION.sp)
                Spacer(Modifier.width(6.dp))
                Text(
                    notice,
                    color = TcgColors.Text,
                    fontSize = TcgType.LABEL.sp,
                    lineHeight = 15.sp,
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(6.dp))
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(TcgColors.Danger.copy(alpha = 0.9f))
                        .clickable { onDismissSaveNotice() }
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                ) {
                    Text("확인", color = Color.White, fontSize = TcgType.LABEL.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        // ── 📊 정보 패널 (모달 시트) ──
        if (state.isInfoPanelOpen) {
            LobbyInfoOverlay(
                state = state,
                onClose = onCloseInfo,
                onOpenDestination = onOpenScreen,
                onReplayIntro = onReplayIntro,
                onToggleBgm = onToggleBgm,
                onToggleSfx = onToggleSfx,
                onResetGame = onResetGame,
                onExportSaveText = onExportSaveText,
                onInspectSaveText = onInspectSaveText,
                onImportSaveText = onImportSaveText
            )
        }
    }
}

/**
 * 태블릿·대화면에서 HUD(사이드 레일·재화 바·하단 패널)를 화면 크기에 맞춰 키우는 래퍼.
 *
 * [scale] 이 1.0 이면(휴대폰) 아무 것도 바꾸지 않고, 1.0 보다 크면 이 서브트리의
 * 밀도를 함께 올려 dp·sp 가 모두 같은 비율로 커지게 한다 — 버튼·글자·터치 영역이
 * 구석에 작게 몰리지 않고 화면 비율에 맞게 자리잡는다.
 */
@Composable
private fun ScaledHud(scale: Float, content: @Composable androidx.compose.foundation.layout.BoxScope.() -> Unit) {
    if (scale <= 1.02f) {
        Box(modifier = Modifier.fillMaxSize(), content = content)
    } else {
        val density = LocalDensity.current
        CompositionLocalProvider(
            LocalDensity provides Density(density = density.density * scale, fontScale = density.fontScale)
        ) {
            Box(modifier = Modifier.fillMaxSize(), content = content)
        }
    }
}

/** 로비 최상단 1줄 요약 칩 — 아주 작고 반투명하게 */
@Composable
private fun LobbySummaryChip(label: String, color: Color) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(Color(0x99120E1C))
            .border(1.dp, color.copy(alpha = 0.55f), RoundedCornerShape(50))
            .padding(horizontal = 7.dp, vertical = 3.dp)
    ) {
        Text(label, color = color, fontSize = TcgType.LABEL.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}


/** 대표 캐릭터 좌우 전환 화살표 */
@Composable
private fun HeroCycleButton(label: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .width(30.dp)
            .height(30.dp)
            .clip(CircleShape)
            .background(Color(0xCC17131F))
            .border(1.dp, TcgColors.Violet.copy(alpha = 0.6f), CircleShape)
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Text(label, color = TcgColors.Violet, fontSize = TcgType.LABEL.sp, fontWeight = FontWeight.Bold)
    }
}
