package mage.player.seat;

import mage.cards.repository.CardScanner;
import mage.constants.Zone;
import org.junit.Assert;
import org.junit.BeforeClass;
import org.junit.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * A face-down card in another player's exile that this seat may look at
 * (fullpod #102). Arvinox, the Mind Flail: "At the beginning of your end
 * step, exile the bottom card of each opponent's library face down. For as
 * long as those cards remain exiled, you may look at them, you may cast
 * permanent spells from among them, and you may spend mana as though it were
 * mana of any color to cast those spells." The engine names a face-down card
 * only for its owner; the look is a continuous permission
 * ({@code LOOK_AT_FACE_DOWN}) the desktop client asks about on a click. The
 * seat asks it when it builds the view, so the controller's board names the
 * card ({@code "Face Down: Grizzly Bears"}), lights it where it lies — in the
 * opponent's exile — and the cast option says what is cast.
 */
public class FaceDownLookTest {

    private static final String ARVINOX = "Arvinox, the Mind Flail";
    private static final String SEEN = "Face Down: Grizzly Bears";

    @BeforeClass
    public static void loadCards() {
        List<String> errors = new ArrayList<>();
        CardScanner.scan(errors);
        Assert.assertTrue(String.join("\n", errors), errors.isEmpty());
    }

    @Test(timeout = 300_000)
    public void theControllerSeesAndCastsTheCardItMayLookAt() throws Exception {
        try (Fixture fx = new Fixture("face-down-look", false, false, f -> {
            f.cheat(f.you, List.of(), List.of(), List.of(ARVINOX, "Mountain", "Mountain", "Mountain", "Mountain"), List.of());
            f.game.cheat(f.opp.getId(), Map.of(Zone.LIBRARY, "clear"));
            // The first is the bottom: the card Arvinox takes.
            f.cheat(f.opp, List.of("Grizzly Bears", "Mountain", "Mountain", "Mountain", "Mountain", "Mountain"), List.of(), List.of(), List.of());
        })) {
            Map<String, Object> exiled = null;
            Map<String, Object> cast = null;
            for (int i = 0; i < 200 && cast == null; i++) {
                Map<String, Object> d = fx.next("You");
                Map<String, Object> card = oppExile(d);
                if (card != null && exiled == null) {
                    exiled = card;
                    Assert.assertEquals("named for the seat that may look: " + card, SEEN, card.get("name"));
                }
                if ("GAME_SELECT".equals(d.get("action_type")) && String.valueOf(d.get("context")).contains("YOUR_MAIN")) {
                    for (Map<String, Object> c : ScriptedSeat.choices(d)) {
                        if ("exile".equals(c.get("from"))) {
                            cast = c;
                            Assert.assertEquals("the cast says what is cast: " + c, SEEN, c.get("name"));
                            Assert.assertEquals("cast", c.get("action"));
                            Assert.assertNotNull(card);
                            Assert.assertEquals("lit in the owner's exile: " + card, Boolean.TRUE, card.get("playable"));
                            Assert.assertEquals(c.get("id"), card.get("id"));
                            fx.answer("You", Map.of("choice", String.valueOf(c.get("index"))));
                        }
                    }
                }
                if (cast == null) {
                    fx.answer("You", Map.of("choice", "no"));
                }
            }
            Assert.assertNotNull("Arvinox exiled a card the seat sees", exiled);
            Assert.assertNotNull("the card is offered as a cast from exile", cast);
            // Off-colour: four Mountains pay {1}{G} through the spend-any-mana effect.
            for (int i = 0; i < 20; i++) {
                Map<String, Object> d = fx.next("You");
                if (GameHostTest.battlefieldHas(GameHostTest.board(d), "Grizzly Bears")) {
                    return;
                }
                fx.answer("You", new ScriptedSeat().answer(d));
            }
            Assert.fail("the Bears never reached the battlefield");
        }
    }

    /** The one card in the other seat's exile on this result, or null. */
    @SuppressWarnings("unchecked")
    private static Map<String, Object> oppExile(Map<String, Object> d) {
        for (Map<String, Object> p : (List<Map<String, Object>>) d.get("board")) {
            if (!Boolean.TRUE.equals(p.get("is_you")) && p.get("exile") instanceof List<?> l && !l.isEmpty()) {
                return (Map<String, Object>) l.get(0);
            }
        }
        return null;
    }
}
