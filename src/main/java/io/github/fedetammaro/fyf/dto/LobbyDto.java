package io.github.fedetammaro.fyf.dto;

import java.util.List;

/** Ends up on the public topic: names, never ids (usernames are already unique). */
public record LobbyDto(String code, List<PlayerDto> players, String ownerName) {
}
