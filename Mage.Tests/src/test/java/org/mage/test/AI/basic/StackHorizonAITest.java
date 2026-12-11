package org.mage.test.AI.basic;

import mage.constants.PhaseStep;
import mage.constants.Zone;
import org.junit.Test;
import org.mage.test.serverside.base.CardTestPlayerBaseWithAIHelps;

/**
 * The search spends a ply per stack object it resolves, and a leaf used to be scored
 * with whatever was still on the stack unresolved. Putting something on the stack then
 * buried what lay under it past the horizon: Nezahal, Primal Tide ("Discard three
 * cards: exile Nezahal, return it at the next end step") was activated in response to
 * an opponent's creature spell with nothing aimed at it, because the activation's own
 * Waste Not triggers took the plies and the creature spell was never seen resolving --
 * and again, to bury its own first activation (fullpod #107). A leaf now resolves the
 * rest of the stack with everyone passing before it is scored.
 */
public class StackHorizonAITest extends CardTestPlayerBaseWithAIHelps {

    private void nezahalAndAFullHand() {
        addCard(Zone.BATTLEFIELD, playerA, "Nezahal, Primal Tide");
        // Nothing castable: playerA has no lands. Creatures and spells, as in the report.
        addCard(Zone.HAND, playerA, "Craw Wurm", 2);
        addCard(Zone.HAND, playerA, "Hill Giant", 1);
        addCard(Zone.HAND, playerA, "Divination", 2);
        addCard(Zone.HAND, playerA, "Wrath of God", 1);
        // Whenever an opponent discards a creature card, a 2/2 Zombie; a noncreature,
        // nonland card, a card.
        addCard(Zone.BATTLEFIELD, playerB, "Waste Not");
        addCard(Zone.BATTLEFIELD, playerB, "Forest", 4);
    }

    // No JUnit timeout: the framework's game code must run on the test thread.
    @Test
    public void nothingAimedAtNezahalKeepsTheHand() {
        nezahalAndAFullHand();
        addCard(Zone.HAND, playerB, "Grizzly Bears", 1);

        castSpell(2, PhaseStep.PRECOMBAT_MAIN, playerB, "Grizzly Bears");
        aiPlayStep(2, PhaseStep.PRECOMBAT_MAIN, playerA);

        setStopAt(2, PhaseStep.END_TURN);
        setStrictChooseMode(false);
        execute();

        assertHandCount(playerA, 6);
        assertPermanentCount(playerA, "Nezahal, Primal Tide", 1);
        assertPermanentCount(playerB, "Grizzly Bears", 1);
        assertPermanentCount(playerB, "Zombie Token", 0);
    }

    @Test
    public void itsOwnActivationIsNotBuriedUnderASecond() {
        nezahalAndAFullHand();
        addCard(Zone.HAND, playerB, "Grizzly Bears", 1);

        castSpell(2, PhaseStep.PRECOMBAT_MAIN, playerB, "Grizzly Bears");
        // The first activation is the script's; the CPU then has priority with it on the stack.
        activateAbility(2, PhaseStep.PRECOMBAT_MAIN, playerA, "Discard three cards", null, "Grizzly Bears");
        aiPlayStep(2, PhaseStep.PRECOMBAT_MAIN, playerA);

        setStopAt(2, PhaseStep.POSTCOMBAT_MAIN); // before the end step returns it
        setStrictChooseMode(false);
        execute();

        assertHandCount(playerA, 3);
        assertExileCount(playerA, "Nezahal, Primal Tide", 1);
    }

    @Test
    public void nezahalStillDodgesRemoval() {
        nezahalAndAFullHand();
        addCard(Zone.BATTLEFIELD, playerB, "Swamp", 2);
        addCard(Zone.HAND, playerB, "Murder", 1);

        castSpell(2, PhaseStep.PRECOMBAT_MAIN, playerB, "Murder", "Nezahal, Primal Tide");
        aiPlayStep(2, PhaseStep.PRECOMBAT_MAIN, playerA);

        setStopAt(2, PhaseStep.POSTCOMBAT_MAIN); // before the end step returns it
        setStrictChooseMode(false);
        execute();

        assertGraveyardCount(playerB, "Murder", 1);
        assertGraveyardCount(playerA, "Nezahal, Primal Tide", 0);
        assertExileCount(playerA, "Nezahal, Primal Tide", 1);
        assertHandCount(playerA, 6 + 1 - 3); // Nezahal draws for the Murder
    }
}
