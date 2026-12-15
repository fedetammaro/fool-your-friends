package io.github.fedetammaro.fyf.dto.rest;

import io.github.fedetammaro.fyf.dto.AnswerProgressDto;
import io.github.fedetammaro.fyf.dto.ChoicesReadyDto;
import io.github.fedetammaro.fyf.dto.GameEndDto;
import io.github.fedetammaro.fyf.dto.LobbyDto;
import io.github.fedetammaro.fyf.dto.RoundResultsDto;
import io.github.fedetammaro.fyf.dto.VoteProgressDto;
import io.github.fedetammaro.fyf.model.GameStatus;

/**
 * Snapshot of a game's state for someone watching without taking part (no
 * account, no {@code playerId}). Unlike {@link StateSnapshot} it never contains
 * anything specific to one player (no {@code yourAnswerText}, no
 * {@code isOwner}): every field here is the same data already sent on the game's
 * public WebSocket topic, so it is safe to show to anyone who knows the code.
 */
public record SpectatorSnapshotDto(
        String code,
        GameStatus status,
        int round,
        int totalRounds,
        int phase,
        Integer truthPoints,
        Integer liePoints,
        String questionText,
        LobbyDto lobby,
        AnswerProgressDto answerProgress,
        ChoicesReadyDto choices,
        VoteProgressDto voteProgress,
        RoundResultsDto lastResults,
        GameEndDto gameEnd
) {
}
