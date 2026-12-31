package org.mage.test.AI.basic;

import mage.constants.PhaseStep;
import mage.constants.Zone;
import org.junit.Test;
import org.mage.test.serverside.base.CardTestPlayerBaseWithAIHelps;

/**
 * The CPU never draws itself out. The evaluator gave the library no value, so
 * an optional draw (Thrasios, Triton Hero: "{4}: Scry 1, then reveal the top
 * card of your library. If it's a land card, put it onto the battlefield
 * tapped. Otherwise, draw a card.") scored a hand card and beat a pass at any
 * library size, down to 0 and past it: the CPU lost to its next draw (fullpod
 * #137). Its own library running low is now a cost, and an empty one costs
 * close to the game.
 */
public class LibraryRunOutAITest extends CardTestPlayerBaseWithAIHelps {

    private void thrasiosWithLibrary(int libraryCards) {
        addCard(Zone.BATTLEFIELD, playerA, "Thrasios, Triton Hero");
        // Five activations. A tapped mana rock costs 2 in the evaluator (a land 20), so
        // with rocks a draw beats the pass, as on the reported board.
        addCard(Zone.BATTLEFIELD, playerA, "Sol Ring", 10);
        removeAllCardsFromLibrary(playerA);
        if (libraryCards > 0) {
            // Non-land cards, so every activation draws.
            addCard(Zone.LIBRARY, playerA, "Divination", libraryCards);
        }
        // Turn 1 has no draw step for the first player.
        aiPlayStep(1, PhaseStep.PRECOMBAT_MAIN, playerA);
        setStopAt(1, PhaseStep.POSTCOMBAT_MAIN);
        setStrictChooseMode(false); // the scry
    }

    // No JUnit timeout: the framework's game code must run on the test thread.
    @Test
    public void aShortLibraryIsNotDrawnOut() {
        thrasiosWithLibrary(5);
        execute();

        assertLibraryCount(playerA, 3); // GameStateEvaluator2.LOW_LIBRARY_CARDS
        assertHandCount(playerA, 5 - 3);
    }

    @Test
    public void theLastCardIsNotDrawn() {
        thrasiosWithLibrary(1);
        execute();

        assertLibraryCount(playerA, 1);
        assertHandCount(playerA, 0);
        assertTappedCount("Sol Ring", false, 10);
    }

    @Test
    public void aHealthyLibraryStillDraws() {
        thrasiosWithLibrary(20);
        execute();

        assertLibraryCount(playerA, 15);
        assertHandCount(playerA, "Divination", 5);
    }
}
