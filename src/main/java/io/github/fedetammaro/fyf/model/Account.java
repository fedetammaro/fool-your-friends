package io.github.fedetammaro.fyf.model;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.JoinTable;
import jakarta.persistence.MapKeyColumn;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * Registered account. It carries two things that in the original bot lived on
 * {@code Player} (there persisted with the Telegram chat ID as a stable
 * identity; here the account takes over that role):
 * <p>
 * 1) {@code seenQuestions} — do not ask questions already seen again (see
 * {@code GameEngine}/{@code GameService}).
 * <p>
 * 2) cross-game statistics — {@code gamesPlayed}, {@code victories},
 * {@code correctAnswers}, {@code playersFooledCounts},
 * {@code liesBelievedCounts} are the direct counterparts of {@code games},
 * {@code victories}, {@code correctAnswers}, {@code playersFooled} and
 * {@code liesBelieved} in the original {@code Player.java}.
 * {@code totalPointsScored}, {@code bestGameScore} and {@code lastPlayedAt} are
 * new: the original bot did not have them.
 * <p>
 * The maps are keyed by the opponent's username instead of by entity (the
 * original used a {@code Map<Player, Integer>} with a self-referencing JPA
 * mapping): easier to map correctly, and sufficient because usernames are
 * unique.
 * <p>
 * The collections are EAGER: at this project's size (a handful of users, a few
 * hundred questions) this avoids having to mark every method that touches them
 * as {@code @Transactional} because of Hibernate's lazy loading, at the cost of
 * loading them in full on every account fetch — negligible at this scale.
 */
@Entity
@Table(name = "accounts")
public class Account {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 24)
    private String username;

    @Column(name = "password_hash", nullable = false)
    private String passwordHash;

    @Column(name = "auth_token", unique = true)
    private String authToken;

    @Column(name = "games_played", nullable = false)
    private int gamesPlayed = 0;

    @Column(nullable = false)
    private int victories = 0;

    @Column(name = "correct_answers", nullable = false)
    private int correctAnswers = 0;

    @Column(name = "total_points_scored", nullable = false)
    private long totalPointsScored = 0;

    @Column(name = "best_game_score", nullable = false)
    private int bestGameScore = 0;

    @Column(name = "last_played_at")
    private Instant lastPlayedAt;

    @ManyToMany(fetch = FetchType.EAGER)
    @JoinTable(
            name = "account_seen_questions",
            joinColumns = @JoinColumn(name = "account_id"),
            inverseJoinColumns = @JoinColumn(name = "question_id")
    )
    private Set<Question> seenQuestions = new HashSet<>();

    /** For each opponent (username), how many times I fooled them with a lie. */
    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "account_players_fooled", joinColumns = @JoinColumn(name = "account_id"))
    @MapKeyColumn(name = "opponent_username")
    @Column(name = "times_fooled")
    private Map<String, Integer> playersFooledCounts = new HashMap<>();

    /** For each opponent (username), how many times I believed one of their lies. */
    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "account_lies_believed", joinColumns = @JoinColumn(name = "account_id"))
    @MapKeyColumn(name = "opponent_username")
    @Column(name = "times_believed")
    private Map<String, Integer> liesBelievedCounts = new HashMap<>();

    protected Account() {
        // required by JPA
    }

    public Account(String username, String passwordHash) {
        this.username = username;
        this.passwordHash = passwordHash;
    }

    public void increaseGamesPlayed() {
        gamesPlayed++;
    }

    public void increaseVictories() {
        victories++;
    }

    public void increaseCorrectAnswers() {
        correctAnswers++;
    }

    public void addPoints(int points) {
        totalPointsScored += points;
    }

    public void recordGameScore(int finalScore) {
        if (finalScore > bestGameScore) {
            bestGameScore = finalScore;
        }
    }

    public void touchLastPlayed() {
        lastPlayedAt = Instant.now();
    }

    public void recordFooled(String opponentUsername) {
        playersFooledCounts.merge(opponentUsername, 1, Integer::sum);
    }

    public void recordBelieved(String opponentUsername) {
        liesBelievedCounts.merge(opponentUsername, 1, Integer::sum);
    }

    public Long getId() {
        return id;
    }

    public String getUsername() {
        return username;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public String getAuthToken() {
        return authToken;
    }

    public void setAuthToken(String authToken) {
        this.authToken = authToken;
    }

    public int getGamesPlayed() {
        return gamesPlayed;
    }

    public int getVictories() {
        return victories;
    }

    public int getCorrectAnswers() {
        return correctAnswers;
    }

    public long getTotalPointsScored() {
        return totalPointsScored;
    }

    public int getBestGameScore() {
        return bestGameScore;
    }

    public Instant getLastPlayedAt() {
        return lastPlayedAt;
    }

    public Set<Question> getSeenQuestions() {
        return seenQuestions;
    }

    public Map<String, Integer> getPlayersFooledCounts() {
        return playersFooledCounts;
    }

    public Map<String, Integer> getLiesBelievedCounts() {
        return liesBelievedCounts;
    }
}
