package com.game.tcg.audio

import com.game.tcg.ui.LobbyDestination

/**
 * 오디오 지휘자(퍼사드) — 화면 상태와 행동을 받아 BGM 장면·SFX 를 결정한다.
 *
 * 순수 로직만 담당(실제 재생은 [AudioPlayer] 에 위임)하므로 JVM 단위 테스트 대상이다.
 * Compose 쪽에서는 `AudioManager.attach(player)` 로 붙여 쓴다.
 */
class AudioManager(
    private val player: AudioPlayer = NoopAudioPlayer(),
    private val prefs: AudioPrefs = InMemoryAudioPrefs()
) {

    private var settings: AudioSettings = prefs.load().sanitized()
    private var lastScene: AudioScene = AudioScene.NONE
    private var bgmPausedByLifecycle: Boolean = false
    /** 캐릭터 등장 영상 재생 중 — 영상이 끝날 때까지 BGM 을 멈춰 둔다 */
    private var bgmPausedByVideo: Boolean = false

    init {
        applySettingsToPlayer()
    }

    // ──────────────────────────────────────────────────────────────
    // 화면 상태 → BGM
    // ──────────────────────────────────────────────────────────────

    /** 화면 상태가 바뀔 때마다 호출 — 필요할 때만 트랙을 바꾼다 */
    fun updateScene(scene: AudioScene) {
        if (scene == lastScene) return
        lastScene = scene
        if (bgmPausedByLifecycle || bgmPausedByVideo) return  // 백그라운드·영상 재생 중에는 복귀 시 반영된다
        if (!settings.bgmEnabled) return
        player.playScene(scene)
    }

    /** 마지막 장면을 다시 적용 (음소거 해제 · 볼륨 변경 후 재시작) */
    fun refresh() {
        applySettingsToPlayer()
        if (!settings.bgmEnabled || bgmPausedByLifecycle || bgmPausedByVideo) return
        player.playScene(lastScene)
    }

    // ──────────────────────────────────────────────────────────────
    // 액션 → SFX
    // ──────────────────────────────────────────────────────────────

    fun playSfx(effect: SfxEffect) {
        if (!settings.sfxEnabled) return
        if (effect in SILENCED_EFFECTS) return
        player.playSfx(effect)
    }

    /** 전투 액션 */
    fun attack() = playSfx(SfxEffect.ATTACK)
    fun skill() = playSfx(SfxEffect.SKILL)
    fun hit() = playSfx(SfxEffect.HIT)

    /** 성장 액션 */
    fun upgrade() = playSfx(SfxEffect.UPGRADE)

    /** 전투 결과 */
    fun victory() = playSfx(SfxEffect.VICTORY)
    fun defeat() = playSfx(SfxEffect.DEFEAT)

    companion object {
        /**
         * 2026-12-03 v0.9.2 사용자 요청 — 메뉴·탭 클릭음과 카드팩 개봉·소환 효과음을 삭제했다.
         *
         * 호출부는 모두 걷어냈고, 남은 경로가 있어도 소리가 나지 않도록 여기서 한 번 더 막는다.
         * 전투(공격·피격·스킬), 강화 성공, 승리/패배 효과음과 BGM 은 그대로 유지한다.
         */
        val SILENCED_EFFECTS: Set<SfxEffect> =
            setOf(SfxEffect.CLICK, SfxEffect.PACK_OPEN, SfxEffect.SUMMON)
    }

    // ──────────────────────────────────────────────────────────────
    // 설정 (변경 → 저장 → 플레이어 반영)
    // ──────────────────────────────────────────────────────────────

    fun settings(): AudioSettings = settings

    fun toggleBgm(): AudioSettings = updateSettings(settings.copy(bgmEnabled = !settings.bgmEnabled))

    fun toggleSfx(): AudioSettings = updateSettings(settings.copy(sfxEnabled = !settings.sfxEnabled))

    fun setBgmVolume(volume: Float): AudioSettings =
        updateSettings(settings.copy(bgmVolume = volume.coerceIn(0f, 1f)))

    fun setSfxVolume(volume: Float): AudioSettings =
        updateSettings(settings.copy(sfxVolume = volume.coerceIn(0f, 1f)))

    private fun updateSettings(next: AudioSettings): AudioSettings {
        val wasBgmEnabled = settings.bgmEnabled
        settings = next.sanitized()
        prefs.save(settings)
        applySettingsToPlayer()
        // 음소거 → 해제 시 마지막 장면을 즉시 되살린다 (그러지 않으면 화면이 바뀔 때까지 무음)
        if (!wasBgmEnabled && settings.bgmEnabled) {
            refresh()
        }
        return settings
    }

    private fun applySettingsToPlayer() {
        player.setBgmEnabled(settings.bgmEnabled)
        player.setBgmVolume(settings.bgmVolume)
        player.setSfxEnabled(settings.sfxEnabled)
        player.setSfxVolume(settings.sfxVolume)
    }

    // ──────────────────────────────────────────────────────────────
    // 생명주기 (백그라운드 일시정지 · 복귀 재개)
    // ──────────────────────────────────────────────────────────────

    /** ON_PAUSE / ON_STOP — BGM 을 멈춘다 */
    fun onAppPause() {
        bgmPausedByLifecycle = true
        player.pauseBgm()
    }

    /** ON_RESUME — 멈췄던 BGM 을 이어 재생한다 */
    fun onAppResume() {
        bgmPausedByLifecycle = false
        if (!settings.bgmEnabled || bgmPausedByVideo) return
        player.resumeBgm()
        // 복귀해도 재생기가 확보되지 않았으면(이전 오류·해제) 장면을 다시 요청한다
        if (player.currentTrack() == null && lastScene != AudioScene.NONE) {
            player.playScene(lastScene)
        }
    }

    // ──────────────────────────────────────────────────────────────
    // 캐릭터 등장 영상 (카드팩 개봉 · 도감 다시 보기)
    // ──────────────────────────────────────────────────────────────

    /** 영상 재생 시작 — 영상 소리와 겹치지 않게 BGM 만 잠시 멈춘다(SFX 는 유지) */
    fun suspendBgmForVideo() {
        if (bgmPausedByVideo) return
        bgmPausedByVideo = true
        player.pauseBgm()
    }

    /** 영상 종료·건너뛰기·화면 이탈 — 멈췄던 BGM 을 같은 트랙에서 복구 */
    fun resumeBgmAfterVideo() {
        if (!bgmPausedByVideo) return
        bgmPausedByVideo = false
        if (!settings.bgmEnabled || bgmPausedByLifecycle) return
        player.resumeBgm()
        // 영상 재생 중 화면 장면이 바뀌었으면 그 장면의 트랙으로 맞춘다(아니면 멈춘 트랙 그대로)
        val sceneTrack = lastScene.track
        if (sceneTrack != null && player.currentTrack() != sceneTrack) {
            player.playScene(lastScene)
        }
    }

    /** 영상 때문에 BGM 이 멈춰 있는지 (테스트·디버그) */
    fun isBgmSuspendedByVideo(): Boolean = bgmPausedByVideo

    /** Activity 종료 — 리소스 해제 */
    fun release() {
        player.release()
    }
}

/**
 * 게임 화면 · 보스 여부 → [AudioScene] 결정 (퍼사드 위의 얇은 헬퍼).
 * ViewModel 의 상태에서 필요한 3개 불리언만 뽑아 넘긴다.
 */
object AudioSceneMapper {
    fun of(isIntroPlaying: Boolean, screen: LobbyDestination, isBossBattle: Boolean): AudioScene =
        AudioSceneResolver.resolve(
            isIntroPlaying = isIntroPlaying,
            isBattleScreen = screen == LobbyDestination.BATTLE,
            isBossBattle = isBossBattle
        )
}
