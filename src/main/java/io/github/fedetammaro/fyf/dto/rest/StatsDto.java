package io.github.fedetammaro.fyf.dto.rest;

public record StatsDto(
        String username,
        int gamesPlayed,
        int victories,
        double winRatePercent,
        int correctAnswers,
        long totalPointsScored,
        double averagePointsPerGame,
        int bestGameScore,
        int questionsSeenCount,
        long totalQuestionsInBank,
        int totalTimesFooledOthers,
        int totalTimesBelievedLies,
        String mostFooledOpponent,
        int mostFooledOpponentCount,
        String mostBelievedLiar,
        int mostBelievedLiarCount,
        String lastPlayedAt
) {
}
