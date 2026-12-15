package io.github.fedetammaro.fyf.service;

import io.github.fedetammaro.fyf.dto.rest.CreateGameResponse;
import io.github.fedetammaro.fyf.dto.rest.JoinGameResponse;
import io.github.fedetammaro.fyf.model.Language;
import io.github.fedetammaro.fyf.model.Question;
import io.github.fedetammaro.fyf.repository.AccountRepository;
import io.github.fedetammaro.fyf.repository.QuestionRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

/**
 * A question deleted by the admin during a game stays in that game's deck: when
 * it comes up the round must start anyway (without marking it as "seen", since
 * it no longer exists), not block the game with an error.
 */
@SpringBootTest
class QuestionDeletedDuringGameTest {

    @Autowired
    private GameService gameService;
    @Autowired
    private AuthService authService;
    @Autowired
    private QuestionAdminService questionAdminService;
    @Autowired
    private QuestionRepository questionRepository;
    @Autowired
    private AccountRepository accountRepository;

    private final List<Question> deleted = new ArrayList<>();

    /**
     * The test really writes to the in-memory database shared by the whole
     * suite: it puts the deleted questions back and removes the accounts (with
     * their "already seen" questions), otherwise whatever runs next finds rows
     * that block its deletions.
     */
    @AfterEach
    void restoreDatabase() {
        accountRepository.findByUsernameIgnoreCase("cancella1").ifPresent(accountRepository::delete);
        accountRepository.findByUsernameIgnoreCase("cancella2").ifPresent(accountRepository::delete);
        deleted.forEach(q -> questionRepository.save(new Question(q.getText(), q.getCorrectAnswer(), q.getLanguage())));
    }

    @Test
    void nextRoundStartsEvenIfItsQuestionWasDeleted() {
        String owner = authService.register("cancella1", "password123").token();
        String guest = authService.register("cancella2", "password123").token();
        CreateGameResponse game = gameService.createGame(owner, Language.it);
        JoinGameResponse joined = gameService.joinGame(game.code(), guest);
        gameService.startGame(game.code(), game.playerId());

        // The admin deletes every question except the one of the current round: the next
        // round is bound to draw a deleted question.
        String current = gameService.getState(game.code(), game.playerId()).questionText();
        // The existing question of the first round is marked as seen: the check does not turn
        // tracking off.
        assertThat(accountRepository.findByUsernameIgnoreCase("cancella2").orElseThrow().getSeenQuestions())
                .extracting(Question::getText).containsExactly(current);
        for (Question q : questionRepository.findAll()) {
            if (!q.getText().equals(current)) {
                questionAdminService.delete(q.getId());
                deleted.add(q);
            }
        }
        gameService.skipWaiting(game.code(), game.playerId()); // closes the answers
        gameService.skipWaiting(game.code(), game.playerId()); // closes the votes

        assertThatCode(() -> gameService.nextRound(game.code(), game.playerId())).doesNotThrowAnyException();
        assertThat(gameService.getState(game.code(), joined.playerId()).round()).isEqualTo(2);
    }
}
