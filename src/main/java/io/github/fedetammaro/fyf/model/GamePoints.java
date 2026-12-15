package io.github.fedetammaro.fyf.model;

import java.util.Map;

/**
 * Structure of a game: 3 phases of 3 rounds, with the score growing at each
 * phase. Same values as the original Telegram bot.
 */
public final class GamePoints {

    public static final int ROUNDS_PER_PHASE = 3;
    public static final int TOTAL_PHASES = 3;
    public static final int TOTAL_ROUNDS = ROUNDS_PER_PHASE * TOTAL_PHASES;

    public static final Map<Integer, Integer> TRUTH_POINTS = Map.of(
            1, 500,
            2, 1000,
            3, 1500
    );

    public static final Map<Integer, Integer> LIE_POINTS = Map.of(
            1, 100,
            2, 250,
            3, 400
    );

    private GamePoints() {
    }
}
