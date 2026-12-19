package me.rexsystems.rexBattlePass.season;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class XpCurveTest {

    @Test
    void linearTiers() {
        XpCurve curve = XpCurve.linear(10, 1000);
        assertEquals(0, curve.tierFor(0));
        assertEquals(0, curve.tierFor(999));
        assertEquals(1, curve.tierFor(1000));
        assertEquals(3, curve.tierFor(3500));
        assertEquals(10, curve.tierFor(1_000_000));
        assertEquals(500, curve.progressInTier(3500));
        assertEquals(1000, curve.nextTierCost(3500));
        assertEquals(10_000, curve.xpForTier(10));
        assertEquals(10_000, curve.xpForTier(99));
        assertEquals(0, curve.xpForTier(-1));
    }

    @Test
    void steppedTiersGrowAndStopAtMax() {
        XpCurve curve = XpCurve.stepped(5, 100, 50, 180);
        assertEquals(100, curve.costOf(1));
        assertEquals(150, curve.costOf(2));
        assertEquals(180, curve.costOf(3));
        assertEquals(180, curve.costOf(5));
        assertEquals(100 + 150 + 180 + 180 + 180, curve.xpForTier(5));
        assertEquals(2, curve.tierFor(250));
        assertEquals(1, curve.tierFor(249));
    }

    @Test
    void customRepeatsLastCost() {
        XpCurve curve = XpCurve.custom(4, List.of(10L, 20L));
        assertEquals(10, curve.costOf(1));
        assertEquals(20, curve.costOf(2));
        assertEquals(20, curve.costOf(4));
        assertEquals(70, curve.xpForTier(4));
    }

    @Test
    void maxTier() {
        XpCurve curve = XpCurve.linear(2, 10);
        assertFalse(curve.maxed(19));
        assertTrue(curve.maxed(20));
        assertEquals(0, curve.nextTierCost(25));
        assertEquals(5, curve.progressInTier(25));
    }

    @Test
    void costsNeverZero() {
        XpCurve curve = XpCurve.linear(3, 0);
        assertEquals(1, curve.costOf(1));
        assertEquals(3, curve.tierFor(3));
    }
}
