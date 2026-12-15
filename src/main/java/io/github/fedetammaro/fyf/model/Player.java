package io.github.fedetammaro.fyf.model;

import java.util.Objects;

/**
 * A participant in a game.
 * <p>
 * It stays an ephemeral object, valid only for a single game (the id is
 * generated on create/join, see GameService) — round statistics (points, who you
 * fooled, etc.) stay tied to the game and do not outlive it. {@code accountId},
 * when present, does link this participant to a logged-in {@link Account}:
 * {@code GameEngine}/{@code GameService} use it only to avoid asking them
 * questions already seen in earlier games, the same purpose as
 * {@code Player.seenQuestions} in the original Telegram bot (there the whole
 * Player, not just this field, was persisted with the Telegram chat ID as a
 * stable identity).
 * <p>
 * Unlike the original, equals/hashCode are explicitly defined on the id here: in
 * the Telegram bot Java identity was enough because the Player instances stayed
 * the same in memory for the whole session; here, where Player is also the key
 * of maps used by several components, it is safer not to rely on object
 * identity.
 */
public class Player {

    private final String id;
    private final String displayName;
    private final Long accountId;

    public Player(String id, String displayName, Long accountId) {
        this.id = id;
        this.displayName = displayName;
        this.accountId = accountId;
    }

    public String getId() {
        return id;
    }

    public String getDisplayName() {
        return displayName;
    }

    public Long getAccountId() {
        return accountId;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof Player player)) {
            return false;
        }
        return id.equals(player.id);
    }

    @Override
    public int hashCode() {
        return Objects.hash(id);
    }
}
