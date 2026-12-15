package io.github.fedetammaro.fyf.dto;

public record RoundStartedDto(
        int round,
        int totalRounds,
        int phase,
        int truthPoints,
        int liePoints,
        String questionText,
        boolean newPhase
) {
}
