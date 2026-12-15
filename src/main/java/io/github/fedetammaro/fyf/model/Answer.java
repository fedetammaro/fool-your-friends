package io.github.fedetammaro.fyf.model;

import java.util.Objects;

/**
 * A candidate answer during a round: it can be the truth (a direct instance of
 * this class) or a lie made up by a player ({@link UserAnswer}). Not a JPA
 * entity: it only lives for the duration of the current round.
 */
public class Answer {

    protected final String text;

    public Answer(String text) {
        this.text = text;
    }

    public String getText() {
        return text;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof Answer answer)) {
            return false;
        }
        return text.equalsIgnoreCase(answer.text);
    }

    @Override
    public int hashCode() {
        return Objects.hash(text.toLowerCase());
    }
}
