package me.rexsystems.rexBattlePass.season;

import me.rexsystems.rexBattlePass.reward.Reward;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class SeasonContentTest {

    @Test
    void bonusRewardsAfterLastTier() {
        Reward bonus = new Reward(List.of(), List.of("say hi"), BigDecimal.ZERO, List.of(), List.of(), null);
        SeasonContent content = new SeasonContent(XpCurve.linear(5, 100), Map.of(), 250, bonus);
        assertEquals(0, content.bonusEarned(499));
        assertEquals(0, content.bonusEarned(500));
        assertEquals(0, content.bonusEarned(749));
        assertEquals(1, content.bonusEarned(750));
        assertEquals(4, content.bonusEarned(1500));
    }

    @Test
    void bonusOffWithoutReward() {
        SeasonContent content = new SeasonContent(XpCurve.linear(5, 100), Map.of(), 250, Reward.NONE);
        assertEquals(0, content.bonusEarned(10_000));
    }
}
