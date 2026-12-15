package io.github.fedetammaro.fyf.dto.rest;

import io.github.fedetammaro.fyf.model.AnswerType;

public record AnswerResponse(AnswerType type, String message) {
}
