package io.github.fedetammaro.fyf.dto;

/**
 * Envelope for every event sent on the public topic {@code /topic/games/{code}}.
 * The client switches on {@code type}. Types in use: LOBBY_UPDATE,
 * ROUND_STARTED, ANSWER_PROGRESS, CHOICES_READY, VOTE_PROGRESS, ROUND_RESULTS,
 * GAME_END, GAME_CANCELLED.
 */
public record GameEvent(String type, Object payload) {
}
