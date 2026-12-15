package io.github.fedetammaro.fyf.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.fedetammaro.fyf.dto.rest.CreateGameResponse;
import io.github.fedetammaro.fyf.dto.rest.JoinGameResponse;
import io.github.fedetammaro.fyf.model.Language;
import io.github.fedetammaro.fyf.model.Account;
import io.github.fedetammaro.fyf.model.AnswerType;
import io.github.fedetammaro.fyf.model.GameStatus;
import io.github.fedetammaro.fyf.model.Question;
import io.github.fedetammaro.fyf.repository.AccountRepository;
import io.github.fedetammaro.fyf.repository.QuestionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.messaging.simp.SimpMessagingTemplate;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Rules {@link GameService} adds on top of the engine: player identity, the
 * creator's permissions and what ends up in the public channels (WebSocket topic
 * and spectator endpoint).
 */
class GameServiceTest {

    private final ObjectMapper json = new ObjectMapper();
    private final SimpMessagingTemplate messaging = mock(SimpMessagingTemplate.class);
    private GameService service;

    @BeforeEach
    void setUp() {
        QuestionRepository questions = mock(QuestionRepository.class);
        when(questions.findByLanguage(Language.it)).thenReturn(IntStream.rangeClosed(1, 20)
                .mapToObj(i -> new Question("Domanda " + i + "?", "Verità " + i, Language.it))
                .collect(Collectors.toList()));
        when(questions.existsByLanguage(Language.it)).thenReturn(true);
        AuthService auth = mock(AuthService.class);
        Account alice = account(1L, "alice");
        Account bob = account(2L, "bob");
        Account carol = account(3L, "carol");
        when(auth.requireAccount("alice-token")).thenReturn(alice);
        when(auth.requireAccount("bob-token")).thenReturn(bob);
        when(auth.requireAccount("carol-token")).thenReturn(carol);
        service = new GameService(questions, mock(AccountRepository.class), auth, messaging);
    }

    private static Account account(Long id, String username) {
        Account account = mock(Account.class);
        when(account.getId()).thenReturn(id);
        when(account.getUsername()).thenReturn(username);
        when(account.getSeenQuestions()).thenReturn(new HashSet<>());
        return account;
    }

    @Test
    void publicChannelsNeverExposePlayerIds() throws Exception {
        CreateGameResponse alice = service.createGame("alice-token", Language.it);
        JoinGameResponse bob = service.joinGame(alice.code(), "bob-token");

        ArgumentCaptor<Object> broadcasts = ArgumentCaptor.forClass(Object.class);
        verify(messaging, atLeastOnce()).convertAndSend(anyString(), broadcasts.capture());

        List<String> publicPayloads = new ArrayList<>();
        for (Object event : broadcasts.getAllValues()) {
            publicPayloads.add(json.writeValueAsString(event));
        }
        publicPayloads.add(json.writeValueAsString(service.getSpectatorSnapshot(alice.code())));
        publicPayloads.add(json.writeValueAsString(bob.lobby()));

        // The playerId is the only proof of identity for answering, voting or reading your
        // own answer: whoever can read it can impersonate that player.
        assertThat(publicPayloads).allSatisfy(payload -> assertThat(payload)
                .doesNotContain(alice.playerId())
                .doesNotContain(bob.playerId()));
    }

    @Test
    void sameAccountJoiningTwiceGetsItsExistingSeat() {
        CreateGameResponse alice = service.createGame("alice-token", Language.it);
        JoinGameResponse bob = service.joinGame(alice.code(), "bob-token");

        // Second tab or second device: a duplicate broke the end of the game (duplicate
        // names as keys) and counted the statistics twice.
        JoinGameResponse bobAgain = service.joinGame(alice.code(), "bob-token");
        JoinGameResponse aliceAgain = service.joinGame(alice.code(), "alice-token");

        assertThat(bobAgain.playerId()).isEqualTo(bob.playerId());
        assertThat(aliceAgain.playerId()).isEqualTo(alice.playerId());
        assertThat(bobAgain.lobby().players()).hasSize(2);
    }

    @Test
    void onlyTheOwnerCanStartAdvanceOrCancel() {
        CreateGameResponse alice = service.createGame("alice-token", Language.it);
        JoinGameResponse bob = service.joinGame(alice.code(), "bob-token");

        assertThatThrownBy(() -> service.startGame(alice.code(), bob.playerId()))
                .isInstanceOf(IllegalStateException.class);
        service.startGame(alice.code(), alice.playerId());

        service.submitAnswer(alice.code(), alice.playerId(), "bugia alice");
        service.submitAnswer(alice.code(), bob.playerId(), "bugia bob");
        var choices = service.getSpectatorSnapshot(alice.code()).choices().options();
        int truth = choices.stream().filter(o -> o.text().startsWith("verità")).findFirst().orElseThrow().index();
        service.submitChoice(alice.code(), alice.playerId(), truth);
        service.submitChoice(alice.code(), bob.playerId(), truth);
        assertThat(service.getSpectatorSnapshot(alice.code()).status()).isEqualTo(GameStatus.RESULTS);

        assertThatThrownBy(() -> service.nextRound(alice.code(), bob.playerId()))
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> service.cancelGame(alice.code(), bob.playerId()))
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> service.startGame(alice.code(), "id-inventato"))
                .isInstanceOf(NoSuchElementException.class);

        service.cancelGame(alice.code(), alice.playerId());
        assertThatThrownBy(() -> service.getSpectatorSnapshot(alice.code()))
                .isInstanceOf(NoSuchElementException.class);
    }

    @Test
    void answersLongerThanTheInputLimitAreRejected() {
        CreateGameResponse alice = service.createGame("alice-token", Language.it);
        service.joinGame(alice.code(), "bob-token");
        service.startGame(alice.code(), alice.playerId());

        // The HTML maxlength="200" does not protect against direct calls to the API.
        assertThatThrownBy(() -> service.submitAnswer(alice.code(), alice.playerId(), "x".repeat(201)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(service.submitAnswer(alice.code(), alice.playerId(), "x".repeat(200)).type())
                .isEqualTo(AnswerType.NEW);
    }

    @Test
    void idleGamesAreRemovedFromMemory() {
        CreateGameResponse alice = service.createGame("alice-token", Language.it);

        service.removeIdleGames(Instant.now().plus(Duration.ofHours(1)));
        assertThat(service.getSpectatorSnapshot(alice.code())).isNotNull();

        service.removeIdleGames(Instant.now().plus(Duration.ofHours(3)));
        assertThatThrownBy(() -> service.getSpectatorSnapshot(alice.code()))
                .isInstanceOf(NoSuchElementException.class);
    }

    @Test
    void ownerCanCloseAPhaseWithoutWaitingForAMissingPlayer() {
        CreateGameResponse alice = service.createGame("alice-token", Language.it);
        JoinGameResponse bob = service.joinGame(alice.code(), "bob-token");
        service.joinGame(alice.code(), "carol-token"); // carol then disappears
        service.startGame(alice.code(), alice.playerId());

        service.submitAnswer(alice.code(), alice.playerId(), "bugia alice");
        service.submitAnswer(alice.code(), bob.playerId(), "bugia bob");
        assertThat(service.getSpectatorSnapshot(alice.code()).status()).isEqualTo(GameStatus.AWAIT_ANSWERS);

        assertThatThrownBy(() -> service.skipWaiting(alice.code(), bob.playerId()))
                .isInstanceOf(IllegalStateException.class);

        service.skipWaiting(alice.code(), alice.playerId());
        var choices = service.getSpectatorSnapshot(alice.code()).choices().options();
        assertThat(choices).hasSize(3); // truth + the two lies received

        int bobLie = choices.stream().filter(o -> o.text().equals("bugia bob")).findFirst().orElseThrow().index();
        service.submitChoice(alice.code(), alice.playerId(), bobLie);
        service.skipWaiting(alice.code(), alice.playerId());

        var snapshot = service.getSpectatorSnapshot(alice.code());
        assertThat(snapshot.status()).isEqualTo(GameStatus.RESULTS);
        assertThat(snapshot.lastResults().entries()).hasSize(1);

        assertThatThrownBy(() -> service.skipWaiting(alice.code(), alice.playerId()))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void theGameLanguageReachesEveryClient() {
        CreateGameResponse alice = service.createGame("alice-token", Language.it);
        JoinGameResponse bob = service.joinGame(alice.code(), "bob-token");

        assertThat(bob.lobby().language()).isEqualTo(Language.it);
        assertThat(service.getState(alice.code(), bob.playerId()).lobby().language()).isEqualTo(Language.it);
        assertThat(service.getSpectatorSnapshot(alice.code()).lobby().language()).isEqualTo(Language.it);
    }

    @Test
    void aGameNeedsALanguageThatHasQuestions() {
        assertThatThrownBy(() -> service.createGame("alice-token", Language.en))
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> service.createGame("alice-token", null))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void theRoundsPointsSurviveAReload() throws Exception {
        CreateGameResponse alice = service.createGame("alice-token", Language.it);
        service.joinGame(alice.code(), "bob-token");

        // In the lobby there is no round, so no points yet.
        assertThat(json.valueToTree(service.getState(alice.code(), alice.playerId())).path("truthPoints").isNull()).isTrue();

        service.startGame(alice.code(), alice.playerId());

        for (Object snapshot : List.of(service.getState(alice.code(), alice.playerId()),
                service.getSpectatorSnapshot(alice.code()))) {
            assertThat(json.valueToTree(snapshot).path("truthPoints").asInt()).isEqualTo(500);
            assertThat(json.valueToTree(snapshot).path("liePoints").asInt()).isEqualTo(100);
        }
    }
}
