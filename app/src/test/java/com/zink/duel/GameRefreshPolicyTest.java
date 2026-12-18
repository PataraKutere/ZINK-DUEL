package com.zink.duel;

import org.junit.Test;
import static org.junit.Assert.*;

public class GameRefreshPolicyTest {
    @Test public void givesGameplayPriorityWithoutPowerSaver() {
        assertFalse(GameRefreshPolicy.adaptivePowerBalance(false));
    }
    @Test public void respectsSystemPowerSaver() {
        assertTrue(GameRefreshPolicy.adaptivePowerBalance(true));
    }
}
