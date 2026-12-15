package io.github.fedetammaro.fyf.dto.rest;

/** A question as the admin page sees it. */
public record AdminQuestionDto(long id, String text, String correctAnswer) {
}
