package io.github.fedetammaro.fyf.dto.rest;

import io.github.fedetammaro.fyf.model.Language;

/** A question as the admin page sees it. */
public record AdminQuestionDto(long id, String text, String correctAnswer, Language language) {
}
