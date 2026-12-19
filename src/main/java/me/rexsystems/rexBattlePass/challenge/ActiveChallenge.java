package me.rexsystems.rexBattlePass.challenge;

/**
 * A challenge a player has right now, with their progress.
 */
public final class ActiveChallenge {

    private final String id;
    private long progress;
    private boolean completed;

    public ActiveChallenge(String id, long progress, boolean completed) {
        this.id = id;
        this.progress = Math.max(0L, progress);
        this.completed = completed;
    }

    public String id() {
        return id;
    }

    public long progress() {
        return progress;
    }

    public boolean completed() {
        return completed;
    }

    /**
     * Adds progress and says whether this call finished the challenge.
     */
    public boolean add(long amount, long goal) {
        if (completed || amount <= 0) {
            return false;
        }
        progress = Math.min(goal, progress + amount);
        if (progress >= goal) {
            completed = true;
            return true;
        }
        return false;
    }

    public void complete(long goal) {
        progress = Math.max(progress, goal);
        completed = true;
    }
}
