package me.rexsystems.rexBattlePass.challenge;

import java.util.concurrent.CopyOnWriteArrayList;
import java.util.List;

/**
 * The challenges a player has for one daily, weekly or season period. {@code key} names the period, for example the
 * date it started, so a stale set is easy to spot.
 */
public final class ChallengeSet {

    private final String key;
    private final List<ActiveChallenge> challenges;

    public ChallengeSet(String key, List<ActiveChallenge> challenges) {
        this.key = key == null ? "" : key;
        this.challenges = new CopyOnWriteArrayList<>(challenges == null ? List.of() : challenges);
    }

    public static ChallengeSet empty() {
        return new ChallengeSet("", List.of());
    }

    public String key() {
        return key;
    }

    public List<ActiveChallenge> challenges() {
        return challenges;
    }

    public ActiveChallenge get(String id) {
        for (ActiveChallenge challenge : challenges) {
            if (challenge.id().equalsIgnoreCase(id)) {
                return challenge;
            }
        }
        return null;
    }

    public int completed() {
        int count = 0;
        for (ActiveChallenge challenge : challenges) {
            if (challenge.completed()) {
                count++;
            }
        }
        return count;
    }

    public int size() {
        return challenges.size();
    }
}
