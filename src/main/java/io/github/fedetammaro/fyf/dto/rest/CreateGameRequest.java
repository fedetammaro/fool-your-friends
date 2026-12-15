package io.github.fedetammaro.fyf.dto.rest;

import io.github.fedetammaro.fyf.model.Language;

public record CreateGameRequest(String token, Language language) {
}
