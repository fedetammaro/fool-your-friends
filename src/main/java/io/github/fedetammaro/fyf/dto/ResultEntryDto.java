package io.github.fedetammaro.fyf.dto;

public record ResultEntryDto(
        String voterName,
        boolean guessedCorrectly,
        String deceivedByName,
        String chosenText,
        int pointsAwarded
) {
}
