package org.mage.test.AI.basic;

import mage.constants.PhaseStep;
import mage.constants.Zone;
import mage.player.ai.ComputerPlayer6;
import org.junit.Test;
import org.mage.test.serverside.base.CardTestPlayerBaseWithAIHelps;

/**
 * The root scores the pass first (fullpod #104), and on a big board the pass's own
 * subtree can use the whole think: the CPU let an opponent destroy its untapped
 * Homeward Path while that opponent controlled its Avacyn, Angel of Hope, because the
 * activation in response was never scored (fullpod #139, every think timed out on 69
 * permanents). Every root action now gets a quick score (the stack resolved with
 * everyone passing) before any subtree is searched, and a search cut short plays an
 * action it never searched only when that quick score beats the quick score of every
 * action it did. A small node budget stands in for the big board here.
 */
public class ShallowFirstAITest extends CardTestPlayerBaseWithAIHelps {

    private void cutSearch(int maxNodes) {
        ((ComputerPlayer6) playerA.getRealPlayer()).setMaxNodes(maxNodes);
    }

    /** playerB takes playerA's Serra Angel (or not), then casts Stone Rain on playerA's land. */
    private void stoneRain(boolean stealTheAngel, String land) {
        // {T}: Add {C}. {T}: Each player gains control of all creatures they own.
        addCard(Zone.BATTLEFIELD, playerA, "Homeward Path");
        addCard(Zone.BATTLEFIELD, playerA, "Plains");
        addCard(Zone.BATTLEFIELD, playerA, "Serra Angel");
        addCard(Zone.BATTLEFIELD, playerB, "Volcanic Island", 8);
        addCard(Zone.HAND, playerB, "Mind Control", 1);
        addCard(Zone.HAND, playerB, "Stone Rain", 1);

        if (stealTheAngel) {
            castSpell(2, PhaseStep.PRECOMBAT_MAIN, playerB, "Mind Control", "Serra Angel");
        }
        castSpell(2, PhaseStep.POSTCOMBAT_MAIN, playerB, "Stone Rain", land);
        aiPlayStep(2, PhaseStep.POSTCOMBAT_MAIN, playerA);
        setStopAt(2, PhaseStep.END_TURN);
        setStrictChooseMode(false);
    }

    // No JUnit timeout: the framework's game code must run on the test thread.
    @Test
    public void aCutSearchTakesItsCreatureBackInResponse() {
        cutSearch(4);
        stoneRain(true, "Homeward Path");
        execute();

        assertGraveyardCount(playerB, "Stone Rain", 1);
        assertGraveyardCount(playerA, "Homeward Path", 1);
        assertPermanentCount(playerA, "Serra Angel", 1);
        assertPermanentCount(playerB, "Serra Angel", 0);
    }

    @Test
    public void aFullSearchTakesItBackToo() {
        stoneRain(true, "Homeward Path");
        execute();

        assertGraveyardCount(playerA, "Homeward Path", 1);
        assertPermanentCount(playerA, "Serra Angel", 1);
        assertPermanentCount(playerB, "Serra Angel", 0);
    }

    @Test
    public void aCutSearchWithNothingToTakeBackKeepsThePathUntapped() {
        cutSearch(4);
        stoneRain(false, "Plains");
        execute();

        assertGraveyardCount(playerA, "Plains", 1);
        assertPermanentCount(playerA, "Serra Angel", 1);
        assertTapped("Homeward Path", false);
    }

    @Test
    public void aFullSearchWithNothingToTakeBackKeepsThePathUntapped() {
        stoneRain(false, "Plains");
        execute();

        assertGraveyardCount(playerA, "Plains", 1);
        assertTapped("Homeward Path", false);
    }
}
