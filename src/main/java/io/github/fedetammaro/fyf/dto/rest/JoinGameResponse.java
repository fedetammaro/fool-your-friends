package io.github.fedetammaro.fyf.dto.rest;

import io.github.fedetammaro.fyf.dto.LobbyDto;

public record JoinGameResponse(String playerId, String playerName, LobbyDto lobby) {
}
