package mage.player.seat;

import mage.cards.Card;
import mage.cards.repository.CardInfo;
import mage.cards.repository.CardRepository;
import mage.cards.repository.CardScanner;
import mage.game.Game;
import mage.game.PutToBattlefieldInfo;
import mage.players.Player;
import org.junit.Assert;
import org.junit.BeforeClass;
import org.junit.Test;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Convoke through the seat: the mana prompt offers the engine's special
 * action ("Convoke"), answering it asks which creatures to tap, and the
 * prompt comes back for what is still owed. The engine's order is sources
 * first (a mana ability can't pay once a special payment has been used on
 * the spell), and the prompt says so. Siege Wurm ({5}{G}{G}) with four Bears
 * and three Forests: a person's seat (mana sources offered) is asked rather
 * than paid from the Forests; three Forests, then two convokes of two Bears
 * each (one Convoke taps several creatures since XMage 1.4.63, and is
 * offered again for what is still owed), and the Wurm resolves with every
 * Bear tapped. Either order pays (fullpod #106): a delve or a convoke first
 * leaves the lands on the prompt for the rest.
 */
public class SpecialManaActionTest {

    private static final String FILLER = "src/test/resources/decks/filler_opponent.dck";

    @BeforeClass
    public static void loadCards() {
        List<String> errors = new ArrayList<>();
        CardScanner.scan(errors);
        Assert.assertTrue(String.join("\n", errors), errors.isEmpty());
    }

    @Test(timeout = 240_000)
    public void convokeIsOfferedAndPays() throws Exception {
        GameHost host = new GameHost(new GameHost.Config("convoke", "duel", 5L, null,
                List.of(new GameHost.SeatSpec("You", "seat", GameHostTest.BEARS, 0), new GameHost.SeatSpec("CPU", "cpu", FILLER, 6)), true));
        Game game = host.game();
        Player you = null;
        for (Player p : game.getPlayers().values()) {
            if ("You".equals(p.getName())) {
                you = p;
            }
        }
        Assert.assertNotNull(you);
        List<PutToBattlefieldInfo> perms = new ArrayList<>();
        for (int i = 0; i < 3; i++) {
            perms.add(new PutToBattlefieldInfo(card("Forest"), false));
        }
        for (int i = 0; i < 4; i++) {
            perms.add(new PutToBattlefieldInfo(card("Grizzly Bears"), false));
        }
        List<Card> library = new ArrayList<>();
        for (int i = 0; i < 7; i++) {
            library.add(card("Colossal Dreadmaw"));
        }
        game.cheat(you.getId(), library, List.of(card("Siege Wurm")), perms, List.of(), List.of(), List.of());
        host.start();
        int convokes = 0;
        int manaPrompts = 0;
        List<String> prompts = new ArrayList<>();
        List<String> targetPrompts = new ArrayList<>();
        try {
            boolean cast = false;
            for (int i = 0; i < 80; i++) {
                Map<String, Object> d = host.awaitDecision("You", 120_000);
                Assert.assertFalse("game over too soon: " + d, Boolean.TRUE.equals(d.get("game_over")));
                Assert.assertNull("render error", d.get("error"));
                String type = String.valueOf(d.get("action_type"));
                String message = String.valueOf(d.get("message"));
                Map<String, Object> args;
                if ("GAME_TARGET".equals(type) && message.contains("starting player")) {
                    args = Map.of("choice", indexOfYou(d));
                } else if ("GAME_PLAY_MANA".equals(type)) {
                    manaPrompts++;
                    prompts.add(message);
                    Map<String, Object> special = null;
                    Map<String, Object> land = null;
                    for (Map<String, Object> c : ScriptedSeat.choices(d)) {
                        if ("special".equals(c.get("choice_type")) && special == null) {
                            special = c;
                        } else if ("tap_source".equals(c.get("choice_type")) && land == null) {
                            land = c;
                        }
                    }
                    Assert.assertNotNull("Convoke offered on every round: " + d, special);
                    Assert.assertEquals("Convoke", special.get("name"));
                    Assert.assertEquals("special", special.get("id"));
                    Assert.assertTrue(String.valueOf(special.get("ability")).startsWith("Convoke ("));
                    Assert.assertTrue("what Convoke leaves is said: " + d.get("note"), String.valueOf(d.get("note")).startsWith("Once Convoke is used, only sources that just tap"));
                    if (land != null) {
                        // Sources first here; the other order is convokeBeforeLands.
                        args = Map.of("choice", String.valueOf(land.get("index")));
                    } else {
                        convokes++;
                        args = Map.of("choice", "special");
                    }
                } else if ("GAME_TARGET".equals(type) && cast) {
                    // One Convoke taps several creatures (XMage 1.4.63): a several-targets
                    // prompt, a pick a round, Done once one is picked. Two Bears, Done;
                    // the second Convoke takes the other two and ends at its last pick.
                    // Done is said once (fullpod #95).
                    Assert.assertTrue("the convoke target prompt: " + message, message.toLowerCase().contains("convoke"));
                    List<Map<String, Object>> choices = ScriptedSeat.choices(d);
                    long chosen = choices.stream().filter(c -> Boolean.TRUE.equals(c.get("chosen"))).count();
                    targetPrompts.add(convokes + ":" + chosen + "/" + choices.size());
                    if (convokes == 1 && chosen == 2) {
                        Assert.assertEquals("Done", d.get("done_text"));
                        args = Map.of("choice", "no");
                    } else {
                        Map<String, Object> fresh = choices.stream().filter(c -> !Boolean.TRUE.equals(c.get("chosen"))).findFirst().orElseThrow();
                        args = Map.of("choice", String.valueOf(fresh.get("id")));
                    }
                } else if ("GAME_SELECT".equals(type) && "select".equals(d.get("response_type")) && d.get("combat_phase") == null && castIndex(d) != null) {
                    cast = true;
                    args = Map.of("choice", castIndex(d));
                } else if (cast && "GAME_SELECT".equals(type)) {
                    // Priority after the payment: the Wurm is on the stack or resolved.
                    Map<String, Object> board = GameHostTest.board(d);
                    Set<String> tapped = new HashSet<>();
                    boolean wurm = false;
                    for (Object o : (List<?>) board.get("battlefield")) {
                        @SuppressWarnings("unchecked")
                        Map<String, Object> perm = (Map<String, Object>) o;
                        if ("Siege Wurm".equals(perm.get("name"))) {
                            wurm = true;
                        } else if (Boolean.TRUE.equals(perm.get("tapped"))) {
                            tapped.add(perm.get("name") + "#" + perm.get("id"));
                        }
                    }
                    Assert.assertTrue("Siege Wurm resolved: " + board, wurm || d.get("stack") != null);
                    Assert.assertEquals("four Bears convoked: " + tapped, 4, tapped.stream().filter(t -> t.startsWith("Grizzly Bears")).count());
                    Assert.assertEquals("two convokes: " + prompts, 2, convokes);
                    Assert.assertEquals("three Forests through the prompt, then two convokes: " + prompts, 5, manaPrompts);
                    Assert.assertEquals("two Bears and Done, then the other two: " + targetPrompts, List.of("1:0/4", "1:1/4", "1:2/4", "2:0/2", "2:1/2"), targetPrompts);
                    Assert.assertTrue("two Bears paid {2} of the {4}: " + prompts, prompts.get(4).startsWith("Pay {2}"));
                    Assert.assertTrue("the first prompt asks for the whole cost: " + prompts, prompts.get(0).startsWith("Pay {5}{G}{G}"));
                    Assert.assertTrue("after the Forests, {4} is left for the Bears: " + prompts, prompts.get(3).startsWith("Pay {4}"));
                    return;
                } else {
                    args = Map.of("choice", "no");
                }
                Map<String, Object> answer = host.chooseAction("You", args);
                Assert.assertTrue("answer rejected: " + answer + " for " + d, Boolean.TRUE.equals(answer.get("success")));
            }
            throw new AssertionError("never got past the payment: " + prompts);
        } finally {
            host.end();
        }
    }

    /**
     * Delve: Treasure Cruise ({7}{U}) with one Island and seven cards in the
     * graveyard. The Island first (the engine's order), then "Delve" — one
     * special action whose cost is a pick of up to seven graveyard cards,
     * asked as a several-targets prompt (chosen / Done) — and the Cruise
     * resolves: seven cards in exile, three drawn.
     */
    @Test(timeout = 240_000)
    public void delveIsOfferedAndPays() throws Exception {
        GameHost host = new GameHost(new GameHost.Config("delve", "duel", 5L, null,
                List.of(new GameHost.SeatSpec("You", "seat", GameHostTest.BEARS, 0), new GameHost.SeatSpec("CPU", "cpu", FILLER, 6)), true));
        Game game = host.game();
        Player you = null;
        for (Player p : game.getPlayers().values()) {
            if ("You".equals(p.getName())) {
                you = p;
            }
        }
        Assert.assertNotNull(you);
        List<PutToBattlefieldInfo> perms = List.of(new PutToBattlefieldInfo(card("Island"), false));
        List<Card> library = new ArrayList<>();
        List<Card> graveyard = new ArrayList<>();
        for (int i = 0; i < 7; i++) {
            library.add(card("Colossal Dreadmaw"));
            graveyard.add(card("Grizzly Bears"));
        }
        game.cheat(you.getId(), library, List.of(card("Treasure Cruise")), perms, graveyard, List.of(), List.of());
        host.start();
        List<String> prompts = new ArrayList<>();
        int picks = 0;
        try {
            boolean cast = false;
            for (int i = 0; i < 80; i++) {
                Map<String, Object> d = host.awaitDecision("You", 120_000);
                Assert.assertFalse("game over too soon: " + d, Boolean.TRUE.equals(d.get("game_over")));
                Assert.assertNull("render error", d.get("error"));
                String type = String.valueOf(d.get("action_type"));
                String message = String.valueOf(d.get("message"));
                Map<String, Object> args;
                if ("GAME_TARGET".equals(type) && message.contains("starting player")) {
                    args = Map.of("choice", indexOfYou(d));
                } else if ("GAME_PLAY_MANA".equals(type)) {
                    prompts.add(message);
                    Map<String, Object> special = null;
                    Map<String, Object> land = null;
                    for (Map<String, Object> c : ScriptedSeat.choices(d)) {
                        if ("special".equals(c.get("choice_type")) && special == null) {
                            special = c;
                        } else if ("tap_source".equals(c.get("choice_type")) && land == null) {
                            land = c;
                        }
                    }
                    Assert.assertNotNull("Delve offered: " + d, special);
                    Assert.assertEquals("Delve", special.get("name"));
                    args = land != null ? Map.of("choice", String.valueOf(land.get("index"))) : Map.of("choice", "special");
                } else if ("GAME_TARGET".equals(type) && cast) {
                    // The delve cost's pick: every graveyard card, one round each, then Done.
                    // Each pick is offered again, flagged and listed last (picking it
                    // again takes it back), so the round after the seventh offers only
                    // the seven picks.
                    List<Map<String, Object>> choices = ScriptedSeat.choices(d);
                    Map<String, Object> fresh = choices.stream().filter(c -> !Boolean.TRUE.equals(c.get("chosen"))).findFirst().orElse(null);
                    if (fresh == null) {
                        Assert.assertEquals("seven chosen: " + d, 7, ((List<?>) d.get("chosen")).size());
                        Assert.assertEquals("the seven offered again: " + d, 7, choices.size());
                        Assert.assertEquals("Done", d.get("done_text"));
                        args = Map.of("choice", "no");
                    } else {
                        Assert.assertSame("a new pick comes first", fresh, choices.get(0));
                        picks++;
                        args = Map.of("choice", String.valueOf(fresh.get("id")));
                    }
                } else if ("GAME_SELECT".equals(type) && "select".equals(d.get("response_type")) && d.get("combat_phase") == null && castIndex(d, "Treasure Cruise") != null) {
                    cast = true;
                    args = Map.of("choice", castIndex(d, "Treasure Cruise"));
                } else if (cast && "GAME_SELECT".equals(type) && d.get("stack") == null) {
                    Map<String, Object> board = GameHostTest.board(d);
                    Assert.assertEquals("seven cards delved away: " + board, 7, ((List<?>) board.get("exile")).size());
                    Assert.assertEquals("the graveyard holds the resolved Cruise alone: " + board, 1, ((List<?>) board.get("graveyard")).size());
                    // The engine's dynamic hint on the delve card rides apart from its rules.
                    @SuppressWarnings("unchecked")
                    Map<String, Object> cruise = (Map<String, Object>) ((List<?>) board.get("graveyard")).get(0);
                    Assert.assertEquals(List.of(Map.of("text", "Cards in your graveyard: 1")), cruise.get("hints"));
                    Assert.assertTrue("rules without the marker: " + cruise, String.valueOf(cruise.get("rules")).contains("Draw three cards.")
                            && !String.valueOf(cruise.get("rules")).contains("hintstart"));
                    Assert.assertEquals("drew three: " + board, 60 - 3, ((Number) board.get("library_size")).intValue());
                    Assert.assertEquals("seven picks: " + prompts, 7, picks);
                    Assert.assertEquals("the Island, then the delve: " + prompts, 2, prompts.size());
                    Assert.assertTrue(prompts.get(1).startsWith("Pay {7}"));
                    return;
                } else {
                    args = Map.of("choice", "no");
                }
                Map<String, Object> answer = host.chooseAction("You", args);
                Assert.assertTrue("answer rejected: " + answer + " for " + d, Boolean.TRUE.equals(answer.get("success")));
            }
            throw new AssertionError("never got past the payment: " + prompts);
        } finally {
            host.end();
        }
    }

    /**
     * A partial delve: three of the seven graveyard cards, then Done. Done is
     * said once (fullpod #95) — the cost's pick goes through the engine's
     * choose loop, which calls the player again after a Done short of the
     * maximum — and the mana prompt comes back for the {4} still owed.
     */
    @Test(timeout = 240_000)
    public void aPartialDelveIsDoneOnce() throws Exception {
        GameHost host = new GameHost(new GameHost.Config("delve-partial", "duel", 5L, null,
                List.of(new GameHost.SeatSpec("You", "seat", GameHostTest.BEARS, 0), new GameHost.SeatSpec("CPU", "cpu", FILLER, 6)), true));
        Game game = host.game();
        Player you = null;
        for (Player p : game.getPlayers().values()) {
            if ("You".equals(p.getName())) {
                you = p;
            }
        }
        Assert.assertNotNull(you);
        List<PutToBattlefieldInfo> perms = List.of(new PutToBattlefieldInfo(card("Island"), false));
        List<Card> library = new ArrayList<>();
        List<Card> graveyard = new ArrayList<>();
        for (int i = 0; i < 7; i++) {
            library.add(card("Colossal Dreadmaw"));
            graveyard.add(card("Grizzly Bears"));
        }
        game.cheat(you.getId(), library, List.of(card("Treasure Cruise")), perms, graveyard, List.of(), List.of());
        host.start();
        List<String> seen = new ArrayList<>();
        try {
            boolean cast = false;
            boolean done = false;
            for (int i = 0; i < 80; i++) {
                Map<String, Object> d = host.awaitDecision("You", 120_000);
                Assert.assertFalse("game over too soon: " + d, Boolean.TRUE.equals(d.get("game_over")));
                Assert.assertNull("render error", d.get("error"));
                String type = String.valueOf(d.get("action_type"));
                String message = String.valueOf(d.get("message"));
                Map<String, Object> args;
                if (done) {
                    seen.add(type + " " + message);
                    Assert.assertEquals("after Done the payment asks for the rest, not the pick again: " + seen, "GAME_PLAY_MANA", type);
                    Assert.assertTrue("three cards paid {3} of the {7}: " + message, message.startsWith("Pay {4}"));
                    return;
                } else if ("GAME_TARGET".equals(type) && message.contains("starting player")) {
                    args = Map.of("choice", indexOfYou(d));
                } else if ("GAME_PLAY_MANA".equals(type)) {
                    Map<String, Object> land = null;
                    for (Map<String, Object> c : ScriptedSeat.choices(d)) {
                        if ("tap_source".equals(c.get("choice_type")) && land == null) {
                            land = c;
                        }
                    }
                    args = land != null ? Map.of("choice", String.valueOf(land.get("index"))) : Map.of("choice", "special");
                } else if ("GAME_TARGET".equals(type) && cast) {
                    List<Map<String, Object>> choices = ScriptedSeat.choices(d);
                    long chosen = choices.stream().filter(c -> Boolean.TRUE.equals(c.get("chosen"))).count();
                    seen.add("pick " + chosen);
                    if (chosen == 3) {
                        Assert.assertEquals("Done", d.get("done_text"));
                        done = true;
                        args = Map.of("choice", "no");
                    } else {
                        Map<String, Object> fresh = choices.stream().filter(c -> !Boolean.TRUE.equals(c.get("chosen"))).findFirst().orElseThrow();
                        args = Map.of("choice", String.valueOf(fresh.get("id")));
                    }
                } else if ("GAME_SELECT".equals(type) && "select".equals(d.get("response_type")) && d.get("combat_phase") == null && castIndex(d, "Treasure Cruise") != null) {
                    cast = true;
                    args = Map.of("choice", castIndex(d, "Treasure Cruise"));
                } else {
                    args = Map.of("choice", "no");
                }
                Map<String, Object> answer = host.chooseAction("You", args);
                Assert.assertTrue("answer rejected: " + answer + " for " + d, Boolean.TRUE.equals(answer.get("success")));
            }
            throw new AssertionError("never reached Done: " + seen);
        } finally {
            host.end();
        }
    }

    /**
     * Delve first (fullpod #106, the reported cast): Murderous Cut ({4}{B})
     * with four Swamps and two cards in the graveyard. Delve, both cards,
     * then the prompt for {2}{B} still offers the Swamps; three of them pay
     * it and the Cut resolves. Delve leaves every source, so no note.
     */
    @Test(timeout = 240_000)
    public void delveBeforeLands() throws Exception {
        GameHost host = new GameHost(new GameHost.Config("delve-first", "duel", 5L, null,
                List.of(new GameHost.SeatSpec("You", "seat", GameHostTest.BEARS, 0), new GameHost.SeatSpec("CPU", "cpu", FILLER, 6)), true));
        Game game = host.game();
        Player you = you(game);
        List<PutToBattlefieldInfo> perms = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            perms.add(new PutToBattlefieldInfo(card("Swamp"), false));
        }
        perms.add(new PutToBattlefieldInfo(card("Grizzly Bears"), false));
        List<Card> library = new ArrayList<>();
        for (int i = 0; i < 7; i++) {
            library.add(card("Colossal Dreadmaw"));
        }
        List<Card> graveyard = List.of(card("Negate"), card("Opt"));
        game.cheat(you.getId(), library, List.of(card("Murderous Cut")), perms, graveyard, List.of(), List.of());
        host.start();
        List<String> prompts = new ArrayList<>();
        try {
            boolean cast = false;
            boolean delved = false;
            for (int i = 0; i < 80; i++) {
                Map<String, Object> d = host.awaitDecision("You", 120_000);
                Assert.assertFalse("game over too soon: " + d, Boolean.TRUE.equals(d.get("game_over")));
                Assert.assertNull("render error", d.get("error"));
                String type = String.valueOf(d.get("action_type"));
                String message = String.valueOf(d.get("message"));
                Map<String, Object> args;
                if ("GAME_TARGET".equals(type) && message.contains("starting player")) {
                    args = Map.of("choice", indexOfYou(d));
                } else if ("GAME_PLAY_MANA".equals(type)) {
                    prompts.add(message);
                    Assert.assertNull("delve leaves every source, nothing to warn of: " + d.get("note"), d.get("note"));
                    Map<String, Object> special = null;
                    Map<String, Object> land = null;
                    for (Map<String, Object> c : ScriptedSeat.choices(d)) {
                        if ("special".equals(c.get("choice_type")) && special == null) {
                            special = c;
                        } else if ("tap_source".equals(c.get("choice_type")) && land == null) {
                            land = c;
                        }
                    }
                    if (!delved) {
                        Assert.assertNotNull("Delve offered: " + d, special);
                        delved = true;
                        args = Map.of("choice", "special");
                    } else {
                        Assert.assertNotNull("the Swamps are still offered after the delve: " + d, land);
                        args = Map.of("choice", String.valueOf(land.get("index")));
                    }
                } else if ("GAME_TARGET".equals(type) && cast && !delved) {
                    // The Cut's target: the only creature, our Bears.
                    Map<String, Object> bears = ScriptedSeat.choices(d).stream()
                            .filter(c -> "Grizzly Bears".equals(c.get("name"))).findFirst().orElseThrow();
                    args = Map.of("choice", String.valueOf(bears.get("id")));
                } else if ("GAME_TARGET".equals(type) && cast) {
                    // The delve pick: both cards, then Done if it is asked.
                    Map<String, Object> fresh = ScriptedSeat.choices(d).stream()
                            .filter(c -> !Boolean.TRUE.equals(c.get("chosen"))).findFirst().orElse(null);
                    args = fresh == null ? Map.of("choice", "no") : Map.of("choice", String.valueOf(fresh.get("id")));
                } else if ("GAME_SELECT".equals(type) && "select".equals(d.get("response_type")) && d.get("combat_phase") == null && castIndex(d, "Murderous Cut") != null) {
                    cast = true;
                    args = Map.of("choice", castIndex(d, "Murderous Cut"));
                } else if (cast && "GAME_SELECT".equals(type) && d.get("stack") == null) {
                    Map<String, Object> board = GameHostTest.board(d);
                    long swampsTapped = 0;
                    for (Object o : (List<?>) board.get("battlefield")) {
                        @SuppressWarnings("unchecked")
                        Map<String, Object> perm = (Map<String, Object>) o;
                        Assert.assertNotEquals("the Bears were destroyed: " + board, "Grizzly Bears", perm.get("name"));
                        if ("Swamp".equals(perm.get("name")) && Boolean.TRUE.equals(perm.get("tapped"))) {
                            swampsTapped++;
                        }
                    }
                    Assert.assertEquals("two cards delved away: " + board, 2, ((List<?>) board.get("exile")).size());
                    Assert.assertEquals("three Swamps paid {2}{B}: " + prompts, 3, swampsTapped);
                    // The rest is asked, or paid by AutoPay once Delve is no longer on offer.
                    Assert.assertTrue("the delve came first: " + prompts, prompts.get(0).startsWith("Pay {4}{B}")
                            && (prompts.size() == 1 || prompts.get(1).startsWith("Pay {2}{B}")));
                    return;
                } else {
                    args = Map.of("choice", "no");
                }
                Map<String, Object> answer = host.chooseAction("You", args);
                Assert.assertTrue("answer rejected: " + answer + " for " + d, Boolean.TRUE.equals(answer.get("success")));
            }
            throw new AssertionError("never got past the payment: " + prompts);
        } finally {
            host.end();
        }
    }

    /**
     * Convoke first (fullpod #106): Siege Wurm ({5}{G}{G}) with four Bears
     * and three Forests. One Convoke of all four Bears pays {G}{G}{2}, and
     * the prompt for {3} still offers the Forests, which pay it.
     */
    @Test(timeout = 240_000)
    public void convokeBeforeLands() throws Exception {
        GameHost host = new GameHost(new GameHost.Config("convoke-first", "duel", 5L, null,
                List.of(new GameHost.SeatSpec("You", "seat", GameHostTest.BEARS, 0), new GameHost.SeatSpec("CPU", "cpu", FILLER, 6)), true));
        Game game = host.game();
        Player you = you(game);
        List<PutToBattlefieldInfo> perms = new ArrayList<>();
        for (int i = 0; i < 3; i++) {
            perms.add(new PutToBattlefieldInfo(card("Forest"), false));
        }
        for (int i = 0; i < 4; i++) {
            perms.add(new PutToBattlefieldInfo(card("Grizzly Bears"), false));
        }
        List<Card> library = new ArrayList<>();
        for (int i = 0; i < 7; i++) {
            library.add(card("Colossal Dreadmaw"));
        }
        game.cheat(you.getId(), library, List.of(card("Siege Wurm")), perms, List.of(), List.of(), List.of());
        host.start();
        List<String> prompts = new ArrayList<>();
        try {
            boolean cast = false;
            boolean convoked = false;
            for (int i = 0; i < 80; i++) {
                Map<String, Object> d = host.awaitDecision("You", 120_000);
                Assert.assertFalse("game over too soon: " + d, Boolean.TRUE.equals(d.get("game_over")));
                Assert.assertNull("render error", d.get("error"));
                String type = String.valueOf(d.get("action_type"));
                String message = String.valueOf(d.get("message"));
                Map<String, Object> args;
                if ("GAME_TARGET".equals(type) && message.contains("starting player")) {
                    args = Map.of("choice", indexOfYou(d));
                } else if ("GAME_PLAY_MANA".equals(type)) {
                    prompts.add(message);
                    Map<String, Object> land = null;
                    for (Map<String, Object> c : ScriptedSeat.choices(d)) {
                        if ("tap_source".equals(c.get("choice_type")) && land == null) {
                            land = c;
                        }
                    }
                    if (!convoked) {
                        convoked = true;
                        args = Map.of("choice", "special");
                    } else {
                        Assert.assertNotNull("the Forests are still offered after the convoke: " + d, land);
                        args = Map.of("choice", String.valueOf(land.get("index")));
                    }
                } else if ("GAME_TARGET".equals(type) && cast) {
                    Map<String, Object> fresh = ScriptedSeat.choices(d).stream()
                            .filter(c -> !Boolean.TRUE.equals(c.get("chosen"))).findFirst().orElse(null);
                    args = fresh == null ? Map.of("choice", "no") : Map.of("choice", String.valueOf(fresh.get("id")));
                } else if ("GAME_SELECT".equals(type) && "select".equals(d.get("response_type")) && d.get("combat_phase") == null && castIndex(d) != null) {
                    cast = true;
                    args = Map.of("choice", castIndex(d));
                } else if (cast && "GAME_SELECT".equals(type)) {
                    Map<String, Object> board = GameHostTest.board(d);
                    boolean wurm = false;
                    long tapped = 0;
                    for (Object o : (List<?>) board.get("battlefield")) {
                        @SuppressWarnings("unchecked")
                        Map<String, Object> perm = (Map<String, Object>) o;
                        if ("Siege Wurm".equals(perm.get("name"))) {
                            wurm = true;
                        } else if (Boolean.TRUE.equals(perm.get("tapped"))) {
                            tapped++;
                        }
                    }
                    Assert.assertTrue("Siege Wurm cast: " + board, wurm || d.get("stack") != null);
                    Assert.assertEquals("four Bears and three Forests tapped: " + board, 7, tapped);
                    Assert.assertTrue("the convoke came first, {3} left for the Forests: " + prompts, prompts.get(1).startsWith("Pay {3}"));
                    return;
                } else {
                    args = Map.of("choice", "no");
                }
                Map<String, Object> answer = host.chooseAction("You", args);
                Assert.assertTrue("answer rejected: " + answer + " for " + d, Boolean.TRUE.equals(answer.get("success")));
            }
            throw new AssertionError("never got past the payment: " + prompts);
        } finally {
            host.end();
        }
    }

    private static Player you(Game game) {
        for (Player p : game.getPlayers().values()) {
            if ("You".equals(p.getName())) {
                return p;
            }
        }
        throw new AssertionError("no seat named You");
    }

    private static String castIndex(Map<String, Object> d, String spell) {
        for (Map<String, Object> c : ScriptedSeat.choices(d)) {
            if ("cast".equals(c.get("action")) && spell.equals(c.get("name"))) {
                return String.valueOf(c.get("index"));
            }
        }
        return null;
    }

    private static String indexOfYou(Map<String, Object> d) {
        List<Map<String, Object>> choices = ScriptedSeat.choices(d);
        for (int i = 0; i < choices.size(); i++) {
            if (Boolean.TRUE.equals(choices.get(i).get("is_you"))) {
                return String.valueOf(i);
            }
        }
        return "0";
    }

    private static String castIndex(Map<String, Object> d) {
        for (Map<String, Object> c : ScriptedSeat.choices(d)) {
            if ("cast".equals(c.get("action")) && "Siege Wurm".equals(c.get("name"))) {
                return String.valueOf(c.get("index"));
            }
        }
        return null;
    }

    private static Card card(String name) {
        CardInfo info = CardRepository.instance.findCard(name);
        Assert.assertNotNull("card not in the DB: " + name, info);
        return info.createCard();
    }
}
