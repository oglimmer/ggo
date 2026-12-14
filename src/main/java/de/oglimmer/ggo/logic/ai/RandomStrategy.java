package de.oglimmer.ggo.logic.ai;

import java.io.Serializable;
import java.util.Comparator;
import java.util.Optional;

import de.oglimmer.ggo.logic.Field;
import de.oglimmer.ggo.logic.Game;
import de.oglimmer.ggo.logic.Player;
import de.oglimmer.ggo.logic.Unit;
import de.oglimmer.ggo.logic.UnitType;
import de.oglimmer.ggo.logic.battle.CommandType;
import de.oglimmer.ggo.logic.phase.CombatCommandPhase;
import de.oglimmer.ggo.logic.phase.DeployPhase;
import de.oglimmer.ggo.logic.phase.DraftPhase;
import lombok.AllArgsConstructor;

@AllArgsConstructor
public class RandomStrategy implements AiStrategy, Serializable {

	private Player player;

	private Game game;

	@Override
	public void draft() {
		DraftPhase draftPhase = (DraftPhase) game.getCurrentPhase();
		int cheapestUnit = UnitType.INFANTERY.getCost();
		while (player.getCredits() >= cheapestUnit) {
			UnitType ut = null;
			double rnd = Math.random();
			if (rnd < 0.2 && player.getCredits() >= UnitType.ARTILLERY.getCost()) {
				ut = UnitType.ARTILLERY;
			} else if (rnd < 0.4 && player.getCredits() >= UnitType.HELICOPTER.getCost()) {
				ut = UnitType.HELICOPTER;
			} else if (rnd < 0.5 && player.getCredits() >= UnitType.AIRBORNE.getCost()) {
				ut = UnitType.AIRBORNE;
			} else if (player.getCredits() >= UnitType.TANK.getCost()) {
				ut = UnitType.TANK;
			} else {
				ut = UnitType.INFANTERY;
			}
			draftPhase.draftUnit(player, ut);
		}
		draftPhase.playerDone(player);

	}

	@Override
	public void deploy() {
		Unit toDeploy = player.getUnitInHand().get(0);
		DeployPhase dp = (DeployPhase) game.getCurrentPhase();
		dp.execCmd(player, "selectHandCard", toDeploy.getId());
		// Choose a vacant hex in our own deployment zone, including on later turns.
		int column = toDeploy.getUnitType() == UnitType.ARTILLERY ? 6 : 5;
		int row = (int) (Math.random() * 10);
		Field toDeployField = dp.getDeployFields(player).stream()
				.min(Comparator.comparingInt(f -> 10 * Math.abs(f.getPos().x - column)
						+ Math.abs(f.getPos().y - row))).orElseThrow();
		dp.execCmd(player, "selectTargetField", toDeployField.getId());
	}

	@Override
	public void command() {
		CombatCommandPhase combatCommandPhase = (CombatCommandPhase) game.getCurrentPhase();
		var cc = combatCommandPhase.getCc();
		for (Field origin : game.getBoard().getFields()) {
			Unit unit = origin.getUnit();
			if (unit == null || unit.getPlayer() != player) continue;
			if (unit.getUnitType() == UnitType.ARTILLERY || unit.getUnitType() == UnitType.HELICOPTER) {
				Optional<Field> target = unit.getTargetableFields().stream()
						.max(Comparator.comparingInt(f -> f.getUnit().getUnitType().getCost()));
				if (target.isPresent()) {
					cc.addCommand(unit, target.get(), CommandType.BOMBARD);
					continue;
				}
			}
			if (origin.getPos().x == 0 && origin.getStructure() != null) continue;
			// Advance towards the closest opposing city, leaving blocked units fortified.
			int cityY = Math.min(8, 4 * Math.round(origin.getPos().y / 4f));
			origin.getNeighbors().stream()
					.filter(f -> f.getUnit() == null || f.getUnit().getPlayer() != player)
					.filter(f -> unit.getPossibleCommandTypes(cc, f).contains(CommandType.MOVE))
					.filter(f -> f.getPos().x < origin.getPos().x ||
							(f.getPos().x == origin.getPos().x && Math.abs(f.getPos().y - cityY) < Math.abs(origin.getPos().y - cityY)))
					.min(Comparator.comparingInt(f -> 2 * f.getPos().x + Math.abs(f.getPos().y - cityY)))
					.ifPresent(f -> cc.addCommand(unit, f, CommandType.MOVE));
		}
		combatCommandPhase.execDoneButton(player);
	}
}
