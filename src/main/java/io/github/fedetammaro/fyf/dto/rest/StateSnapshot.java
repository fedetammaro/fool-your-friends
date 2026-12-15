package io.github.fedetammaro.fyf.dto.rest;

import io.github.fedetammaro.fyf.dto.AnswerProgressDto;
import io.github.fedetammaro.fyf.dto.ChoicesReadyDto;
import io.github.fedetammaro.fyf.dto.GameEndDto;
import io.github.fedetammaro.fyf.dto.LobbyDto;
import io.github.fedetammaro.fyf.dto.RoundResultsDto;
import io.github.fedetammaro.fyf.dto.VoteProgressDto;
import io.github.fedetammaro.fyf.model.GameStatus;

/**
 * Full snapshot of a game's state for one player, used to resume the session
 * after a page refresh or a WebSocket disconnection (the client keeps code +
 * playerId in localStorage and calls GET /api/games/{code}/state to restart from
 * here before subscribing to the WebSocket topic again).
 * <p>
 * Fields that do not apply to the current phase are null: the client picks the
 * right screen by looking at {@code status} alone.
 */
public record StateSnapshot(
        String code,
        GameStatus status,
        int round,
        int totalRounds,
        int phase,
        Integer truthPoints,
        Integer liePoints,
        String questionText,
        String yourAnswerText,
        AnswerProgressDto answerProgress,
        ChoicesReadyDto choices,
        VoteProgressDto voteProgress,
        RoundResultsDto lastResults,
        GameEndDto gameEnd,
        LobbyDto lobby,
        boolean isOwner
) {
}
