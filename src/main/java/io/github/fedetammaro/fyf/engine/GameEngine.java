package io.github.fedetammaro.fyf.engine;

import io.github.fedetammaro.fyf.dto.AnswerProgressDto;
import io.github.fedetammaro.fyf.dto.ChoiceOptionDto;
import io.github.fedetammaro.fyf.dto.ChoicesReadyDto;
import io.github.fedetammaro.fyf.dto.GameEndDto;
import io.github.fedetammaro.fyf.dto.LobbyDto;
import io.github.fedetammaro.fyf.dto.PersonalStatsDto;
import io.github.fedetammaro.fyf.dto.PlayerDto;
import io.github.fedetammaro.fyf.dto.PlayerScoreDto;
import io.github.fedetammaro.fyf.dto.ResultEntryDto;
import io.github.fedetammaro.fyf.dto.RoundResultsDto;
import io.github.fedetammaro.fyf.dto.VoteProgressDto;
import io.github.fedetammaro.fyf.model.Answer;
import io.github.fedetammaro.fyf.model.AnswerType;
import io.github.fedetammaro.fyf.model.Game;
import io.github.fedetammaro.fyf.model.GamePoints;
import io.github.fedetammaro.fyf.model.GameStatus;
import io.github.fedetammaro.fyf.model.Player;
import io.github.fedetammaro.fyf.model.Question;
import io.github.fedetammaro.fyf.model.UserAnswer;
import io.github.fedetammaro.fyf.repository.QuestionRepository;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Game engine for a single FYF game. Adapted from the {@code GameController} of
 * the original Telegram bot: the round, scoring and statistics logic is the
 * same; only the way state is communicated to the outside changes (DTOs to
 * serialize as JSON, instead of a text {@code StringBuilder} for a Telegram
 * message).
 * <p>
 * Not a Spring bean: each game has its own instance, managed by
 * {@link io.github.fedetammaro.fyf.service.GameService}.
 */
public class GameEngine {

    private final Game game;
    private GameStatus status;
    private final QuestionRepository questionRepository;
    private final List<Question> questionsPool;

    private final Map<Player, Map<Player, Integer>> foolsByPlayer = new HashMap<>();
    private final Map<Player, Map<Player, Integer>> fooledByPlayer = new HashMap<>();

    /**
     * Mapping for the current round: index of the displayed choice -> real
     * author. It is NEVER exposed to clients (see {@link ChoiceOptionDto}): it
     * is only used on the server to validate votes and compute results.
     */
    private List<Player> currentChoiceOwners = List.of();
    private List<Answer> currentChoiceAnswers = List.of();

    private RoundResultsDto lastRoundResults;
    private GameEndDto lastGameEnd;

    /** Last action on this game: used to free the memory of abandoned games. */
    private volatile java.time.Instant lastActivity = java.time.Instant.now();

    public GameEngine(Game game, QuestionRepository questionRepository) {
        this.game = game;
        this.questionRepository = questionRepository;
        this.status = GameStatus.JOINING;
        this.questionsPool = new ArrayList<>(questionRepository.findByLanguage(game.getLanguage()));
        Collections.shuffle(questionsPool);
    }

    public Game getGame() {
        return game;
    }

    public void touch() {
        lastActivity = java.time.Instant.now();
    }

    public java.time.Instant getLastActivity() {
        return lastActivity;
    }

    public GameStatus getStatus() {
        return status;
    }

    public String getCode() {
        return game.getCode();
    }

    public boolean isOwner(Player player) {
        return game.getOwner().equals(player);
    }

    public Set<Player> getPlayers() {
        return game.getPlayers();
    }

    /**
     * Adds a player and removes from this game's local pool every question their
     * account (if logged in) has already seen in earlier games — same idea as
     * {@code questionsPool.removeAll(player.getSeenQuestions())} in the original
     * bot, but based on ids instead of JPA entities to stay framework-agnostic.
     */
    public LobbyDto addPlayer(Player player, Set<Long> seenQuestionIds) {
        game.addPlayer(player);
        foolsByPlayer.put(player, new HashMap<>());
        fooledByPlayer.put(player, new HashMap<>());
        if (seenQuestionIds != null && !seenQuestionIds.isEmpty()) {
            questionsPool.removeIf(q -> seenQuestionIds.contains(q.getId()));
        }
        return toLobbyDto();
    }

    public LobbyDto toLobbyDto() {
        List<PlayerDto> players = game.getPlayers().stream()
                .map(p -> new PlayerDto(p.getDisplayName()))
                .collect(Collectors.toList());
        return new LobbyDto(game.getCode(), players, game.getOwner().getDisplayName(), game.getLanguage());
    }

    public boolean canStart() {
        return status == GameStatus.JOINING && game.getPlayers().size() >= 2;
    }

    /**
     * Starts the game or moves on to the next round.
     * @return a {@link io.github.fedetammaro.fyf.dto.RoundStartedDto} if the
     *         game goes on, or a {@link GameEndDto} if the rounds are over. The
     *         caller tells the two cases apart by checking {@link #getStatus()}
     *         after the call.
     * @throws IllegalStateException if the bank no longer has any question in
     *         the game's language; the game stays as it was
     */
    public Object startNextRound() {
        boolean gameOver = game.getRound() >= GamePoints.TOTAL_ROUNDS;
        if (!gameOver) {
            refillPoolIfEmpty(); // may refuse the round: nothing has been changed yet
        }

        game.clearRoundData();
        currentChoiceOwners = List.of();
        currentChoiceAnswers = List.of();

        if (gameOver) {
            status = GameStatus.END;
            return buildGameEndDto();
        }

        game.increaseRound();
        boolean newPhase = false;

        if ((game.getRound() - 1) % GamePoints.ROUNDS_PER_PHASE == 0) {
            game.increasePhase();
            newPhase = true;
        }

        Question question = questionsPool.remove(questionsPool.size() - 1);
        game.setCurrentQuestion(question);
        status = GameStatus.AWAIT_ANSWERS;

        return new io.github.fedetammaro.fyf.dto.RoundStartedDto(
                game.getRound(),
                GamePoints.TOTAL_ROUNDS,
                game.getPhase(),
                GamePoints.TRUTH_POINTS.get(game.getPhase()),
                GamePoints.LIE_POINTS.get(game.getPhase()),
                question.getText(),
                newPhase
        );
    }

    private void refillPoolIfEmpty() {
        if (!questionsPool.isEmpty()) {
            return;
        }
        questionsPool.addAll(questionRepository.findByLanguage(game.getLanguage()));
        if (questionsPool.isEmpty()) {
            throw new IllegalStateException("Non ci sono domande nella lingua di questa partita");
        }
        Collections.shuffle(questionsPool);
    }

    /**
     * Records a player's answer (lie). Same validation as the original: new /
     * edited / duplicate of another lie / same as the truth.
     */
    public AnswerType submitAnswer(Player player, String text) {
        String cleaned = text.trim().toLowerCase(java.util.Locale.ITALIAN);
        Answer previous = game.getAnswers().remove(player);

        for (Map.Entry<Player, Answer> entry : game.getAnswers().entrySet()) {
            Answer existing = entry.getValue();
            if (existing.getText().equalsIgnoreCase(cleaned)) {
                // An invalid attempt (duplicate or same as the truth) must not cost the
                // player the valid answer they had already sent.
                if (previous != null) {
                    game.getAnswers().put(player, previous);
                }
                return entry.getKey() == null ? AnswerType.CORRECT : AnswerType.DUPLICATED;
            }
        }

        game.addAnswer(new UserAnswer(player, cleaned));
        return previous != null ? AnswerType.EDIT : AnswerType.NEW;
    }

    public boolean allPlayersAnswered() {
        // -1 because answers also contains the "null" entry with the correct answer
        return (game.getAnswers().size() - 1) == game.getPlayers().size();
    }

    /** Never includes the text of the answers: only who has already answered. */
    public AnswerProgressDto answerProgress() {
        List<String> answeredNames = game.getAnswers().keySet().stream()
                .filter(Objects::nonNull)
                .map(Player::getDisplayName)
                .collect(Collectors.toList());
        return new AnswerProgressDto(answeredNames.size(), game.getPlayers().size(), answeredNames);
    }

    /**
     * Closes the answer phase and shuffles the answers (truth + lies) for the
     * vote. The index -> real author mapping stays on the server only.
     */
    public ChoicesReadyDto prepareChoices() {
        status = GameStatus.AWAIT_CHOICES;

        List<Player> owners = new ArrayList<>(game.getAnswers().keySet());
        Collections.shuffle(owners);

        List<Answer> shuffledAnswers = owners.stream()
                .map(owner -> game.getAnswers().get(owner))
                .collect(Collectors.toList());

        currentChoiceOwners = owners;
        currentChoiceAnswers = shuffledAnswers;

        return currentChoicesDto();
    }

    /** Rebuilds the DTO of the current choices without reshuffling (for reconnection). */
    public ChoicesReadyDto currentChoicesDto() {
        List<ChoiceOptionDto> options = new ArrayList<>();
        for (int i = 0; i < currentChoiceAnswers.size(); i++) {
            options.add(new ChoiceOptionDto(i, currentChoiceAnswers.get(i).getText()));
        }
        return new ChoicesReadyDto(options);
    }

    public boolean isOwnAnswer(Player voter, int index) {
        if (index < 0 || index >= currentChoiceOwners.size()) {
            return false;
        }
        Player owner = currentChoiceOwners.get(index);
        return voter.equals(owner);
    }

    public boolean submitChoice(Player voter, int index) {
        if (index < 0 || index >= currentChoiceAnswers.size()) {
            throw new IllegalArgumentException("Indice di scelta non valido");
        }
        boolean updated = game.getChoices().containsKey(voter);
        game.addChoice(voter, currentChoiceAnswers.get(index));
        return updated;
    }

    public boolean allPlayersVoted() {
        return game.getChoices().size() == game.getPlayers().size();
    }

    public VoteProgressDto voteProgress() {
        List<String> votedNames = game.getChoices().keySet().stream()
                .map(Player::getDisplayName)
                .collect(Collectors.toList());
        return new VoteProgressDto(game.getChoices().size(), game.getPlayers().size(), votedNames);
    }

    /**
     * Outcome of a single vote, with the real {@link Player}s instead of just
     * the names (which go into the DTO for the broadcast). Internal use: it lets
     * {@code GameService} update the statistics of the right account without
     * having to match names again.
     */
    public record RoundOutcome(Player voter, boolean guessedCorrectly, Player liar, int pointsAwarded) {
    }

    private List<RoundOutcome> lastRoundOutcomes = List.of();

    /**
     * Computes the round results: whoever guessed the truth earns points,
     * whoever fell for a lie gives points to its author.
     */
    public RoundResultsDto computeRoundResults() {
        status = GameStatus.RESULTS;

        List<ResultEntryDto> entries = new ArrayList<>();
        List<RoundOutcome> outcomes = new ArrayList<>();
        String correctAnswerText = game.getAnswers().get(null).getText();

        for (Map.Entry<Player, Answer> entry : game.getChoices().entrySet()) {
            Player voter = entry.getKey();
            Answer chosen = entry.getValue();

            if (!(chosen instanceof UserAnswer userAnswer)) {
                int points = GamePoints.TRUTH_POINTS.get(game.getPhase());
                game.increasePlayerRanking(voter, points);
                game.increasePlayerCorrects(voter);
                entries.add(new ResultEntryDto(voter.getDisplayName(), true, null, chosen.getText(), points));
                outcomes.add(new RoundOutcome(voter, true, null, points));
            } else {
                Player liar = userAnswer.getOwner();
                int points = GamePoints.LIE_POINTS.get(game.getPhase());
                game.increasePlayerRanking(liar, points);
                game.increasePlayersFooled(liar);
                game.increaseTimesFooled(voter);

                foolsByPlayer.get(liar).merge(voter, 1, Integer::sum);
                fooledByPlayer.get(voter).merge(liar, 1, Integer::sum);

                entries.add(new ResultEntryDto(voter.getDisplayName(), false, liar.getDisplayName(), chosen.getText(), points));
                outcomes.add(new RoundOutcome(voter, false, liar, points));
            }
        }

        RoundResultsDto dto = new RoundResultsDto(game.getRound(), correctAnswerText, entries, standings());
        this.lastRoundResults = dto;
        this.lastRoundOutcomes = outcomes;
        return dto;
    }

    /** Outcomes of the last computed round, with the real Players (see {@link RoundOutcome}). */
    public List<RoundOutcome> getLastRoundOutcomes() {
        return lastRoundOutcomes;
    }

    public RoundResultsDto getLastRoundResults() {
        return lastRoundResults;
    }

    public GameEndDto getLastGameEnd() {
        return lastGameEnd;
    }

    private List<PlayerScoreDto> standings() {
        return game.getGameRanking().entrySet().stream()
                .sorted((a, b) -> b.getValue() - a.getValue())
                .map(e -> new PlayerScoreDto(e.getKey().getDisplayName(), e.getValue()))
                .collect(Collectors.toList());
    }

    private GameEndDto buildGameEndDto() {
        List<PlayerScoreDto> finalStandings = standings();

        String bestDetective = topPlayerName(game.getCorrectAnswerCounts());
        String bestLiar = topPlayerName(game.getPlayersFooledCounts());
        String mostGullible = topPlayerName(game.getTimesFooledCounts());

        Map<String, PersonalStatsDto> statsByPlayer = new HashMap<>();
        for (Player p : game.getPlayers()) {
            statsByPlayer.put(p.getId(), personalStats(p));
        }

        GameEndDto dto = new GameEndDto(finalStandings, bestDetective, bestLiar, mostGullible, statsByPlayer);
        this.lastGameEnd = dto;
        return dto;
    }

    private String topPlayerName(Map<Player, Integer> counts) {
        return counts.entrySet().stream()
                .max(Map.Entry.comparingByValue())
                .map(e -> e.getKey().getDisplayName())
                .orElse("-");
    }

    private PersonalStatsDto personalStats(Player player) {
        Map<String, Integer> fooled = foolsByPlayer.getOrDefault(player, Map.of()).entrySet().stream()
                .collect(Collectors.toMap(e -> e.getKey().getDisplayName(), Map.Entry::getValue));
        Map<String, Integer> fooledBy = fooledByPlayer.getOrDefault(player, Map.of()).entrySet().stream()
                .collect(Collectors.toMap(e -> e.getKey().getDisplayName(), Map.Entry::getValue));
        return new PersonalStatsDto(fooled, fooledBy);
    }
}
