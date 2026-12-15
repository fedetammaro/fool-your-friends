package io.github.fedetammaro.fyf.service;

import io.github.fedetammaro.fyf.dto.ChoicesReadyDto;
import io.github.fedetammaro.fyf.dto.GameEvent;
import io.github.fedetammaro.fyf.dto.LobbyDto;
import io.github.fedetammaro.fyf.dto.RoundResultsDto;
import io.github.fedetammaro.fyf.dto.rest.AnswerResponse;
import io.github.fedetammaro.fyf.dto.rest.ChoiceResponse;
import io.github.fedetammaro.fyf.dto.rest.CreateGameResponse;
import io.github.fedetammaro.fyf.dto.rest.JoinGameResponse;
import io.github.fedetammaro.fyf.dto.rest.SpectatorSnapshotDto;
import io.github.fedetammaro.fyf.dto.rest.StateSnapshot;
import io.github.fedetammaro.fyf.engine.GameEngine;
import io.github.fedetammaro.fyf.model.Account;
import io.github.fedetammaro.fyf.model.Answer;
import io.github.fedetammaro.fyf.model.AnswerType;
import io.github.fedetammaro.fyf.model.Game;
import io.github.fedetammaro.fyf.model.GamePoints;
import io.github.fedetammaro.fyf.model.GameStatus;
import io.github.fedetammaro.fyf.model.Language;
import io.github.fedetammaro.fyf.model.Player;
import io.github.fedetammaro.fyf.model.Question;
import io.github.fedetammaro.fyf.repository.AccountRepository;
import io.github.fedetammaro.fyf.repository.QuestionRepository;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;

import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

/**
 * Application entry point for every game action. Keeps the games in memory (one
 * {@link GameEngine} per game code) and turns each action into events broadcast
 * on the game's public WebSocket topic, besides returning to the caller a
 * synchronous response with their own personal outcome (e.g. "duplicate
 * answer").
 */
@Service
public class GameService {

    // Alphabet without characters that are ambiguous to read/type on a phone (no 0/O, 1/I).
    private static final String CODE_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final int CODE_LENGTH = 5;
    private static final Duration IDLE_TIMEOUT = Duration.ofHours(2);
    /** Same limit as the maxlength of the answer field in index.html. */
    private static final int MAX_ANSWER_LENGTH = 200;

    private final QuestionRepository questionRepository;
    private final AccountRepository accountRepository;
    private final AuthService authService;
    private final SimpMessagingTemplate messagingTemplate;
    private final Map<String, GameEngine> gamesByCode = new ConcurrentHashMap<>();
    private final SecureRandom random = new SecureRandom();

    public GameService(QuestionRepository questionRepository, AccountRepository accountRepository,
                        AuthService authService, SimpMessagingTemplate messagingTemplate) {
        this.questionRepository = questionRepository;
        this.accountRepository = accountRepository;
        this.authService = authService;
        this.messagingTemplate = messagingTemplate;
    }

    public CreateGameResponse createGame(String token, Language language) {
        Account account = authService.requireAccount(token);
        if (language == null) {
            throw new IllegalArgumentException("Scegli la lingua della partita");
        }
        if (!questionRepository.existsByLanguage(language)) {
            throw new IllegalStateException("Non ci sono domande in questa lingua: scegline un'altra");
        }
        removeIdleGames(Instant.now());
        Player owner = new Player(UUID.randomUUID().toString(), account.getUsername(), account.getId());
        String code = generateUniqueCode();
        Game game = new Game(code, owner, language);
        GameEngine engine = new GameEngine(game, questionRepository);
        engine.addPlayer(owner, seenQuestionIds(account));
        gamesByCode.put(code, engine);
        return new CreateGameResponse(code, owner.getId(), owner.getDisplayName());
    }

    public JoinGameResponse joinGame(String code, String token) {
        GameEngine engine = requireGame(code);
        Account account = authService.requireAccount(token);

        synchronized (engine) {
            if (engine.getStatus() != GameStatus.JOINING) {
                throw new IllegalStateException("La partita è già iniziata, non puoi più unirti");
            }
            // Same account from another tab/device: it takes its own seat back instead of
            // creating a duplicate with the same name.
            Player existing = engine.getPlayers().stream()
                    .filter(p -> account.getId().equals(p.getAccountId()))
                    .findFirst()
                    .orElse(null);
            if (existing != null) {
                return new JoinGameResponse(existing.getId(), existing.getDisplayName(), engine.toLobbyDto());
            }
            Player player = new Player(UUID.randomUUID().toString(), account.getUsername(), account.getId());
            LobbyDto lobby = engine.addPlayer(player, seenQuestionIds(account));
            broadcast(engine.getCode(), "LOBBY_UPDATE", lobby);
            return new JoinGameResponse(player.getId(), player.getDisplayName(), lobby);
        }
    }

    public void startGame(String code, String playerId) {
        GameEngine engine = requireGame(code);

        synchronized (engine) {
            Player player = requirePlayer(engine, playerId);
            if (!engine.isOwner(player)) {
                throw new IllegalStateException("Solo il creatore della partita può avviarla");
            }
            if (!engine.canStart()) {
                throw new IllegalStateException("Servono almeno 2 giocatori per iniziare");
            }
            Object event = engine.startNextRound();
            markCurrentQuestionSeen(engine);
            broadcast(engine.getCode(), "ROUND_STARTED", event);
        }
    }

    public void nextRound(String code, String playerId) {
        GameEngine engine = requireGame(code);

        synchronized (engine) {
            Player player = requirePlayer(engine, playerId);
            if (!engine.isOwner(player)) {
                throw new IllegalStateException("Solo il creatore della partita può avanzare al round successivo");
            }
            if (engine.getStatus() != GameStatus.RESULTS) {
                throw new IllegalStateException("Non sono ancora stati mostrati i risultati del round");
            }

            Object event = engine.startNextRound();

            if (engine.getStatus() == GameStatus.END) {
                persistGameEndStats(engine);
                broadcast(engine.getCode(), "GAME_END", event);
                gamesByCode.remove(engine.getCode());
            } else {
                markCurrentQuestionSeen(engine);
                broadcast(engine.getCode(), "ROUND_STARTED", event);
            }
        }
    }

    public AnswerResponse submitAnswer(String code, String playerId, String text) {
        GameEngine engine = requireGame(code);

        synchronized (engine) {
            Player player = requirePlayer(engine, playerId);
            if (engine.getStatus() != GameStatus.AWAIT_ANSWERS) {
                throw new IllegalStateException("Non è il momento di rispondere");
            }
            if (text == null || text.isBlank()) {
                throw new IllegalArgumentException("La risposta non può essere vuota");
            }
            if (text.length() > MAX_ANSWER_LENGTH) {
                throw new IllegalArgumentException("La risposta può avere al massimo " + MAX_ANSWER_LENGTH + " caratteri");
            }

            AnswerType type = engine.submitAnswer(player, text);
            String message = switch (type) {
                case NEW -> "Risposta registrata!";
                case EDIT -> "Risposta modificata!";
                case DUPLICATED -> "Qualcuno ha già risposto la stessa cosa: cambia risposta!";
                case CORRECT -> "Ehm... quella è la risposta corretta! Mettine un'altra e ricordatelo al momento del voto...";
            };

            if (type == AnswerType.NEW || type == AnswerType.EDIT) {
                broadcast(engine.getCode(), "ANSWER_PROGRESS", engine.answerProgress());

                if (engine.allPlayersAnswered()) {
                    closeAnswers(engine);
                }
            }

            return new AnswerResponse(type, message);
        }
    }

    public ChoiceResponse submitChoice(String code, String playerId, int index) {
        GameEngine engine = requireGame(code);

        synchronized (engine) {
            Player player = requirePlayer(engine, playerId);
            if (engine.getStatus() != GameStatus.AWAIT_CHOICES) {
                throw new IllegalStateException("Non è il momento di votare");
            }
            if (engine.isOwnAnswer(player, index)) {
                throw new IllegalStateException("Non puoi votare la tua stessa risposta!");
            }

            boolean updated = engine.submitChoice(player, index);
            broadcast(engine.getCode(), "VOTE_PROGRESS", engine.voteProgress());

            if (engine.allPlayersVoted()) {
                closeVotes(engine);
            }

            return new ChoiceResponse(updated);
        }
    }

    /**
     * The creator closes the current phase (answers or votes) with whoever has
     * already acted, so a player who disappeared (dead phone, closed page) does
     * not block the game. The original bot had no such thing: there, a missing
     * player blocked the round in the same way.
     * shortcut: it has to be repeated at every phase while the missing player
     * stays in the game; if that becomes frequent, add a way to remove a player.
     */
    public void skipWaiting(String code, String playerId) {
        GameEngine engine = requireGame(code);

        synchronized (engine) {
            Player player = requirePlayer(engine, playerId);
            if (!engine.isOwner(player)) {
                throw new IllegalStateException("Solo il creatore della partita può andare avanti senza aspettare");
            }
            switch (engine.getStatus()) {
                case AWAIT_ANSWERS -> closeAnswers(engine);
                case AWAIT_CHOICES -> closeVotes(engine);
                default -> throw new IllegalStateException("Non c'è nessuno da aspettare in questa fase");
            }
        }
    }

    private void closeAnswers(GameEngine engine) {
        ChoicesReadyDto choices = engine.prepareChoices();
        broadcast(engine.getCode(), "CHOICES_READY", choices);
    }

    private void closeVotes(GameEngine engine) {
        RoundResultsDto results = engine.computeRoundResults();
        persistRoundOutcomes(engine);
        broadcast(engine.getCode(), "ROUND_RESULTS", results);
    }

    public void cancelGame(String code, String playerId) {
        GameEngine engine = requireGame(code);

        synchronized (engine) {
            Player player = requirePlayer(engine, playerId);
            if (!engine.isOwner(player)) {
                throw new IllegalStateException("Solo il creatore della partita può annullarla");
            }
            gamesByCode.remove(engine.getCode());
        }

        broadcast(engine.getCode(), "GAME_CANCELLED", Map.of("message", "La partita è stata annullata dal creatore"));
    }

    public StateSnapshot getState(String code, String playerId) {
        GameEngine engine = requireGame(code);

        synchronized (engine) {
            Player player = requirePlayer(engine, playerId);
            Game game = engine.getGame();

            String questionText = game.getCurrentQuestion() != null ? game.getCurrentQuestion().getText() : null;

            String yourAnswer = null;
            Answer own = game.getAnswers().get(player);
            if (own != null) {
                yourAnswer = own.getText();
            }

            return new StateSnapshot(
                    engine.getCode(),
                    engine.getStatus(),
                    game.getRound(),
                    GamePoints.TOTAL_ROUNDS,
                    game.getPhase(),
                    questionText,
                    yourAnswer,
                    engine.getStatus() == GameStatus.AWAIT_ANSWERS ? engine.answerProgress() : null,
                    engine.getStatus() == GameStatus.AWAIT_CHOICES ? engine.currentChoicesDto() : null,
                    engine.getStatus() == GameStatus.AWAIT_CHOICES ? engine.voteProgress() : null,
                    engine.getStatus() == GameStatus.RESULTS ? engine.getLastRoundResults() : null,
                    engine.getStatus() == GameStatus.END ? engine.getLastGameEnd() : null,
                    engine.toLobbyDto(),
                    engine.isOwner(player)
            );
        }
    }

    /**
     * Public state for someone watching without taking part: no identity check,
     * knowing the game code is enough. It never exposes the text of the answers
     * during the round nor the answer-to-author mapping during the vote — same
     * care as {@link #getState}.
     */
    public SpectatorSnapshotDto getSpectatorSnapshot(String code) {
        GameEngine engine = requireGame(code);

        synchronized (engine) {
            Game game = engine.getGame();
            String questionText = game.getCurrentQuestion() != null ? game.getCurrentQuestion().getText() : null;

            return new SpectatorSnapshotDto(
                    engine.getCode(),
                    engine.getStatus(),
                    game.getRound(),
                    GamePoints.TOTAL_ROUNDS,
                    game.getPhase(),
                    questionText,
                    engine.toLobbyDto(),
                    engine.getStatus() == GameStatus.AWAIT_ANSWERS ? engine.answerProgress() : null,
                    engine.getStatus() == GameStatus.AWAIT_CHOICES ? engine.currentChoicesDto() : null,
                    engine.getStatus() == GameStatus.AWAIT_CHOICES ? engine.voteProgress() : null,
                    engine.getStatus() == GameStatus.RESULTS ? engine.getLastRoundResults() : null,
                    engine.getStatus() == GameStatus.END ? engine.getLastGameEnd() : null
            );
        }
    }

    /**
     * Updates, for the account linked to each player involved, the number of
     * correct answers / times they fooled someone or believed someone else's
     * lie, and the total points — the cross-game counterpart of
     * {@code player.increaseCorrectAnswers()},
     * {@code owner.increasePlayersFooled(player)} and
     * {@code player.increaseLiesBelieved(owner)} in the original bot.
     */
    private void persistRoundOutcomes(GameEngine engine) {
        for (GameEngine.RoundOutcome outcome : engine.getLastRoundOutcomes()) {
            if (outcome.guessedCorrectly()) {
                withAccount(outcome.voter(), account -> {
                    account.increaseCorrectAnswers();
                    account.addPoints(outcome.pointsAwarded());
                    accountRepository.save(account);
                });
            } else {
                String voterName = outcome.voter().getDisplayName();
                String liarName = outcome.liar().getDisplayName();
                withAccount(outcome.liar(), account -> {
                    account.addPoints(outcome.pointsAwarded());
                    account.recordFooled(voterName);
                    accountRepository.save(account);
                });
                withAccount(outcome.voter(), account -> {
                    account.recordBelieved(liarName);
                    accountRepository.save(account);
                });
            }
        }
    }

    /**
     * At the end of a game: games played, a victory for whoever has the highest
     * score (unlike the original, here a tie gives the victory to everyone tied
     * for first place, not only to the first one found going through the
     * standings) and best personal score ever.
     */
    private void persistGameEndStats(GameEngine engine) {
        Map<Player, Integer> ranking = engine.getGame().getGameRanking();
        int topScore = ranking.values().stream().mapToInt(Integer::intValue).max().orElse(0);

        for (Player player : engine.getPlayers()) {
            int finalScore = ranking.getOrDefault(player, 0);
            withAccount(player, account -> {
                account.increaseGamesPlayed();
                account.recordGameScore(finalScore);
                account.touchLastPlayed();
                if (finalScore == topScore) {
                    account.increaseVictories();
                }
                accountRepository.save(account);
            });
        }
    }

    private void withAccount(Player player, java.util.function.Consumer<Account> action) {
        if (player.getAccountId() == null) {
            return;
        }
        accountRepository.findById(player.getAccountId()).ifPresent(action);
    }

    /**
     * Marks the question of the round that just started as seen for the account
     * of every linked player — equivalent to the
     * {@code player.addSeenQuestion(question); playerRepository.update(player);}
     * done for each player in {@code GameController.startNewRound()} in the
     * original bot.
     */
    private void markCurrentQuestionSeen(GameEngine engine) {
        Question question = engine.getGame().getCurrentQuestion();
        // Deleted by the admin while the game was in progress: the game's deck still holds
        // it, so the round is played anyway, but there is nothing left to mark as seen.
        if (question == null || !questionRepository.existsById(question.getId())) {
            return;
        }
        for (Player player : engine.getPlayers()) {
            withAccount(player, account -> {
                account.getSeenQuestions().add(question);
                accountRepository.save(account);
            });
        }
    }

    /**
     * Games live only in memory and used to be removed only when they ended or
     * were cancelled: an abandoned game stayed until the next restart. Every
     * action keeps a game alive (see {@link #requireGame}).
     * shortcut: the cleanup only runs when someone creates a game; if memory
     * must be freed even without new games, switch to a {@code @Scheduled}
     * method.
     */
    void removeIdleGames(Instant now) {
        Instant cutoff = now.minus(IDLE_TIMEOUT);
        gamesByCode.values().removeIf(engine -> engine.getLastActivity().isBefore(cutoff));
    }

    private Set<Long> seenQuestionIds(Account account) {
        return account.getSeenQuestions().stream()
                .map(Question::getId)
                .collect(Collectors.toSet());
    }

    private String generateUniqueCode() {
        String code;
        do {
            StringBuilder sb = new StringBuilder(CODE_LENGTH);
            for (int i = 0; i < CODE_LENGTH; i++) {
                sb.append(CODE_ALPHABET.charAt(random.nextInt(CODE_ALPHABET.length())));
            }
            code = sb.toString();
        } while (gamesByCode.containsKey(code));
        return code;
    }

    private GameEngine requireGame(String code) {
        GameEngine engine = code == null ? null : gamesByCode.get(code.toUpperCase());
        if (engine == null) {
            throw new NoSuchElementException("Partita non trovata: " + code);
        }
        engine.touch();
        return engine;
    }

    private Player requirePlayer(GameEngine engine, String playerId) {
        return engine.getPlayers().stream()
                .filter(p -> p.getId().equals(playerId))
                .findFirst()
                .orElseThrow(() -> new NoSuchElementException("Giocatore non presente in questa partita"));
    }

    private void broadcast(String code, String type, Object payload) {
        messagingTemplate.convertAndSend("/topic/games/" + code, new GameEvent(type, payload));
    }
}
