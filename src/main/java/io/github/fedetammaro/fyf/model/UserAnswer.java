package io.github.fedetammaro.fyf.model;

/**
 * A lie written by a player during the answer phase.
 */
public class UserAnswer extends Answer {

    private final Player owner;

    public UserAnswer(Player owner, String text) {
        super(text);
        this.owner = owner;
    }

    public Player getOwner() {
        return owner;
    }
}
