package io.github.fedetammaro.fyf.dto;

import java.util.Map;

/**
 * A player's personal statistics at the end of a game: who they fooled (and how
 * many times) and who they believed (and how many times). Keys = the other
 * player's display name.
 */
public record PersonalStatsDto(Map<String, Integer> fooledOthers, Map<String, Integer> fooledByOthers) {
}
