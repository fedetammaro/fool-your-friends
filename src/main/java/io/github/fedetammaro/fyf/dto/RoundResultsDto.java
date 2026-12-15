package io.github.fedetammaro.fyf.dto;

import java.util.List;

public record RoundResultsDto(
        int round,
        String correctAnswer,
        List<ResultEntryDto> entries,
        List<PlayerScoreDto> standings
) {
}
