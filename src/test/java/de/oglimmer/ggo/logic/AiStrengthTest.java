package de.oglimmer.ggo.logic;

import static org.junit.Assert.assertTrue;

import java.util.function.BiFunction;

import org.junit.Assume;
import org.junit.Test;

import de.oglimmer.ggo.logic.ai.AiStrategy;
import de.oglimmer.ggo.logic.ai.RandomStrategy;
import de.oglimmer.ggo.logic.ai.SmartStrategy;
import de.oglimmer.ggo.logic.ai.StrongStrategy;
import de.oglimmer.ggo.logic.phase.CombatCommandPhase;
import de.oglimmer.ggo.logic.phase.CombatDisplayPhase;
import de.oglimmer.ggo.logic.phase.DeployPhase;
import de.oglimmer.ggo.logic.phase.DraftPhase;
import de.oglimmer.ggo.logic.phase.GameFinishedPhase;

/** Plays whole games AI against AI, without a browser. */
public class AiStrengthTest {

	private static final int GAMES = 100;

	/** Score of the first AI minus score of the second AI. */
	static int play(BiFunction<Player, Game, AiStrategy> first, BiFunction<Player, Game, AiStrategy> second,
			boolean firstIsGreen) {
		Game game = new Game();
		Player green = quietPlayer(game, Side.GREEN);
		Player red = quietPlayer(game, Side.RED);
		AiStrategy g = (firstIsGreen ? first : second).apply(green, game);
		AiStrategy r = (firstIsGreen ? second : first).apply(red, game);
		game.startGame();
		int steps = 0;
		while (!(game.getCurrentPhase() instanceof GameFinishedPhase)) {
			assertTrue("game does not end", ++steps < 10_000);
			var phase = game.getCurrentPhase();
			if (phase instanceof DraftPhase) {
				g.draft();
				r.draft();
			} else if (phase instanceof DeployPhase dp) {
				boolean greenActive = !green.getUnitInHand().isEmpty()
						&& dp.isSelectable(green.getUnitInHand().getFirst(), green);
				(greenActive ? g : r).deploy();
			} else if (phase instanceof CombatCommandPhase) {
				g.command();
				if (game.getCurrentPhase() == phase) {
					r.command();
				}
			} else if (phase instanceof CombatDisplayPhase cd) {
				cd.execDoneButton(green);
				cd.execDoneButton(red);
			}
		}
		int diff = green.getScore() - red.getScore();
		return firstIsGreen ? diff : -diff;
	}

	private static Player quietPlayer(Game game, Side side) {
		Player p = new Player(side, null, game) {
			@Override
			public void notifyForAction() {
				// driven by the loop in play()
			}
		};
		game.getPlayers().add(p);
		return p;
	}

	/** Wins, draws, losses of the first AI, half the games on each side. */
	static int[] series(BiFunction<Player, Game, AiStrategy> first, BiFunction<Player, Game, AiStrategy> second) {
		return series(first, second, GAMES);
	}

	static int[] series(BiFunction<Player, Game, AiStrategy> first, BiFunction<Player, Game, AiStrategy> second,
			int games) {
		int[] result = new int[3];
		for (int i = 0; i < games; i++) {
			int diff = play(first, second, i % 2 == 0);
			result[diff > 0 ? 0 : diff == 0 ? 1 : 2]++;
		}
		return result;
	}

	@Test
	public void strongBeatsRandom() {
		int[] r = series(StrongStrategy::new, RandomStrategy::new);
		System.out.printf("Strong vs Random: %d won, %d draw, %d lost%n", r[0], r[1], r[2]);
		assertTrue("Strong should win at least 80% against Random", r[0] >= GAMES * 0.8);
	}

	/**
	 * Smart is slow (about 6 s a game), so by default this only plays 2 games to
	 * show it runs. Strength check: mvn test -Dtest=AiStrengthTest -DsmartGames=60
	 */
	@Test
	public void smartBeatsStrong() {
		int games = Integer.getInteger("smartGames", 2);
		int[] r = series(SmartStrategy::new, StrongStrategy::new, games);
		System.out.printf("Smart vs Strong: %d won, %d draw, %d lost%n", r[0], r[1], r[2]);
		if (games >= 20) {
			assertTrue("Smart should win more than it loses against Strong", r[0] > r[2]);
		}
	}

	@Test
	public void strongMirrorMatchRuns() {
		int[] r = series(StrongStrategy::new, StrongStrategy::new);
		System.out.printf("Strong vs Strong: %d won, %d draw, %d lost%n", r[0], r[1], r[2]);
	}

	/**
	 * Unit balance report: an army that favours one unit type plays the normal
	 * mix. Far above 50% means that type is too cheap. Run with: mvn test
	 * -Dtest=AiStrengthTest -Dbalance=true
	 */
	@Test
	public void balanceReport() {
		Assume.assumeTrue(Boolean.getBoolean("balance"));
		for (UnitType favourite : UnitType.values()) {
			int[] r = series((p, g) -> new StrongStrategy(p, g) {
				@Override
				protected double draftWeight(UnitType type) {
					return super.draftWeight(type) * (type == favourite ? 6 : 1);
				}
			}, StrongStrategy::new);
			System.out.printf("Army heavy on %-10s vs normal mix: %3d won, %3d draw, %3d lost%n", favourite, r[0],
					r[1], r[2]);
		}
	}
}
