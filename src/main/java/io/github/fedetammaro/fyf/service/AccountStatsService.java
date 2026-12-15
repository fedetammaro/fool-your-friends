package io.github.fedetammaro.fyf.service;

import io.github.fedetammaro.fyf.dto.rest.StatsDto;
import io.github.fedetammaro.fyf.model.Account;
import io.github.fedetammaro.fyf.repository.QuestionRepository;
import org.springframework.stereotype.Service;

import java.util.Map;

/**
 * Builds the DTO for the statistics page. The direct fields
 * ({@code gamesPlayed}, {@code victories}, {@code correctAnswers}, the two "top"
 * ones taken from the fooled/believed maps) are the counterparts of those the
 * original bot kept on {@code Player}. The rest — win rate, average points per
 * game, question bank coverage — is new, computed on the fly from data already
 * persisted (it can be derived, so there is no need to store it separately).
 */
@Service
public class AccountStatsService {

    private final AuthService authService;
    private final QuestionRepository questionRepository;

    public AccountStatsService(AuthService authService, QuestionRepository questionRepository) {
        this.authService = authService;
        this.questionRepository = questionRepository;
    }

    public StatsDto getStats(String token) {
        Account account = authService.requireAccount(token);

        int gamesPlayed = account.getGamesPlayed();
        double winRate = gamesPlayed == 0 ? 0.0 : (account.getVictories() * 100.0) / gamesPlayed;
        double avgPoints = gamesPlayed == 0 ? 0.0 : (double) account.getTotalPointsScored() / gamesPlayed;

        Map.Entry<String, Integer> topFooled = topEntry(account.getPlayersFooledCounts());
        Map.Entry<String, Integer> topBeliever = topEntry(account.getLiesBelievedCounts());

        int totalFooled = account.getPlayersFooledCounts().values().stream().mapToInt(Integer::intValue).sum();
        int totalBelieved = account.getLiesBelievedCounts().values().stream().mapToInt(Integer::intValue).sum();

        return new StatsDto(
                account.getUsername(),
                gamesPlayed,
                account.getVictories(),
                round(winRate),
                account.getCorrectAnswers(),
                account.getTotalPointsScored(),
                round(avgPoints),
                account.getBestGameScore(),
                account.getSeenQuestions().size(),
                questionRepository.count(),
                totalFooled,
                totalBelieved,
                topFooled != null ? topFooled.getKey() : null,
                topFooled != null ? topFooled.getValue() : 0,
                topBeliever != null ? topBeliever.getKey() : null,
                topBeliever != null ? topBeliever.getValue() : 0,
                account.getLastPlayedAt() != null ? account.getLastPlayedAt().toString() : null
        );
    }

    private Map.Entry<String, Integer> topEntry(Map<String, Integer> counts) {
        return counts.entrySet().stream()
                .max(Map.Entry.comparingByValue())
                .orElse(null);
    }

    private double round(double value) {
        return Math.round(value * 10.0) / 10.0;
    }
}
