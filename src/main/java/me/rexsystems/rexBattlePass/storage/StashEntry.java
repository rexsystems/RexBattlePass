package me.rexsystems.rexBattlePass.storage;

/**
 * An item waiting in a player's reward stash, as Paper's item bytes.
 */
public record StashEntry(long id, byte[] item, long created) {
}
