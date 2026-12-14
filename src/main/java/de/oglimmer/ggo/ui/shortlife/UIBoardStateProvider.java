package de.oglimmer.ggo.ui.shortlife;

import java.io.Serializable;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import de.oglimmer.ggo.logic.Game;
import de.oglimmer.ggo.logic.Player;
import de.oglimmer.ggo.logic.PlayerAi;
import de.oglimmer.ggo.logic.phase.BasePhase;
import de.oglimmer.ggo.logic.phase.CombatCommandPhase;
import de.oglimmer.ggo.logic.phase.CombatDisplayPhase;
import de.oglimmer.ggo.logic.phase.DeployPhase;
import de.oglimmer.ggo.logic.phase.DraftPhase;
import de.oglimmer.ggo.logic.phase.TutorialDelegateBasePhase;
import de.oglimmer.ggo.logic.phase.TutorialDelegateEndPhase;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import lombok.ToString;

/**
 * Transforms the server-side model into client-side model
 */
@RequiredArgsConstructor
@ToString
public class UIBoardStateProvider implements Serializable {

	private static final long serialVersionUID = 1L;

	@NonNull
	private Player forPlayer;

	// Explicit HUD data keeps the client independent of message wording.
	public record Match(String phase, boolean tutorial, boolean solo, int turn, int turns,
			int round, int credits, int score, int opponentScore) {}

	public Match getMatch() {
		Game game = forPlayer.getGame();
		Player other = game.getOtherPlayer(forPlayer);
		BasePhase phase = game.getCurrentPhase();
		boolean tutorial = phase instanceof TutorialDelegateBasePhase;
		boolean complete = phase instanceof TutorialDelegateEndPhase;
		if (phase instanceof TutorialDelegateBasePhase step) phase = step.getDelegate();
		String name;
		int round = 0;
		if (complete) {
			name = "trained";
		} else if (phase instanceof DraftPhase) {
			name = "draft";
		} else if (phase instanceof DeployPhase) {
			name = "deploy";
		} else if (phase instanceof CombatCommandPhase orders) {
			name = "orders";
			round = orders.getCombatPhaseRoundCounter().getCurrentRound();
		} else if (phase instanceof CombatDisplayPhase review) {
			name = "review";
			round = review.getCombatPhaseRoundCounter().getCurrentRound();
		} else {
			name = "finished";
		}
		return new Match(name, tutorial, other instanceof PlayerAi, game.getTurn(), Game.TOTAL_TURNS,
				round, forPlayer.getCredits(), forPlayer.getScore(), other == null ? 0 : other.getScore());
	}

	public Map<String, UIField> getCorToFields() {
		return forPlayer.getGame().getBoard().getFields().stream().map(f -> new UIField(f, forPlayer))
				.collect(Collectors.toMap(UIField::getId, f -> f));
	}

	public Map<String, UIUnit> getIdToUnits() {
		Stream<UIUnit> units = forPlayer.getGame().getBoard().getFields().stream().filter(f -> f.getUnit() != null)
				.map(f -> new UIUnit(f.getUnit(), f.getPos().x, f.getPos().y, forPlayer));
		Stream<UIUnit> structures = forPlayer.getGame().getBoard().getFields().stream()
				.filter(f -> f.getStructure() != null).map(f -> new UIUnit(f.getStructure(),
						f.getStructure().getPlayer().getSide().toString(), f.getPos().x, f.getPos().y));
		return Stream.concat(units, structures).collect(Collectors.toMap(UIUnit::getId, u -> u));
	}

	public Map<String, UIHandItem> getIdToHanditems() {
		return forPlayer.getUnitInHand().stream().map(u -> new UIHandItem(u, forPlayer))
				.collect(Collectors.toMap(UIHandItem::getId, hi -> hi));
	}

	public Map<String, UIButton> getIdToButtons() {
		return forPlayer.getGame().getCurrentPhase().getButtons(forPlayer).stream()
				.collect(Collectors.toMap(UIButton::getId, b -> b));
	}

	public Boolean isShowCoordinates() {
		return forPlayer.getGame().getCurrentPhase().isShowCoordinates();
	}
}
