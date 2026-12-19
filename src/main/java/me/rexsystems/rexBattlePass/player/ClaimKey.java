package me.rexsystems.rexBattlePass.player;

import me.rexsystems.rexBattlePass.season.Track;

/**
 * Text key for a claimed reward, like {@code 12:premium}.
 */
public final class ClaimKey {

    private ClaimKey() {
    }

    public static String of(int tier, Track track) {
        return tier + ":" + track.key();
    }
}
