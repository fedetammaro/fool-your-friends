package io.github.fedetammaro.fyf.dto.rest;

/** A stable code such as {@code GAME_NOT_FOUND}: each page shows its own text for it, in the reader's language. */
public record ErrorResponse(String code) {
}
