package io.github.fedetammaro.fyf.dto;

/**
 * A voting option shown to every player. It deliberately contains only index and
 * text: the mapping to the real author stays on the server (see
 * {@link io.github.fedetammaro.fyf.engine.GameEngine}) and is never serialized
 * to the client, not even for the author.
 */
public record ChoiceOptionDto(int index, String text) {
}
