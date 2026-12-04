package org.mage.test.AI.basic;

import mage.constants.PhaseStep;
import mage.constants.Zone;
import org.junit.Test;
import org.mage.test.serverside.base.CardTestPlayerBaseWithAIHelps;

/**
 * An activation that pays a real resource (a card, a permanent, life) is chosen
 * only when what it buys is worth more than what it costs. Prognostic Sphinx
 * ("Discard a card: hexproof until end of turn. Tap it.") already tapped, with
 * nothing aimed at it: the first discard scored a card (5) for hexproof (4) and
 * beat a pass, which the passivity penalty (5) scores lower; every one after it
 * tied with the pass and the root's coin flip took it -- the CPU discarded its
 * whole hand. Paying a resource now carries the same penalty and loses ties.
 */
public class CostOnlyActionAITest extends CardTestPlayerBaseWithAIHelps {

    // No JUnit timeout: the framework's game code must run on the test thread.
    @Test
    public void aDiscardThatBuysNothingIsNeverPaid() {
        addCard(Zone.BATTLEFIELD, playerA, "Prognostic Sphinx");
        addCard(Zone.BATTLEFIELD, playerA, "Island", 1);
        // Nothing castable from two lands.
        addCard(Zone.HAND, playerA, "Concentrate", 1);
        addCard(Zone.HAND, playerA, "Time Walk", 1);
        addCard(Zone.HAND, playerA, "Wrath of God", 1);
        addCard(Zone.HAND, playerA, "Counterspell", 1);
        addCard(Zone.HAND, playerA, "Divination", 1);
        addCard(Zone.BATTLEFIELD, playerB, "Grizzly Bears");

        // The Sphinx attacks, so in the second main it is tapped already and the
        // activation's own tap costs nothing in the evaluator.
        playLand(3, PhaseStep.PRECOMBAT_MAIN, playerA, "Mountain"); // the turn-3 draw (the test library is lands)
        attack(3, playerA, "Prognostic Sphinx");
        aiPlayStep(3, PhaseStep.POSTCOMBAT_MAIN, playerA);

        setStopAt(3, PhaseStep.END_TURN);
        setStrictChooseMode(false); // the attack trigger's scry
        execute();

        assertTapped("Prognostic Sphinx", true);
        assertHandCount(playerA, 5);
        assertGraveyardCount(playerA, 0);
    }

    @Test
    public void aDiscardThatSavesTheSphinxIsPaid() {
        addCard(Zone.BATTLEFIELD, playerA, "Prognostic Sphinx");
        addCard(Zone.HAND, playerA, "Concentrate", 1);
        addCard(Zone.HAND, playerA, "Wrath of God", 1);
        addCard(Zone.BATTLEFIELD, playerB, "Swamp", 2);
        addCard(Zone.HAND, playerB, "Doom Blade", 1);

        // The opponent kills it at the first chance; the CPU answers with hexproof.
        castSpell(1, PhaseStep.PRECOMBAT_MAIN, playerB, "Doom Blade", "Prognostic Sphinx");
        aiPlayStep(1, PhaseStep.PRECOMBAT_MAIN, playerA);

        setStopAt(1, PhaseStep.END_TURN);
        setStrictChooseMode(true);
        execute();

        assertPermanentCount(playerA, "Prognostic Sphinx", 1);
        assertGraveyardCount(playerA, 1);
        assertGraveyardCount(playerB, "Doom Blade", 1);
    }
}
