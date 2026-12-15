package io.github.fedetammaro.fyf.engine;

import io.github.fedetammaro.fyf.dto.ChoiceOptionDto;
import io.github.fedetammaro.fyf.dto.ChoicesReadyDto;
import io.github.fedetammaro.fyf.dto.GameEndDto;
import io.github.fedetammaro.fyf.dto.PlayerScoreDto;
import io.github.fedetammaro.fyf.dto.RoundResultsDto;
import io.github.fedetammaro.fyf.dto.RoundStartedDto;
import io.github.fedetammaro.fyf.model.Language;
import io.github.fedetammaro.fyf.model.AnswerType;
import io.github.fedetammaro.fyf.model.Game;
import io.github.fedetammaro.fyf.model.GameStatus;
import io.github.fedetammaro.fyf.model.Player;
import io.github.fedetammaro.fyf.model.Question;
import io.github.fedetammaro.fyf.repository.QuestionRepository;
import org.junit.jupiter.api.Test;

import java.lang.reflect.RecordComponent;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Rules of {@link GameEngine}: points per phase (same values as the original
 * bot), state transitions, answer validation and secrecy of the answer→author
 * mapping during the vote.
 */
class GameEngineTest {

    private final Player alice = new Player("a", "alice", 1L);
    private final Player bob = new Player("b", "bob", 2L);
    private final Player carol = new Player("c", "carol", 3L);

    private static List<Question> questions(int n) {
        return IntStream.rangeClosed(1, n)
                .mapToObj(i -> new Question("Domanda " + i + "?", "Verità " + i, Language.it))
                .collect(Collectors.toList());
    }

    private static GameEngine engine(List<Question> pool, Player... players) {
        QuestionRepository repo = mock(QuestionRepository.class);
        when(repo.findByLanguage(Language.it)).thenReturn(pool);
        GameEngine engine = new GameEngine(new Game("ABCDE", players[0], Language.it), repo);
        for (Player p : players) {
            engine.addPlayer(p, Set.of());
        }
        return engine;
    }

    private static int indexOf(ChoicesReadyDto choices, String text) {
        return choices.options().stream()
                .filter(o -> o.text().equals(text))
                .mapToInt(ChoiceOptionDto::index)
                .findFirst()
                .orElseThrow(() -> new AssertionError("option not found: " + text));
    }

    private static String truth(GameEngine engine) {
        return engine.getGame().getCurrentQuestion().getCorrectAnswer().toLowerCase();
    }

    /** Every player writes "bugia <name>", then votes according to votes (voter -> chosen text). */
    private static RoundResultsDto playRound(GameEngine engine, Map<Player, String> votes) {
        for (Player p : engine.getPlayers()) {
            assertThat(engine.submitAnswer(p, "bugia " + p.getDisplayName())).isEqualTo(AnswerType.NEW);
        }
        assertThat(engine.allPlayersAnswered()).isTrue();
        ChoicesReadyDto choices = engine.prepareChoices();
        votes.forEach((voter, text) -> engine.submitChoice(voter, indexOf(choices, text)));
        assertThat(engine.allPlayersVoted()).isTrue();
        return engine.computeRoundResults();
    }

    private static int score(List<PlayerScoreDto> standings, String name) {
        return standings.stream().filter(s -> s.name().equals(name)).mapToInt(PlayerScoreDto::score).findFirst().orElseThrow();
    }

    @Test
    void needsAtLeastTwoPlayersToStart() {
        assertThat(engine(questions(9), alice).canStart()).isFalse();
        assertThat(engine(questions(9), alice, bob).canStart()).isTrue();
    }

    @Test
    void roundsPhasesAndPointsFollowTheOriginalTable() {
        GameEngine engine = engine(questions(9), alice, bob);
        int[] expectedTruth = {500, 500, 500, 1000, 1000, 1000, 1500, 1500, 1500};
        int[] expectedLie = {100, 100, 100, 250, 250, 250, 400, 400, 400};

        for (int r = 1; r <= 9; r++) {
            RoundStartedDto started = (RoundStartedDto) engine.startNextRound();
            assertThat(engine.getStatus()).isEqualTo(GameStatus.AWAIT_ANSWERS);
            assertThat(started.round()).isEqualTo(r);
            assertThat(started.totalRounds()).isEqualTo(9);
            assertThat(started.phase()).isEqualTo((r - 1) / 3 + 1);
            assertThat(started.newPhase()).isEqualTo(r == 1 || r == 4 || r == 7);
            assertThat(started.truthPoints()).isEqualTo(expectedTruth[r - 1]);
            assertThat(started.liePoints()).isEqualTo(expectedLie[r - 1]);

            playRound(engine, Map.of(alice, truth(engine), bob, "bugia alice"));
            assertThat(engine.getStatus()).isEqualTo(GameStatus.RESULTS);
        }

        Object end = engine.startNextRound();
        assertThat(engine.getStatus()).isEqualTo(GameStatus.END);
        assertThat(end).isInstanceOf(GameEndDto.class);
    }

    @Test
    void scoringAwardsAndPersonalStatsOverAFullGame() {
        GameEngine engine = engine(questions(9), alice, bob, carol);
        // Every round: alice finds the truth, bob and carol fall for alice's lie.
        for (int r = 1; r <= 9; r++) {
            engine.startNextRound();
            RoundResultsDto results = playRound(engine, Map.of(
                    alice, truth(engine), bob, "bugia alice", carol, "bugia alice"));
            assertThat(results.entries()).hasSize(3);
            assertThat(results.entries()).filteredOn(e -> e.voterName().equals("bob"))
                    .singleElement()
                    .satisfies(e -> {
                        assertThat(e.guessedCorrectly()).isFalse();
                        assertThat(e.deceivedByName()).isEqualTo("alice");
                    });
        }
        GameEndDto end = (GameEndDto) engine.startNextRound();

        // per phase: truth + 2 lies -> 3 * (500+200) + 3 * (1000+500) + 3 * (1500+800)
        assertThat(score(end.finalStandings(), "alice")).isEqualTo(13_500);
        assertThat(score(end.finalStandings(), "bob")).isZero();
        assertThat(score(end.finalStandings(), "carol")).isZero();
        assertThat(end.finalStandings().get(0).name()).isEqualTo("alice");

        assertThat(end.bestDetective()).isEqualTo("alice");
        assertThat(end.bestLiar()).isEqualTo("alice");
        assertThat(end.mostGullible()).isIn("bob", "carol"); // tied: only one name is reported

        assertThat(end.personalStatsByPlayerId().get("a").fooledOthers()).isEqualTo(Map.of("bob", 9, "carol", 9));
        assertThat(end.personalStatsByPlayerId().get("a").fooledByOthers()).isEmpty();
        assertThat(end.personalStatsByPlayerId().get("b").fooledByOthers()).isEqualTo(Map.of("alice", 9));
    }

    @Test
    void lieAuthorGetsPointsForEachVoterFooled() {
        GameEngine engine = engine(questions(9), alice, bob, carol);
        engine.startNextRound();
        RoundResultsDto results = playRound(engine, Map.of(
                alice, "bugia bob", bob, "bugia carol", carol, "bugia bob"));
        assertThat(score(results.standings(), "bob")).isEqualTo(200);
        assertThat(score(results.standings(), "carol")).isEqualTo(100);
        assertThat(score(results.standings(), "alice")).isZero();
        assertThat(results.standings()).extracting(PlayerScoreDto::name).containsExactly("bob", "carol", "alice");
    }

    @Test
    void awardsDefaultToDashWhenNobodyQualifies() {
        GameEngine engine = engine(questions(9), alice, bob);
        for (int r = 1; r <= 9; r++) {
            engine.startNextRound();
            playRound(engine, Map.of(alice, truth(engine), bob, truth(engine)));
        }
        GameEndDto end = (GameEndDto) engine.startNextRound();
        assertThat(end.bestLiar()).isEqualTo("-");
        assertThat(end.mostGullible()).isEqualTo("-");
    }

    @Test
    void answerValidation() {
        GameEngine engine = engine(List.of(new Question("Capitale d'Italia?", "Roma", Language.it)), alice, bob);
        engine.startNextRound();

        assertThat(engine.submitAnswer(alice, "Milano")).isEqualTo(AnswerType.NEW);
        assertThat(engine.submitAnswer(alice, "Napoli")).isEqualTo(AnswerType.EDIT);
        assertThat(engine.submitAnswer(bob, "  NAPOLI ")).isEqualTo(AnswerType.DUPLICATED);
        assertThat(engine.submitAnswer(bob, " roma")).isEqualTo(AnswerType.CORRECT);
        assertThat(engine.allPlayersAnswered()).isFalse();

        // A rejected attempt must not wipe the valid answer already given.
        assertThat(engine.submitAnswer(alice, "Roma")).isEqualTo(AnswerType.CORRECT);
        assertThat(engine.submitAnswer(bob, "Torino")).isEqualTo(AnswerType.NEW);
        assertThat(engine.allPlayersAnswered()).isTrue();
        assertThat(engine.prepareChoices().options()).extracting(ChoiceOptionDto::text)
                .containsExactlyInAnyOrder("roma", "napoli", "torino");
    }

    @Test
    void votingRulesAndSecrecy() {
        GameEngine engine = engine(questions(9), alice, bob);
        engine.startNextRound();
        engine.submitAnswer(alice, "bugia alice");
        assertThat(engine.answerProgress().answeredNames()).containsExactly("alice");
        engine.submitAnswer(bob, "bugia bob");
        ChoicesReadyDto choices = engine.prepareChoices();
        assertThat(engine.getStatus()).isEqualTo(GameStatus.AWAIT_CHOICES);

        // The only per-option data sent to clients: index and text, never the author.
        assertThat(Arrays.stream(ChoiceOptionDto.class.getRecordComponents()).map(RecordComponent::getName))
                .containsExactly("index", "text");
        assertThat(choices.options()).extracting(ChoiceOptionDto::index).containsExactly(0, 1, 2);

        int own = indexOf(choices, "bugia alice");
        assertThat(engine.isOwnAnswer(alice, own)).isTrue();
        assertThat(engine.isOwnAnswer(bob, own)).isFalse();
        assertThat(engine.isOwnAnswer(alice, 99)).isFalse();
        assertThatThrownBy(() -> engine.submitChoice(alice, 3)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> engine.submitChoice(alice, -1)).isInstanceOf(IllegalArgumentException.class);

        // Reconnection rebuilds the same order without reshuffling.
        assertThat(engine.currentChoicesDto()).isEqualTo(choices);

        assertThat(engine.submitChoice(alice, indexOf(choices, "bugia bob"))).isFalse();
        assertThat(engine.submitChoice(alice, indexOf(choices, truth(engine)))).isTrue(); // vote changed
        assertThat(engine.allPlayersVoted()).isFalse();
        engine.submitChoice(bob, indexOf(choices, "bugia alice"));

        RoundResultsDto results = engine.computeRoundResults();
        assertThat(score(results.standings(), "alice")).isEqualTo(600); // changed vote counted once
    }

    @Test
    void seenQuestionsArePrunedAndPoolRefillsWhenExhausted() {
        List<Question> pool = new ArrayList<>();
        for (long id = 1; id <= 12; id++) {
            Question q = mock(Question.class);
            when(q.getId()).thenReturn(id);
            when(q.getText()).thenReturn("Domanda " + id);
            when(q.getCorrectAnswer()).thenReturn("verità " + id);
            pool.add(q);
        }
        QuestionRepository repo = mock(QuestionRepository.class);
        when(repo.findByLanguage(Language.it)).thenReturn(pool);
        GameEngine engine = new GameEngine(new Game("ABCDE", alice, Language.it), repo);
        engine.addPlayer(alice, Set.of(1L, 2L));
        engine.addPlayer(bob, Set.of(3L));

        List<Long> asked = new ArrayList<>();
        for (int r = 1; r <= 9; r++) {
            engine.startNextRound();
            asked.add(engine.getGame().getCurrentQuestion().getId());
            playRound(engine, Map.of(alice, truth(engine), bob, truth(engine)));
        }
        // 9 unseen questions (4..12) cover exactly the 9 rounds.
        assertThat(asked).doesNotContain(1L, 2L, 3L).doesNotHaveDuplicates();

        // With only 2 questions the pool is recycled instead of failing.
        GameEngine small = engine(questions(2), alice, bob);
        Set<String> texts = new HashSet<>();
        for (int r = 1; r <= 9; r++) {
            small.startNextRound();
            texts.add(small.getGame().getCurrentQuestion().getText());
            playRound(small, Map.of(alice, truth(small), bob, truth(small)));
        }
        assertThat(texts).hasSize(2);
        small.startNextRound();
        assertThat(small.getStatus()).isEqualTo(GameStatus.END);
    }

    @Test
    void onlyAsksQuestionsInTheGameLanguageEvenWhenRecycling() {
        QuestionRepository repo = mock(QuestionRepository.class);
        when(repo.findByLanguage(Language.it)).thenReturn(questions(20));
        when(repo.findByLanguage(Language.en)).thenReturn(List.of(
                new Question("First?", "one", Language.en), new Question("Second?", "two", Language.en)));
        GameEngine engine = new GameEngine(new Game("ABCDE", alice, Language.en), repo);
        engine.addPlayer(alice, Set.of());
        engine.addPlayer(bob, Set.of());

        Set<String> asked = new HashSet<>();
        for (int r = 1; r <= 9; r++) {
            asked.add(((RoundStartedDto) engine.startNextRound()).questionText());
            playRound(engine, Map.of(alice, truth(engine), bob, truth(engine)));
        }

        assertThat(asked).containsExactlyInAnyOrder("First?", "Second?");
        assertThat(engine.toLobbyDto().language()).isEqualTo(Language.en);
    }

    @Test
    void anEmptyBankRefusesTheRoundAndLeavesTheGameAsItWas() {
        List<Question> bank = new ArrayList<>(questions(1));
        GameEngine engine = engine(bank, alice, bob);
        bank.clear(); // the admin deletes everything; the game still holds the question it drew
        engine.startNextRound();
        playRound(engine, Map.of(alice, truth(engine), bob, "bugia alice"));
        RoundResultsDto results = engine.getLastRoundResults();

        assertThatThrownBy(engine::startNextRound).isInstanceOf(IllegalStateException.class);

        assertThat(engine.getStatus()).isEqualTo(GameStatus.RESULTS);
        assertThat(engine.getGame().getRound()).isEqualTo(1);
        assertThat(engine.getGame().getPhase()).isEqualTo(1);
        assertThat(engine.getLastRoundResults()).isEqualTo(results);
        assertThat(engine.getGame().getAnswers()).isNotEmpty();
    }
}
