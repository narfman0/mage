package org.mage.test.AI.basic;

import mage.constants.PhaseStep;
import mage.constants.Zone;
import mage.player.ai.ComputerPlayer6;
import org.junit.Test;
import org.mage.test.serverside.base.CardTestPlayerBaseWithAIHelps;

/**
 * The root's search stops when it passes its node budget (or the think times out) and
 * keeps the best action scored so far. The pass was scored last, so on a big board the
 * first action was played unscored against it: the CPU paid Spellskite's {U/P} with 2
 * life to "retarget" its own untargeted Syr Konrad trigger at every priority, 27 life
 * to 3 (fullpod #104). The pass is now scored first. A small node budget stands in for
 * the big board here.
 */
public class SearchCutPassAITest extends CardTestPlayerBaseWithAIHelps {

    private void cutSearch(int maxNodes) {
        ((ComputerPlayer6) playerA.getRealPlayer()).setMaxNodes(maxNodes);
    }

    private void konradTriggerOnTheStack() {
        setLife(playerA, 40);
        setLife(playerB, 3);
        addCard(Zone.BATTLEFIELD, playerA, "Spellskite");
        // Whenever another creature dies, ... deals 1 damage to each opponent. No targets.
        addCard(Zone.BATTLEFIELD, playerA, "Syr Konrad, the Grim");
        addCard(Zone.BATTLEFIELD, playerA, "Grizzly Bears");
        addCard(Zone.BATTLEFIELD, playerB, "Mountain", 3);
        // 2 damage to each creature: the Bears die, Spellskite and Konrad live.
        addCard(Zone.HAND, playerB, "Fiery Cannonade", 1);

        castSpell(1, PhaseStep.PRECOMBAT_MAIN, playerB, "Fiery Cannonade");
        aiPlayStep(1, PhaseStep.PRECOMBAT_MAIN, playerA);
        setStopAt(1, PhaseStep.END_TURN);
        setStrictChooseMode(true);
    }

    // No JUnit timeout: the framework's game code must run on the test thread.
    @Test
    public void aCutSearchPassesRatherThanPayLifeForNothing() {
        cutSearch(8);
        konradTriggerOnTheStack();
        execute();

        assertGraveyardCount(playerA, "Grizzly Bears", 1);
        assertLife(playerA, 40);
        assertLife(playerB, 2);
    }

    @Test
    public void aSearchCutAtOnceStillPasses() {
        cutSearch(2);
        konradTriggerOnTheStack();
        execute();

        assertLife(playerA, 40);
        assertLife(playerB, 2);
    }

    @Test
    public void aFullSearchPassesToo() {
        konradTriggerOnTheStack();
        execute();

        assertLife(playerA, 40);
        assertLife(playerB, 2);
    }

    @Test
    public void spellskiteStillTakesABoltForTheBears() {
        addCard(Zone.BATTLEFIELD, playerA, "Spellskite");
        addCard(Zone.BATTLEFIELD, playerA, "Grizzly Bears");
        addCard(Zone.BATTLEFIELD, playerB, "Mountain", 1);
        addCard(Zone.HAND, playerB, "Lightning Bolt", 1);

        castSpell(1, PhaseStep.PRECOMBAT_MAIN, playerB, "Lightning Bolt", "Grizzly Bears");
        aiPlayStep(1, PhaseStep.PRECOMBAT_MAIN, playerA);
        setStopAt(1, PhaseStep.END_TURN);
        setStrictChooseMode(true);
        execute();

        assertPermanentCount(playerA, "Grizzly Bears", 1);
        assertPermanentCount(playerA, "Spellskite", 1);
        assertLife(playerA, 18);
    }
}
