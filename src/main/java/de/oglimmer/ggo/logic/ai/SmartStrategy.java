package de.oglimmer.ggo.logic.ai;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

import de.oglimmer.ggo.logic.Field;
import de.oglimmer.ggo.logic.Game;
import de.oglimmer.ggo.logic.Player;
import de.oglimmer.ggo.logic.Unit;
import de.oglimmer.ggo.logic.UnitType;
import de.oglimmer.ggo.logic.battle.Command;
import de.oglimmer.ggo.logic.battle.CommandCenter;
import de.oglimmer.ggo.logic.battle.CommandType;
import de.oglimmer.ggo.logic.phase.CombatCommandPhase;

/**
 * Search opponent. Both sides give orders at the same time, so a single best
 * move does not exist: this AI grows a pool of its own order sets and a pool of
 * enemy order sets by mutation, plays every pair on the real board (and undoes
 * it), solves that payoff table for its equilibrium mix, and plays the plan that
 * does best against that mix plus the plain StrongStrategy plan. It never
 * reads the opponent's real orders. Draft and deploy come from StrongStrategy.
 */
public class SmartStrategy extends StrongStrategy {

	private static final long serialVersionUID = 1L;

	private static final int POOL = 12;

	/** Plans tried per combat round, half for each side. More is stronger and slower. */
	protected int iterations = 200;

	/** Extra rounds played out after each tried round. */
	protected int rollout = 2;

	private final Random rnd = new Random();

	public SmartStrategy(Player player, Game game) {
		super(player, game);
	}

	@Override
	public void command() {
		CombatCommandPhase phase = (CombatCommandPhase) game.getCurrentPhase();
		boolean lastRound = isLastRound();
		StrongStrategy foeModel = new StrongStrategy(enemy(), game);
		List<List<Command>> mine = new ArrayList<>(List.of(List.of(), strongPlan(this, lastRound)));
		List<Command> mineStrong = mine.get(1);
		List<Command> theirsStrong = strongPlan(foeModel, lastRound);
		List<List<Command>> theirs = new ArrayList<>(List.of(List.of(), theirsStrong));
		Map<List<Command>, Map<List<Command>, Double>> cache = new IdentityHashMap<>();
		// Each order that differs from the StrongStrategy plan costs 0.5: deviate only for a real gain, not by chance.
		Payoff payoff = (a, b) -> cache.computeIfAbsent(a, k -> new IdentityHashMap<>())
				.computeIfAbsent(b, k -> simulate(a, b, lastRound, foeModel) - 0.5 * differences(a, mineStrong)
						+ 0.5 * differences(b, theirsStrong));
		double[][] mix = solve(mine, theirs, payoff);
		for (int i = 0; i < iterations; i++) {
			boolean me = i % 2 == 0;
			List<List<Command>> pool = me ? mine : theirs;
			List<Command> cand = mutate(pool.get(sample(mix[me ? 0 : 1])), me ? player : enemy());
			double[] values = new double[pool.size()];
			int worst = 0;
			for (int p = 0; p < pool.size(); p++) {
				values[p] = value(pool.get(p), me, mine, theirs, mix, payoff);
				worst = values[p] < values[worst] ? p : worst;
			}
			if (value(cand, me, mine, theirs, mix, payoff) > values[worst]) {
				if (pool.size() < POOL) {
					pool.add(cand);
				} else {
					pool.set(worst, cand);
				}
				mix = solve(mine, theirs, payoff);
			}
		}
		// Good against a perfect enemy (the equilibrium mix) and against a typical one (StrongStrategy's plan).
		double[][] finalMix = mix;
		List<Command> chosen = mine.stream().max(Comparator.comparingDouble(
				pl -> value(pl, true, mine, theirs, finalMix, payoff) + payoff.of(pl, theirsStrong))).orElseThrow();
		CommandCenter cc = phase.getCc();
		chosen.forEach(c -> cc.addCommand(c.unit(), c.targetField(), c.commandType()));
		phase.execDoneButton(player);
	}

	interface Payoff {
		double of(List<Command> mine, List<Command> theirs);
	}

	/** Expected payoff of a plan for its owner against the other side's current mix. */
	private static double value(List<Command> plan, boolean me, List<List<Command>> mine,
			List<List<Command>> theirs, double[][] mix, Payoff payoff) {
		List<List<Command>> other = me ? theirs : mine;
		double[] otherMix = mix[me ? 1 : 0];
		double v = 0;
		for (int j = 0; j < other.size(); j++) {
			v += otherMix[j] * (me ? payoff.of(plan, other.get(j)) : -payoff.of(other.get(j), plan));
		}
		return v;
	}

	/** Equilibrium mix of the payoff table by fictitious play: [own weights, enemy weights]. */
	static double[][] solve(List<List<Command>> mine, List<List<Command>> theirs, Payoff payoff) {
		int n = mine.size(), m = theirs.size();
		double[][] a = new double[n][m];
		for (int i = 0; i < n; i++) {
			for (int j = 0; j < m; j++) {
				a[i][j] = payoff.of(mine.get(i), theirs.get(j));
			}
		}
		return solve(a);
	}

	static double[][] solve(double[][] a) {
		int n = a.length, m = a[0].length;
		double[] rowSum = new double[n], colSum = new double[m], p = new double[n], q = new double[m];
		int r = 0, c = 0;
		for (int t = 0; t < 2000; t++) {
			p[r]++;
			q[c]++;
			for (int i = 0; i < n; i++) {
				rowSum[i] += a[i][c];
			}
			for (int j = 0; j < m; j++) {
				colSum[j] += a[r][j];
			}
			r = 0;
			c = 0;
			for (int i = 1; i < n; i++) {
				r = rowSum[i] > rowSum[r] ? i : r;
			}
			for (int j = 1; j < m; j++) {
				c = colSum[j] < colSum[c] ? j : c;
			}
		}
		for (int i = 0; i < n; i++) {
			p[i] /= 2000;
		}
		for (int j = 0; j < m; j++) {
			q[j] /= 2000;
		}
		return new double[][] { p, q };
	}

	private int sample(double[] weights) {
		double pick = rnd.nextDouble();
		for (int i = 0; i < weights.length; i++) {
			pick -= weights[i];
			if (pick <= 0) {
				return i;
			}
		}
		return weights.length - 1;
	}

	private List<Command> strongPlan(StrongStrategy model, boolean lastRound) {
		CommandCenter cc = ccFor(List.of());
		model.plan(cc, lastRound);
		return ordersOf(cc, model.player);
	}

	private CommandCenter ccFor(List<Command> orders) {
		CommandCenter cc = new CommandCenter(game);
		cc.setAllToFortify();
		orders.forEach(c -> cc.addCommand(c.unit(), c.targetField(), c.commandType()));
		return cc;
	}

	private static List<Command> ordersOf(CommandCenter cc, Player p) {
		return cc.stream().filter(c -> c.unit().getPlayer() == p && !c.commandType().isFortify()).toList();
	}

	/** Gives one or two units another legal order. */
	private List<Command> mutate(List<Command> plan, Player p) {
		List<Unit> units = units(p);
		if (units.isEmpty()) {
			return plan;
		}
		CommandCenter cc = ccFor(plan);
		for (int k = 1 + rnd.nextInt(2); k > 0; k--) {
			Unit u = units.get(rnd.nextInt(units.size()));
			// Clear the old order first: that can reset team-mates, which changes what is legal now.
			cc.removeCommandForUnit(u);
			cc.addCommand(u, u.getDeployedOn(), CommandType.FORTIFY);
			Set<Field> targets = new HashSet<>(u.getDeployedOn().getNeighbors());
			if (u.getUnitType() == UnitType.ARTILLERY || u.getUnitType() == UnitType.HELICOPTER) {
				targets.addAll(u.getTargetableFields());
			}
			List<Command> options = new ArrayList<>(List.of(new Command(CommandType.FORTIFY, u, u.getDeployedOn())));
			for (Field f : targets) {
				u.getPossibleCommandTypes(cc, f).forEach(t -> options.add(new Command(t, u, f)));
			}
			Command c = options.get(rnd.nextInt(options.size()));
			cc.addCommand(u, c.targetField(), c.commandType());
		}
		return ordersOf(cc, p);
	}

	/** Plays one round on the real board, rates it for us, then puts everything back. */
	private double simulate(List<Command> mine, List<Command> theirs, boolean lastRound, StrongStrategy foeModel) {
		Player foe = enemy();
		CommandCenter cc = ccFor(mine);
		theirs.forEach(c -> cc.addCommand(c.unit(), c.targetField(), c.commandType()));
		Map<Field, Unit> before = new HashMap<>();
		game.getBoard().getFields().forEach(f -> before.put(f, f.getUnit()));
		int ownScore = player.getScore(), foeScore = foe.getScore();
		cc.calcBattle();
		// Play the rest of the turn as two StrongStrategy players, so the rating sees the real turn-end points.
		var counter = ((CombatCommandPhase) game.getCurrentPhase()).getCombatPhaseRoundCounter();
		for (int r = counter.getCurrentRound() + 1; r <= Math.min(counter.getMaxRounds(), counter.getCurrentRound() + rollout); r++) {
			CommandCenter next = ccFor(List.of());
			plan(next, r == counter.getMaxRounds());
			foeModel.plan(next, r == counter.getMaxRounds());
			next.calcBattle();
		}
		boolean turnEnd = rollout >= counter.getMaxRounds() - counter.getCurrentRound();
		double v = player.getScore() - ownScore - (foe.getScore() - foeScore) + evaluate(lastRound || turnEnd, foeModel);
		player.setScore(ownScore);
		foe.setScore(foeScore);
		before.forEach((f, u) -> {
			f.setUnit(u);
			if (u != null) {
				u.setDeployedOn(f);
			}
		});
		return v;
	}

	/** Number of units whose order differs between two plans. */
	static long differences(List<Command> a, List<Command> b) {
		return a.stream().filter(c -> !b.contains(c)).count() + b.stream().filter(c -> !a.contains(c)).count()
				- a.stream().filter(c -> !b.contains(c) && b.stream().anyMatch(o -> o.unit() == c.unit())).count();
	}

	/** Board value for us: units we keep, units likely lost next round, cities held, closeness to enemy cities. */
	private double evaluate(boolean lastRound, StrongStrategy foeModel) {
		boolean gameOver = lastRound && game.getTurn() >= Game.TOTAL_TURNS;
		double v = 0;
		for (Field f : game.getBoard().getFields()) {
			Unit u = f.getUnit();
			if (u == null) {
				continue;
			}
			boolean own = u.getPlayer() == player;
			double worth = gameOver ? 0 : 10 + u.getUnitType().getCost() / 25.0;
			int threat = own ? attackThreat(f) : foeModel.attackThreat(f);
			if (threat >= u.getUnitType().getStrength() + 1) {
				worth *= 0.6;
			}
			if (f.getStructure() != null && f.getStructure().getPlayer() != u.getPlayer()) {
				worth += lastRound ? 25 : 12;
			}
			// Fighters gain a point for each field closer to an enemy city; a guard on its own city counts as in place.
			if (u.getUnitType() != UnitType.ARTILLERY && f.getStructure() == null) {
				worth -= game.getBoard().getFields().stream()
						.filter(c -> c.getStructure() != null && c.getStructure().getPlayer() != u.getPlayer())
						.mapToInt(c -> dist(f, c)).min().orElse(0);
			}
			v += own ? worth : -worth;
		}
		return v;
	}
}
