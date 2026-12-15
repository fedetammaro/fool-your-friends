package io.github.fedetammaro.fyf.dto;

import java.util.List;

public record AnswerProgressDto(int answered, int total, List<String> answeredNames) {
}
