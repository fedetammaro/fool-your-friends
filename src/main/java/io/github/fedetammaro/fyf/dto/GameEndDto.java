package io.github.fedetammaro.fyf.dto;

import java.util.List;
import java.util.Map;

public record GameEndDto(
        List<PlayerScoreDto> finalStandings,
        String bestDetective,
        String bestLiar,
        String mostGullible,
        Map<String, PersonalStatsDto> personalStatsByPlayerId
) {
}
