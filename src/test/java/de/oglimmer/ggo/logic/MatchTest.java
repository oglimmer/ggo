package de.oglimmer.ggo.logic;

import de.oglimmer.ggo.logic.ai.RandomStrategy;
import de.oglimmer.ggo.logic.phase.CombatCommandPhase;
import de.oglimmer.ggo.logic.phase.CombatDisplayPhase;
import de.oglimmer.ggo.logic.phase.DeployPhase;
import de.oglimmer.ggo.ui.shortlife.UIBoardStateProvider;
import org.junit.Test;

import static org.junit.Assert.*;

public class MatchTest {
    private final Game game = new Game();

    private Player player(Side side) {
        Player player = new Player(side, null, game) {
            @Override
            public void notifyForAction() {
                // Both players are driven synchronously by the test.
            }
        };
        game.getPlayers().add(player);
        return player;
    }

    @Test
    public void unitCannotMoveOntoOwnBombardingUnit() {
        Player green = player(Side.GREEN);
        player(Side.RED);
        Board board = game.getBoard();
        Unit tank = place(green, UnitType.TANK, board.getField("4:4"));
        Unit artillery = place(green, UnitType.ARTILLERY, board.getField("5:4"));
        place(game.getPlayers().get(1), UnitType.INFANTERY, board.getField("6:4"));
        var cc = new de.oglimmer.ggo.logic.battle.CommandCenter(game);
        cc.setAllToFortify();
        cc.addCommand(artillery, board.getField("6:4"), de.oglimmer.ggo.logic.battle.CommandType.BOMBARD);
        assertFalse(tank.getPossibleCommandTypes(cc, board.getField("5:4")).contains(de.oglimmer.ggo.logic.battle.CommandType.MOVE));
    }

    private static Unit place(Player p, UnitType type, Field f) {
        Unit u = new Unit(p, type);
        u.setDeployedOn(f);
        f.setUnit(u);
        return u;
    }

    @Test
    public void soloMatchReportsEachPhaseAndCarriesUnspentCredits() {
        Player green = player(Side.GREEN);
        Player red = player(Side.RED);
        RandomStrategy opponent = new RandomStrategy(red, game);
        var board = new UIBoardStateProvider(green);
        game.startGame();

        for (int turn = 1; turn <= Game.TOTAL_TURNS; turn++) {
            var match = board.getMatch();
            assertEquals("draft", match.phase());
            assertEquals(turn, match.turn());
            assertEquals(turn * 1000, match.credits());
            game.getCurrentPhase().execCmd(green, "button", "buytank");
            assertEquals(match.credits() - 250, board.getMatch().credits());
            game.getCurrentPhase().execCmd(green, "selectHandCard", green.getUnitInHand().getFirst().getId());
            assertEquals(match.credits(), board.getMatch().credits());
            game.getCurrentPhase().execCmd(green, "button", "doneButton");
            opponent.draft();
            assertEquals("deploy", board.getMatch().phase());
            while (game.getCurrentPhase() instanceof DeployPhase) {
                Unit next = red.getUnitInHand().getFirst();
                opponent.deploy();
                assertNotNull(next.getDeployedOn());
            }
            for (int round = 1; round <= 3; round++) {
                assertTrue(game.getCurrentPhase() instanceof CombatCommandPhase);
                assertEquals("orders", board.getMatch().phase());
                assertEquals(round, board.getMatch().round());
                opponent.command();
                assertEquals("review", board.getMatch().phase());
                assertEquals(round, board.getMatch().round());
                var review = (CombatDisplayPhase) game.getCurrentPhase();
                review.execDoneButton(red);
                review.execDoneButton(green);
            }
        }
        assertEquals("finished", board.getMatch().phase());
        assertEquals(red.getScore(), board.getMatch().opponentScore());
    }
}
