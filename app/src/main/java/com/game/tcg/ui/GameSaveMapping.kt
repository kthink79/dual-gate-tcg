package com.game.tcg.ui

import com.game.tcg.audio.AudioScene
import com.game.tcg.audio.AudioSettings
import com.game.tcg.core.engine.AffinityRules
import com.game.tcg.core.engine.DiamondShopEngine
import com.game.tcg.core.engine.IntroStoryState
import com.game.tcg.core.engine.TemptationEngine
import com.game.tcg.core.model.CardCatalog
import com.game.tcg.core.model.DeckRules
import com.game.tcg.core.model.DemonLordRegistry
import com.game.tcg.core.model.EquipmentCatalog
import com.game.tcg.core.model.ReincarnatedCard
import com.game.tcg.core.model.ShardWallet
import com.game.tcg.core.model.StageCatalog
import com.game.tcg.core.model.TcgCard
import com.game.tcg.core.model.VisualState
import com.game.tcg.persistence.GameSave
import com.game.tcg.persistence.SavedCard
import com.game.tcg.persistence.SavedEquipment
import com.game.tcg.persistence.SavedPartyMember
import com.game.tcg.persistence.SavedReincarnation
import com.game.tcg.persistence.SavedTemptation

// ============================================================================
// 저장 모델 ↔ 화면 상태 변환
//
// TcgGameState(화면 상태) → GameSave(저장 모델) → 텍스트 → 앱 재실행 → TcgGameState 복원.
// 카드 이름·속성·스킬 같은 고정 정의는 도감(CardCatalog)에서 다시 만들고,
// 저장 파일에는 플레이어가 바꾼 수치(레벨·스탯·호감도·편성·재화)만 담는다.
// ============================================================================

/** 화면 상태에서 저장 모델을 만든다 (매 상태 변경 시 자동 저장에 쓰인다) */
fun TcgGameState.toGameSave(): GameSave = GameSave(
    gold = gold,
    gems = gems,
    holyWater = holyWater,
    junkCards = junkCards,
    packTickets = packTickets,
    shards = shards.byCard,
    playerExp = playerExp,
    storyStepIndex = storyStepIndex,
    storyReadLog = storyReadLog,
    eventAChoice = eventAChoice,
    eventAResult = eventAResult,
    eventBChoice = eventBChoice,
    eventBResult = eventBResult,
    lilyFamiliarity = lilyFamiliarity,
    defenseBonusPercent = defenseBonusPercent,
    intelBonusPercent = intelBonusPercent,
    chapter2PreludeOpened = chapter2PreludeOpened,
    temptation = SavedTemptation(
        gazeDurationSeconds = temptationState.gazeDurationSeconds,
        gazeZoomCount = temptationState.gazeZoomCount,
        gazeTemptationStacks = temptationState.gazeTemptationStacks,
        undercoverEncounterCount = temptationState.undercoverEncounterCount,
        undercoverFlirtCount = temptationState.undercoverFlirtCount,
        curseOfArchdemonStacks = temptationState.curseOfArchdemonStacks,
        stolenGold = temptationState.stolenGold
    ),
    partnerBond = partnerBond,
    partnerVisual = partnerVisual.name,
    dateLookUnlocked = dateLookUnlocked,
    dateLookUnlockedIds = dateLookUnlockedIds.sorted(),
    ultimateUnlocked = ultimateUnlocked,
    frontRowDefensePenaltyPercent = frontRowDefensePenaltyPercent,
    trustRiftChoice = trustRiftChoice,
    battleVictories = battleVictories,
    pairUltimateCount = pairUltimateCount,
    summonCount = summonCount,
    summonBuffPercent = summonBuffPercent,
    summonBuffBattles = summonBuffBattles,
    explorationCount = explorationCount,
    explorationLog = explorationLog,
    gateEnergy = gateEnergy,
    cards = ownedCards.map { it.toSavedCard() },
    party = party.map {
        SavedPartyMember(
            cardId = it.card.id,
            slotIndex = it.slotIndex,
            hp = it.hp,
            maxHp = it.maxHp,
            memoryAffinity = it.memoryAffinity
        )
    },
    reserveIds = battleReserve.map { it.id },
    reincarnations = reincarnationPool.map {
        SavedReincarnation(
            templateId = it.templateId,
            reincarnationCount = it.reincarnationCount,
            lostUpgradeLevel = it.lostUpgradeLevel,
            lostMemoryAffinity = it.lostMemoryAffinity,
            lostBondLevel = it.lostBondLevel,
            lostStarLevel = it.lostStarLevel,
            lostRelicCount = it.lostRelicCount,
            causeOfDeath = it.causeOfDeath,
            diedAtTurn = it.diedAtTurn
        )
    },
    equipment = equipment.map {
        SavedEquipment(uid = it.uid, itemId = it.id, equippedTo = it.equippedTo)
    },
    stageCleared = stageCleared.sorted(),
    selectedStage = selectedStage,
    defeatedDemonLords = DemonLordRegistry.ALL.filter { it.isDefeated }.map { it.id },
    vowedDemonLords = DemonLordRegistry.ALL.filter { it.isVowedCompanion }.map { it.id },
    lobbyHeroId = lobbyHeroId,
    lobbyVisual = lobbyVisual.name,
    lobbyOutfits = lobbyOutfits.mapValues { (_, visual) -> visual.name },
    growthCardId = growthCardId,
    summonCardId = summonCardId,
    selectedCardId = selectedCardId,
    selectedVisual = selectedVisual.name,
    introSeen = introStory.hasSeenIntro,
    introReplayCount = introStory.replayCount,
    // 2026-11-29 v0.8.0 — 즐겨찾기 · 주간 레이드 · 전투 배속
    favorites = favoriteCardIds.sorted(),
    raidClearedWeeks = raidClearedWeeks.sorted(),
    raidAttempts = raidAttempts,
    raidWins = raidWins,
    battleSpeedLabel = battleSpeed.label,
    bgmEnabled = audioSettings.bgmEnabled,
    sfxEnabled = audioSettings.sfxEnabled,
    bgmVolume = audioSettings.bgmVolume,
    sfxVolume = audioSettings.sfxVolume
)

private fun TcgCard.toSavedCard(): SavedCard = SavedCard(
    cardId = id,
    atk = atk,
    def = def,
    starLevel = starLevel,
    currentExp = currentExp,
    bondLevel = bondLevel,
    upgradeLevel = upgradeLevel,
    memoryAffinity = memoryAffinity,
    reincarnationCount = reincarnationCount,
    equippedRelicCount = equippedRelicCount,
    isMemoryReset = isMemoryReset,
    memoryFragments = memoryFragments,
    visual = currentVisual.name,
    battleCount = battleCount,
    lastBondDay = lastBondDay
)

/**
 * 저장 데이터를 화면 상태로 복원한다.
 *
 * - 도감에 없는 카드 번호·스테이지 번호·장비 id 는 조용히 건너뛴다(구버전·손상 대비).
 * - 보유 카드가 하나도 복원되지 않으면 `base`(신규 시작 상태)를 그대로 돌려준다.
 */
fun GameSave.restoreInto(base: TcgGameState): TcgGameState {
    /** 친밀도 단계보다 높은 비주얼은 잠금 단계로 내린다 (2026-11-16 개편) — 💎로 연 데이트 룩은 예외 */
    fun capVisual(visual: VisualState, bond: Int, cardId: Int? = null): VisualState {
        // 미니어처(SD)·💎 해금 데이트 룩은 친밀도와 무관하게 유지한다
        if (cardId != null &&
            DiamondShopEngine.isVisualUnlocked(cardId, visual, bond, dateLookUnlockedIds.toSet())
        ) return visual
        if (AffinityRules.isVisualUnlocked(visual, bond)) return visual
        return AffinityRules.visualFor(bond)
    }

    val restoredCards: List<TcgCard> = cards.mapNotNull { row ->
        val record = CardCatalog.find(row.cardId) ?: return@mapNotNull null
        record.toCard().copy(
            atk = row.atk.coerceAtLeast(1),
            def = row.def.coerceAtLeast(1),
            starLevel = row.starLevel.coerceIn(1, MAX_STAR_LEVEL),
            currentExp = row.currentExp.coerceAtLeast(0),
            bondLevel = row.bondLevel.coerceIn(0, 100),
            upgradeLevel = row.upgradeLevel.coerceAtLeast(0),
            memoryAffinity = row.memoryAffinity.coerceIn(0, 100),
            reincarnationCount = row.reincarnationCount.coerceAtLeast(0),
            equippedRelicCount = row.equippedRelicCount.coerceIn(0, MAX_EQUIPMENT_SLOTS),
            isMemoryReset = row.isMemoryReset,
            memoryFragments = row.memoryFragments.coerceIn(0, TcgCard.MEMORY_FRAGMENT_TARGET),
            currentVisual = capVisual(visualOf(row.visual), row.bondLevel.coerceIn(0, 100), row.cardId),
            battleCount = row.battleCount.coerceAtLeast(0),
            lastBondDay = row.lastBondDay
        )
    }.distinctBy { it.id }

    // 저장 파일에 유효한 보유 카드가 없으면 게임 시작 상태로 폴백한다.
    if (restoredCards.isEmpty()) return base

    val cardById = restoredCards.associateBy { it.id }

    /** 카드 번호의 복원된 친밀도 (3번은 partnerBond 와 카드 값 중 높은 쪽) */
    fun bondOfId(cardId: Int): Int {
        val fromCard = cardById[cardId]?.bondLevel ?: 0
        return if (cardId == 3) maxOf(partnerBond.coerceIn(0, 100), fromCard) else fromCard
    }

    val restoredParty: List<PartyMember> = party
        .filter { it.slotIndex in 0 until DeckRules.MAX_DECK_SIZE }
        .mapNotNull { row ->
            val card = cardById[row.cardId] ?: return@mapNotNull null
            val maxHp = row.maxHp.coerceAtLeast(1)
            PartyMember(
                card = card,
                slotIndex = row.slotIndex,
                isFrontRow = DeckRules.isFrontSlot(row.slotIndex),
                hp = row.hp.coerceIn(0, maxHp),
                maxHp = maxHp,
                memoryAffinity = row.memoryAffinity.coerceIn(0, 100)
            )
        }
        .distinctBy { it.slotIndex }
        .sortedBy { it.slotIndex }

    val restoredReincarnation: List<ReincarnatedCard> = reincarnations.mapNotNull { row ->
        val record = CardCatalog.find(row.templateId) ?: return@mapNotNull null
        ReincarnatedCard(
            templateId = record.id,
            name = record.fullName,
            element = record.element,
            baseCost = record.baseCost,
            baseAtk = record.atk,
            baseDef = record.def,
            skillText = record.skill,
            reincarnationCount = row.reincarnationCount.coerceAtLeast(1),
            lostUpgradeLevel = row.lostUpgradeLevel.coerceAtLeast(0),
            lostMemoryAffinity = row.lostMemoryAffinity.coerceAtLeast(0),
            lostBondLevel = row.lostBondLevel.coerceAtLeast(0),
            lostStarLevel = row.lostStarLevel.coerceAtLeast(1),
            lostRelicCount = row.lostRelicCount.coerceAtLeast(0),
            causeOfDeath = row.causeOfDeath.ifBlank { "전장에서 HP가 0이 되었다" },
            diedAtTurn = row.diedAtTurn.coerceAtLeast(0)
        )
    }.distinctBy { it.templateId }

    val restoredEquipment = equipment.mapNotNull { row ->
        val item = EquipmentCatalog.instantiate(row.itemId) ?: return@mapNotNull null
        item.copy(
            uid = row.uid.ifBlank { item.uid },
            equippedTo = row.equippedTo?.takeIf { it in cardById }
        )
    }.distinctBy { it.uid }

    val cleared = stageCleared.filter { StageCatalog.find(it) != null }.toSet()
    val stage = StageCatalog.find(selectedStage)?.number
        ?: cleared.maxOrNull()?.plus(1)?.coerceAtMost(StageCatalog.TOTAL_STAGES)
        ?: 1

    val restoredTemptation = temptation.toTemptationState()
    val penalty = TemptationEngine().calculateCombatPenalty(restoredTemptation)

    // 마왕 토벌 상태는 전역 레지스트리에 반영한다(도감·연성·서약 파트너 판정이 이 값을 본다).
    DemonLordRegistry.ALL.forEach { lord ->
        lord.isDefeated = defeatedDemonLords.contains(lord.id)
        lord.isVowedCompanion = vowedDemonLords.contains(lord.id)
    }

    val audio = AudioSettings(
        bgmEnabled = bgmEnabled,
        sfxEnabled = sfxEnabled,
        bgmVolume = bgmVolume,
        sfxVolume = sfxVolume
    ).sanitized()

    // ── 로비 대표 캐릭터 · 캐릭터별 복장 복원 ──
    //  2026-11-16: 저장된 대표 캐릭터가 없으면 첫 카드로 대체하고,
    //  그 **대표 캐릭터의 친밀도**로 복장 상한을 판정한다(예전엔 엉뚱한 번호로 계산해
    //  일상복·데이트복이 전투복으로 되돌아갈 수 있었다).
    val restoredHeroId = if (cardById.containsKey(lobbyHeroId)) lobbyHeroId else restoredCards.first().id
    val restoredOutfits: Map<Int, VisualState> = lobbyOutfits
        .mapNotNull { (cardId, visualName) ->
            if (!cardById.containsKey(cardId)) return@mapNotNull null
            cardId to capVisual(visualOf(visualName), bondOfId(cardId), cardId)
        }
        .toMap()
    val savedLobbyVisualName = lobbyOutfits[restoredHeroId] ?: lobbyVisual
    val restoredLobbyVisual = capVisual(visualOf(savedLobbyVisualName), bondOfId(restoredHeroId), restoredHeroId)

    return base.copy(
        gold = gold.coerceAtLeast(0),
        gems = gems.coerceAtLeast(0),
        holyWater = holyWater.coerceAtLeast(0),
        junkCards = junkCards.coerceAtLeast(0),
        packTickets = packTickets.coerceAtLeast(0),
        shards = ShardWallet(byCard = shards.filter { (cardId, amount) ->
            cardId > 0 && amount > 0
        }),
        playerExp = playerExp.coerceAtLeast(0),
        storyStepIndex = storyStepIndex.coerceIn(0, (StoryScript.STEPS.size - 1).coerceAtLeast(0)),
        storyReadLog = storyReadLog.ifEmpty { base.storyReadLog },
        eventAChoice = eventAChoice,
        eventAResult = eventAResult,
        eventBChoice = eventBChoice,
        eventBResult = eventBResult,
        lilyFamiliarity = lilyFamiliarity.coerceAtLeast(0),
        defenseBonusPercent = defenseBonusPercent.coerceAtLeast(0),
        intelBonusPercent = intelBonusPercent.coerceAtLeast(0),
        chapter2PreludeOpened = chapter2PreludeOpened,
        temptationState = restoredTemptation,
        combatPenalty = penalty,
        partnerBond = partnerBond.coerceIn(0, 100),
        partnerVisual = visualOf(partnerVisual),
        dateLookUnlocked = dateLookUnlocked,
        dateLookUnlockedIds = dateLookUnlockedIds.filter { cardById.containsKey(it) }.toSet(),
        ultimateUnlocked = ultimateUnlocked,
        frontRowDefensePenaltyPercent = frontRowDefensePenaltyPercent.coerceAtLeast(0),
        trustRiftChoice = trustRiftChoice,
        battleVictories = battleVictories.coerceAtLeast(0),
        pairUltimateCount = pairUltimateCount.coerceAtLeast(0),
        summonCount = summonCount.coerceAtLeast(0),
        summonBuffPercent = summonBuffPercent.coerceAtLeast(0),
        summonBuffBattles = summonBuffBattles.coerceAtLeast(0),
        explorationCount = explorationCount.coerceAtLeast(0),
        explorationLog = explorationLog.ifEmpty { base.explorationLog },
        gateEnergy = gateEnergy.coerceIn(0, base.gateEnergyMax),
        ownedCards = restoredCards,
        party = if (restoredParty.isNotEmpty()) restoredParty else base.party,
        battleReserve = reserveIds.mapNotNull { cardById[it] },
        reincarnationPool = restoredReincarnation,
        equipment = restoredEquipment,
        stageCleared = cleared,
        selectedStage = stage,
        activeStage = null,
        lobbyHeroId = restoredHeroId,
        lobbyVisual = restoredLobbyVisual,
        lobbyOutfits = restoredOutfits,
        growthCardId = if (cardById.containsKey(growthCardId)) growthCardId
        else restoredCards.first().id,
        summonCardId = if (cardById.containsKey(summonCardId)) summonCardId
        else restoredCards.first().id,
        selectedCardId = if (cardById.containsKey(selectedCardId)) selectedCardId
        else restoredCards.first().id,
        selectedVisual = capVisual(visualOf(selectedVisual), bondOfId(selectedCardId), selectedCardId),
        introStory = IntroStoryState(
            sceneIndex = 0,
            isPlaying = !introSeen,
            hasSeenIntro = introSeen,
            skipped = false,
            replayCount = introReplayCount.coerceAtLeast(0)
        ),
        // 2026-11-29 v0.8.0 — 즐겨찾기(보유 카드만) · 주간 레이드 · 전투 배속 복원
        // 즐겨찾기는 **미보유 캐릭터도** 허용한다(위시리스트) — 도감에 있는 번호만 남긴다
        favoriteCardIds = favorites.filter { CardCatalog.find(it) != null }.toSet(),
        raidClearedWeeks = raidClearedWeeks.filter { it > 0 }.distinct().sorted(),
        raidAttempts = raidAttempts.coerceAtLeast(0),
        raidWins = raidWins.coerceAtLeast(0),
        battleSpeed = BattleSpeed.ofLabel(battleSpeedLabel),
        isRaidBattle = false,
        isRaidResult = false,
        saveRecoveryNotice = null,
        audioSettings = audio,
        audioScene = AudioScene.LOBBY,
        currentScreen = LobbyDestination.LOBBY,
        statusMessage = "[불러오기] 이전 진행 상황을 복원했습니다. (보유 ${restoredCards.size}명 · ${cleared.size}/${StageCatalog.TOTAL_STAGES} 스테이지 · ${gold}G)"
    )
}

private fun SavedTemptation.toTemptationState() = com.game.tcg.core.model.TemptationState(
    gazeDurationSeconds = gazeDurationSeconds.coerceAtLeast(0L),
    gazeZoomCount = gazeZoomCount.coerceAtLeast(0),
    gazeTemptationStacks = gazeTemptationStacks.coerceIn(0, 5),
    undercoverEncounterCount = undercoverEncounterCount.coerceAtLeast(0),
    undercoverFlirtCount = undercoverFlirtCount.coerceAtLeast(0),
    curseOfArchdemonStacks = curseOfArchdemonStacks.coerceIn(0, 5),
    stolenGold = stolenGold.coerceAtLeast(0)
)

private fun visualOf(name: String): VisualState =
    runCatching { VisualState.valueOf(name) }.getOrDefault(VisualState.BATTLE)

/** 카드 성급 상한 (1성 ~ 5성 한계 돌파) */
private const val MAX_STAR_LEVEL = 5

/** 카드 1명당 장비 슬롯 수 (무기 · 방어구 · 장신구) */
private const val MAX_EQUIPMENT_SLOTS = 3
