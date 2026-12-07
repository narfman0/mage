package org.mage.test.AI.basic;

import mage.constants.PhaseStep;
import mage.constants.Zone;
import org.junit.Test;
import org.mage.test.serverside.base.CardTestPlayerBaseWithAIHelps;

/**
 * A "pay X life" X is bought, not rolled. Toxic Deluge was a uniform draw over
 * 0..life, and the search scored the cast at whatever X its own simulation drew
 * -- so the CPU at 31 life paid 28 to kill a 6/6 (fullpod #105). Its hint pays
 * the highest toughness among its opponents' creatures it can afford, at most
 * half its life, and the same board gives the same X in the search and the cast.
 */
public class LifeXAITest extends CardTestPlayerBaseWithAIHelps {

    // No JUnit timeout: the framework's game code must run on the test thread.
    @Test
    public void paysWhatClearsTheBoardAndNoMore() {
        setLife(playerA, 31);
        addCard(Zone.HAND, playerA, "Toxic Deluge");
        addCard(Zone.BATTLEFIELD, playerA, "Swamp", 3);
        addCard(Zone.BATTLEFIELD, playerA, "Hill Giant"); // 3/3
        addCard(Zone.BATTLEFIELD, playerB, "Craw Wurm"); // 6/4
        addCard(Zone.BATTLEFIELD, playerB, "Grizzly Bears"); // 2/2
        addCard(Zone.BATTLEFIELD, playerB, "Serra Angel"); // 4/4
        addCard(Zone.BATTLEFIELD, playerB, "Krosan Tusker"); // 6/5

        aiPlayStep(1, PhaseStep.PRECOMBAT_MAIN, playerA);
        setStopAt(1, PhaseStep.END_TURN);
        setStrictChooseMode(true);
        execute();

        assertGraveyardCount(playerA, "Toxic Deluge", 1);
        assertPermanentCount(playerB, 0);
        assertLife(playerA, 31 - 5);
    }

    @Test
    public void neverPaysMoreThanHalfItsLife() {
        setLife(playerA, 8);
        addCard(Zone.HAND, playerA, "Toxic Deluge");
        addCard(Zone.BATTLEFIELD, playerA, "Swamp", 3);
        addCard(Zone.BATTLEFIELD, playerB, "Craw Wurm"); // 6/4
        addCard(Zone.BATTLEFIELD, playerB, "Grizzly Bears"); // 2/2
        addCard(Zone.BATTLEFIELD, playerB, "Serra Angel"); // 4/4
        addCard(Zone.BATTLEFIELD, playerB, "Krosan Tusker"); // 6/5

        aiPlayStep(1, PhaseStep.PRECOMBAT_MAIN, playerA);
        setStopAt(1, PhaseStep.END_TURN);
        setStrictChooseMode(true);
        execute();

        // X = 4 of 8: what it can afford clears all but the 6/5
        assertGraveyardCount(playerA, "Toxic Deluge", 1);
        assertPermanentCount(playerB, 1);
        assertPermanentCount(playerB, "Krosan Tusker", 1);
        assertLife(playerA, 4);
    }
}
