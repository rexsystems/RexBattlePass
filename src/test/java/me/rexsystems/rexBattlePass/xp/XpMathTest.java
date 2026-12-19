package me.rexsystems.rexBattlePass.xp;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class XpMathTest {

    @Test
    void fractionsCarryOver() {
        double[] carry = new double[1];
        long total = 0;
        for (int i = 0; i < 10; i++) {
            total += XpMath.scale(1, 1.5, carry);
        }
        assertEquals(15, total);
        assertEquals(0, XpMath.scale(0, 2, carry));
        assertEquals(200, XpMath.scale(100, 2, null));
    }

    @Test
    void catchUpOnlyWhenBehind() {
        assertEquals(1.5, XpMath.catchUp(10, 100, 0.5, 5, 1.5));
        assertEquals(1.0, XpMath.catchUp(46, 100, 0.5, 5, 1.5));
        assertEquals(1.0, XpMath.catchUp(0, 100, 0.5, 5, 1.0));
    }

    @Test
    void dailyCap() {
        assertEquals(50, XpMath.capped(50, 0, 0));
        assertEquals(20, XpMath.capped(50, 980, 1000));
        assertEquals(0, XpMath.capped(50, 1000, 1000));
    }

    @Test
    void activityInSteps() {
        long[] counter = new long[1];
        long xp = 0;
        for (int i = 0; i < 45; i++) {
            xp += XpMath.fromActivity(1, 20, 3, counter);
        }
        assertEquals(6, xp);
        assertEquals(5, counter[0]);
        assertEquals(30, XpMath.fromActivity(10, 1, 3, null));
    }
}
