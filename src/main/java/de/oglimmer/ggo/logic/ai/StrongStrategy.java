package de.oglimmer.ggo.logic.ai;

import java.io.Serializable;
import java.util.ArrayDeque;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

import de.oglimmer.ggo.logic.Field;
import de.oglimmer.ggo.logic.Game;
import de.oglimmer.ggo.logic.Player;
import de.oglimmer.ggo.logic.Side;
import de.oglimmer.ggo.logic.Unit;
import de.oglimmer.ggo.logic.UnitType;
import de.oglimmer.ggo.logic.battle.CommandCenter;
import de.oglimmer.ggo.logic.battle.CommandType;
import de.oglimmer.ggo.logic.phase.CombatCommandPhase;
import de.oglimmer.ggo.logic.phase.DeployPhase;
import de.oglimmer.ggo.logic.phase.DraftPhase;
import de.oglimmer.ggo.logic.util.FieldUtil;

/**
 * Rule-based opponent. It never reads the opponent's orders: every decision
 * assumes the worst the opponent could do with the units it can see.
 */
public class StrongStrategy implements AiStrategy, Serializable {

	private static final long serialVersionUID = 1L;

	protected final Player player;
	protected final Game game;
	private transient Map<Field, Map<Field, Integer>> distances;

	public StrongStrategy(Player player, Game game) {
		this.player = player;
		this.game = game;
	}

	// DRAFT

	@Override
	public void draft() {
		DraftPhase draftPhase = (DraftPhase) game.getCurrentPhase();
		while (true) {
			Map<UnitType, Double> weights = new EnumMap<>(UnitType.class);
			for (UnitType type : UnitType.values()) {
				if (type.getCost() <= player.getCredits()) {
					weights.put(type, draftWeight(type));
				}
			}
			double total = weights.values().stream().mapToDouble(Double::doubleValue).sum();
			if (total <= 0) {
				break;
			}
			double pick = Math.random() * total;
			for (Map.Entry<UnitType, Double> en : weights.entrySet()) {
				pick -= en.getValue();
				if (pick <= 0) {
					draftPhase.draftUnit(player, en.getKey());
					break;
				}
			}
		}
		draftPhase.playerDone(player);
	}

	/** How much the army wants one more unit of this type right now. Tests override it. */
	protected double draftWeight(UnitType type) {
		long ownRanged = count(player, UnitType.ARTILLERY) + count(player, UnitType.HELICOPTER);
		long enemyRanged = count(enemy(), UnitType.ARTILLERY) + count(enemy(), UnitType.HELICOPTER);
		boolean nearEnemyCity = units(player).stream()
				.anyMatch(u -> enemyCities().stream().anyMatch(c -> dist(u.getDeployedOn(), c) <= 2));
		return switch (type) {
		case INFANTERY -> 3;
		case TANK -> enemyRanged > ownRanged ? 5 : 3;
		case AIRBORNE -> nearEnemyCity ? 3 : 1;
		case HELICOPTER -> 2;
		case ARTILLERY -> count(player, UnitType.ARTILLERY) >= 3 ? 0.5 : 2;
		};
	}

	private long count(Player p, UnitType type) {
		return units(p).stream().filter(u -> u.getUnitType() == type).count()
				+ p.getUnitInHand().stream().filter(u -> u.getUnitType() == type).count();
	}

	// DEPLOY

	@Override
	public void deploy() {
		DeployPhase deployPhase = (DeployPhase) game.getCurrentPhase();
		Unit unit = player.getUnitInHand().get(0);
		deployPhase.execCmd(player, "selectHandCard", unit.getId());
		Field target = deployPhase.getDeployFields(player).stream()
				.max(Comparator.comparingDouble(f -> deployScore(unit.getUnitType(), f) + Math.random() * 0.5))
				.orElseThrow();
		deployPhase.execCmd(player, "selectTargetField", target.getId());
	}

	private double deployScore(UnitType type, Field f) {
		int frontX = player.getSide() == Side.GREEN ? 4 : 5;
		int fromFront = Math.abs(f.getPos().x - frontX);
		long ownAdjacent = f.getNeighbors().stream().filter(n -> isOwn(n.getUnit())).count();
		int threat = attackThreat(f);
		if (type == UnitType.ARTILLERY) {
			long targets = units(enemy()).stream().filter(e -> dist(f, e.getDeployedOn()) <= 2).count();
			return targets * 3 - (threat > 0 ? 10 : 0) - Math.abs(fromFront - 2) + ownAdjacent;
		}
		int defense = type.getStrength() + 1 + (int) ownAdjacent;
		double danger = threat >= defense ? 6 : 0;
		int toEnemyCity = enemyCities().stream().mapToInt(c -> dist(f, c)).min().orElse(0);
		if (type == UnitType.AIRBORNE) {
			return -toEnemyCity * 2 + ownAdjacent - danger;
		}
		return -fromFront + ownAdjacent - danger - 0.3 * toEnemyCity + (isOwnCity(f) ? 10 : 0);
	}

	// COMMAND

	@Override
	public void command() {
		CombatCommandPhase phase = (CombatCommandPhase) game.getCurrentPhase();
		plan(phase.getCc(), isLastRound());
		phase.execDoneButton(player);
	}

	protected boolean isLastRound() {
		var counter = ((CombatCommandPhase) game.getCurrentPhase()).getCombatPhaseRoundCounter();
		return counter.getCurrentRound() == counter.getMaxRounds();
	}

	/** Adds this player's orders to cc. Every unit must already have an order (FORTIFY by default). */
	void plan(CommandCenter cc, boolean lastRound) {
		Set<Unit> busy = new HashSet<>();
		Set<Field> attacked = new HashSet<>();
		planAttacks(cc, busy, attacked);
		planBombards(cc, busy, attacked);
		planMoves(cc, busy, lastRound);
		planSupports(cc, busy);
	}

	/** Attack only where we win even if the defender fortifies and gets every possible support. */
	private void planAttacks(CommandCenter cc, Set<Unit> busy, Set<Field> attacked) {
		List<Unit> targets = units(enemy()).stream().sorted(Comparator.comparingInt(this::targetValue).reversed())
				.toList();
		for (Unit defender : targets) {
			Field t = defender.getDeployedOn();
			int defense = defender.getUnitType().getStrength() + 1 + (int) t.getNeighbors().stream()
					.filter(n -> isEnemyFighter(n.getUnit())).count();
			List<Unit> attackers = t.getNeighbors().stream().map(Field::getUnit)
					.filter(u -> isOwnFighter(u) && !busy.contains(u) && !isOwnCity(u.getDeployedOn()))
					.sorted(Comparator.comparingInt((Unit u) -> -u.getUnitType().getStrength())
							.thenComparingInt(u -> u.getUnitType().getCost()))
					.toList();
			for (Unit attacker : attackers) {
				Field origin = attacker.getDeployedOn();
				List<Unit> supporters = origin.getNeighbors().stream().filter(n -> FieldUtil.adjacent(n, t))
						.map(Field::getUnit)
						.filter(u -> isOwnFighter(u) && !busy.contains(u) && u != attacker && !isOwnCity(u.getDeployedOn()))
						.toList();
				// A tie kills both units: worth it for a cheaper unit, or to free one of our cities.
				boolean tieOk = attacker.getUnitType().getCost() < defender.getUnitType().getCost() || isOwnCity(t);
				int needed = Math.max(0, defense + (tieOk ? 0 : 1) - attacker.getUnitType().getStrength());
				if (needed > supporters.size() || !canDo(cc, attacker, t, CommandType.MOVE)) {
					continue;
				}
				cc.addCommand(attacker, t, CommandType.MOVE);
				busy.add(attacker);
				attacked.add(t);
				for (Unit supporter : supporters.subList(0, needed)) {
					if (canDo(cc, supporter, origin, CommandType.SUPPORT)) {
						cc.addCommand(supporter, origin, CommandType.SUPPORT);
						busy.add(supporter);
					}
				}
				break;
			}
		}
	}

	private int targetValue(Unit enemyUnit) {
		return enemyUnit.getUnitType().getCost() + (isOwnCity(enemyUnit.getDeployedOn()) ? 500 : 0);
	}

	/** Fire where the target is likely to act (only units that do not fortify die), unless firing exposes us too much. */
	private void planBombards(CommandCenter cc, Set<Unit> busy, Set<Field> attacked) {
		Set<Field> chosen = new HashSet<>(attacked);
		for (Unit shooter : units(player)) {
			UnitType type = shooter.getUnitType();
			if (busy.contains(shooter) || (type != UnitType.ARTILLERY && type != UnitType.HELICOPTER)) {
				continue;
			}
			shooter.getTargetableFields().stream().filter(f -> !chosen.contains(f))
					.max(Comparator.comparingDouble(f -> bombardGain(f.getUnit()))).ifPresent(f -> {
						double exposure = (underBombardThreat(shooter.getDeployedOn()) ? 0.4 * type.getCost() : 0)
								+ (attackThreat(shooter.getDeployedOn()) > 0 ? 0.3 * type.getCost() : 0);
						if (bombardGain(f.getUnit()) >= exposure && canDo(cc, shooter, f, CommandType.BOMBARD)) {
							cc.addCommand(shooter, f, CommandType.BOMBARD);
							busy.add(shooter);
							chosen.add(f);
						}
					});
		}
	}

	private double bombardGain(Unit target) {
		UnitType type = target.getUnitType();
		boolean ranged = type == UnitType.ARTILLERY || type == UnitType.HELICOPTER;
		double likelyActs;
		if (ranged && !target.getTargetableFields().isEmpty()) {
			likelyActs = 0.8;
		} else if (target.getDeployedOn().getNeighbors().stream().anyMatch(n -> isOwn(n.getUnit()))) {
			likelyActs = 0.5;
		} else {
			likelyActs = 0.25;
		}
		return (type.getCost() + 50) * likelyActs;
	}

	private void planMoves(CommandCenter cc, Set<Unit> busy, boolean lastRound) {
		Map<Unit, Field> goals = new HashMap<>();
		// Free units close to an empty, threatened own city go home first.
		for (Field city : ownCities()) {
			if (city.getUnit() != null
					|| units(enemy()).stream().noneMatch(e -> isFighter(e) && dist(e.getDeployedOn(), city) <= 2)) {
				continue;
			}
			units(player).stream().filter(u -> isFighter(u) && !busy.contains(u) && !goals.containsKey(u))
					.filter(u -> dist(u.getDeployedOn(), city) <= 2)
					.min(Comparator.comparingInt(u -> dist(u.getDeployedOn(), city))).ifPresent(u -> goals.put(u, city));
		}
		for (Unit unit : units(player)) {
			if (busy.contains(unit)) {
				continue;
			}
			Field here = unit.getDeployedOn();
			if (unit.getUnitType() == UnitType.ARTILLERY) {
				moveArtilleryIntoRange(cc, unit);
				continue;
			}
			// City holders never leave: a fortified guard is the cheapest way to deny 25 points.
			if (isEnemyCity(here) || isOwnCity(here)) {
				continue;
			}
			Field goal = goals.getOrDefault(unit, enemyCities().stream()
					.min(Comparator.comparingInt(c -> dist(here, c))).orElse(null));
			if (goal == null) {
				continue;
			}
			int strength = unit.getUnitType().getStrength();
			Predicate<Field> safe = f -> attackThreat(f) < strength
					|| (lastRound && isEnemyCity(f) && attackThreat(f) <= strength);
			here.getNeighbors().stream()
					.filter(f -> f.getUnit() == null && dist(f, goal) < dist(here, goal) && safe.test(f))
					.filter(f -> canDo(cc, unit, f, CommandType.MOVE))
					.min(Comparator.comparingInt((Field f) -> dist(f, goal)).thenComparingLong(
							f -> -f.getNeighbors().stream().filter(n -> isOwn(n.getUnit())).count()))
					.ifPresent(f -> {
						cc.addCommand(unit, f, CommandType.MOVE);
						busy.add(unit);
					});
		}
	}

	/** Artillery without a target creeps towards the enemy, but never next to an enemy fighter. */
	private void moveArtilleryIntoRange(CommandCenter cc, Unit artillery) {
		Field here = artillery.getDeployedOn();
		int current = distToEnemy(here);
		if (current <= 2) {
			return;
		}
		here.getNeighbors().stream()
				.filter(f -> f.getUnit() == null && attackThreat(f) == 0 && distToEnemy(f) < current
						&& distToEnemy(f) >= 2)
				.filter(f -> canDo(cc, artillery, f, CommandType.MOVE))
				.min(Comparator.comparingInt(this::distToEnemy))
				.ifPresent(f -> cc.addCommand(artillery, f, CommandType.MOVE));
	}

	/** Idle, safe units back up a neighbour that could lose a fight. */
	private void planSupports(CommandCenter cc, Set<Unit> busy) {
		Map<Unit, Integer> extra = new HashMap<>();
		for (Unit helper : units(player)) {
			Field from = helper.getDeployedOn();
			if (busy.contains(helper) || extra.containsKey(helper) || !isFighter(helper) || isOwnCity(from) || attackThreat(from) > 0 || underBombardThreat(from)) {
				continue;
			}
			from.getNeighbors().stream().map(Field::getUnit)
					.filter(u -> isOwn(u) && !busy.contains(u) || isOwn(u) && cc.getByUnit(u).commandType().isBombard())
					.filter(u -> {
						int defense = u.getUnitType().getStrength()
								+ (cc.getByUnit(u).commandType().isFortify() ? 1 : 0) + extra.getOrDefault(u, 0);
						return attackThreat(u.getDeployedOn()) >= defense;
					})
					.filter(u -> canDo(cc, helper, u.getDeployedOn(), CommandType.SUPPORT)).findFirst()
					.ifPresent(u -> {
						cc.addCommand(helper, u.getDeployedOn(), CommandType.SUPPORT);
						busy.add(helper);
						extra.merge(u, 1, Integer::sum);
					});
		}
	}

	// BOARD KNOWLEDGE (only positions, never the opponent's orders)

	/** Strongest attack the enemy can throw at field f: attacker strength plus supporters next to both fields. */
	int attackThreat(Field f) {
		int max = 0;
		for (Field from : f.getNeighbors()) {
			if (isEnemyFighter(from.getUnit())) {
				long supporters = from.getNeighbors().stream()
						.filter(n -> n != f && FieldUtil.adjacent(n, f) && isEnemyFighter(n.getUnit())).count();
				max = Math.max(max, from.getUnit().getUnitType().getStrength() + (int) supporters);
			}
		}
		return max;
	}

	private boolean underBombardThreat(Field f) {
		return units(enemy()).stream().anyMatch(e -> e.getUnitType() == UnitType.ARTILLERY
				&& dist(e.getDeployedOn(), f) <= 2
				|| e.getUnitType() == UnitType.HELICOPTER && dist(e.getDeployedOn(), f) <= 1);
	}

	private int distToEnemy(Field f) {
		return units(enemy()).stream().mapToInt(e -> dist(f, e.getDeployedOn())).min().orElse(Integer.MAX_VALUE);
	}

	private boolean canDo(CommandCenter cc, Unit unit, Field target, CommandType type) {
		return unit.getPossibleCommandTypes(cc, target).contains(type);
	}

	protected Player enemy() {
		return game.getOtherPlayer(player);
	}

	protected List<Unit> units(Player p) {
		return game.getBoard().getFields().stream().map(Field::getUnit).filter(u -> u != null && u.getPlayer() == p)
				.toList();
	}

	private boolean isOwn(Unit u) {
		return u != null && u.getPlayer() == player;
	}

	private static boolean isFighter(Unit u) {
		return u.getUnitType() != UnitType.ARTILLERY;
	}

	private boolean isOwnFighter(Unit u) {
		return isOwn(u) && isFighter(u);
	}

	private boolean isEnemyFighter(Unit u) {
		return u != null && u.getPlayer() != player && isFighter(u);
	}

	protected boolean isOwnCity(Field f) {
		return f.getStructure() != null && f.getStructure().getPlayer() == player;
	}

	protected boolean isEnemyCity(Field f) {
		return f.getStructure() != null && f.getStructure().getPlayer() != player;
	}

	private List<Field> ownCities() {
		return game.getBoard().getFields().stream().filter(this::isOwnCity).toList();
	}

	private List<Field> enemyCities() {
		return game.getBoard().getFields().stream().filter(this::isEnemyCity).toList();
	}

	/** Steps between two hexes, found once per start field by breadth-first search. */
	protected int dist(Field a, Field b) {
		if (distances == null) {
			distances = new HashMap<>();
		}
		return distances.computeIfAbsent(a, start -> {
			Map<Field, Integer> d = new HashMap<>(Map.of(start, 0));
			ArrayDeque<Field> queue = new ArrayDeque<>(List.of(start));
			while (!queue.isEmpty()) {
				Field f = queue.poll();
				for (Field n : f.getNeighbors()) {
					if (d.putIfAbsent(n, d.get(f) + 1) == null) {
						queue.add(n);
					}
				}
			}
			return d;
		}).get(b);
	}
}
