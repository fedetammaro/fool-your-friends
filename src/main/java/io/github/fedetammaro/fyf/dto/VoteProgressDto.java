package io.github.fedetammaro.fyf.dto;

import java.util.List;

public record VoteProgressDto(int voted, int total, List<String> votedNames) {
}
