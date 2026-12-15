package io.github.fedetammaro.fyf.model;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/**
 * State of a game in progress. Not persisted: an FYF game is ephemeral as it was
 * in the original bot (it lives as long as the players are connected), so
 * everything here is in memory.
 */
public class Game {

    private final String code;
    private final Player owner;
    private final Language language;
    private int round;
    private int phase;
    private Question currentQuestion;

    private final Set<Player> players = new LinkedHashSet<>();
    /** Null key = the true answer to the current question. */
    private final Map<Player, Answer> answers = new LinkedHashMap<>();
    private final Map<Player, Answer> choices = new LinkedHashMap<>();
    private final Map<Player, Integer> gameRanking = new LinkedHashMap<>();
    private final Map<Player, Integer> correctAnswerCounts = new LinkedHashMap<>();
    private final Map<Player, Integer> playersFooledCounts = new LinkedHashMap<>();
    private final Map<Player, Integer> timesFooledCounts = new LinkedHashMap<>();

    public Game(String code, Player owner, Language language) {
        this.code = code;
        this.owner = owner;
        this.language = language;
    }

    public void addPlayer(Player player) {
        players.add(player);
        gameRanking.putIfAbsent(player, 0);
    }

    public void setCurrentQuestion(Question question) {
        this.currentQuestion = question;
        answers.put(null, new Answer(question.getCorrectAnswer().trim().toLowerCase(java.util.Locale.ITALIAN)));
    }

    public void addAnswer(UserAnswer userAnswer) {
        answers.put(userAnswer.getOwner(), userAnswer);
    }

    public void addChoice(Player player, Answer answer) {
        choices.put(player, answer);
    }

    public void increaseRound() {
        round++;
    }

    public void increasePhase() {
        phase++;
    }

    public void increasePlayerRanking(Player player, int points) {
        gameRanking.merge(player, points, Integer::sum);
    }

    public void increasePlayerCorrects(Player player) {
        correctAnswerCounts.merge(player, 1, Integer::sum);
    }

    public void increasePlayersFooled(Player player) {
        playersFooledCounts.merge(player, 1, Integer::sum);
    }

    public void increaseTimesFooled(Player player) {
        timesFooledCounts.merge(player, 1, Integer::sum);
    }

    public void clearRoundData() {
        answers.clear();
        choices.clear();
    }

    public String getCode() {
        return code;
    }

    public Player getOwner() {
        return owner;
    }

    public Language getLanguage() {
        return language;
    }

    public int getRound() {
        return round;
    }

    public int getPhase() {
        return phase;
    }

    public Question getCurrentQuestion() {
        return currentQuestion;
    }

    public Set<Player> getPlayers() {
        return players;
    }

    public Map<Player, Answer> getAnswers() {
        return answers;
    }

    public Map<Player, Answer> getChoices() {
        return choices;
    }

    public Map<Player, Integer> getGameRanking() {
        return gameRanking;
    }

    public Map<Player, Integer> getCorrectAnswerCounts() {
        return correctAnswerCounts;
    }

    public Map<Player, Integer> getPlayersFooledCounts() {
        return playersFooledCounts;
    }

    public Map<Player, Integer> getTimesFooledCounts() {
        return timesFooledCounts;
    }
}
