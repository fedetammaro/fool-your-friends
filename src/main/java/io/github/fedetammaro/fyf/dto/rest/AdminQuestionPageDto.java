package io.github.fedetammaro.fyf.dto.rest;

import java.util.List;

/** One page of the admin question list ({@code page} starts from 0). */
public record AdminQuestionPageDto(List<AdminQuestionDto> items, int page, int totalPages, long totalItems) {
}
