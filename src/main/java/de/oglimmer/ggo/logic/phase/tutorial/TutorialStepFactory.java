package de.oglimmer.ggo.logic.phase.tutorial;

import java.lang.reflect.InvocationTargetException;
import java.util.function.Consumer;

import de.oglimmer.ggo.logic.Field;
import de.oglimmer.ggo.logic.Game;
import de.oglimmer.ggo.logic.Player;
import de.oglimmer.ggo.logic.UnitType;
import de.oglimmer.ggo.logic.phase.BasePhase;
import de.oglimmer.ggo.logic.phase.DraftPhase;
import de.oglimmer.ggo.logic.phase.TutorialDelegateBasePhase;
import de.oglimmer.ggo.logic.phase.TutorialDelegateCodeExecPhase;
import de.oglimmer.ggo.logic.phase.TutorialDelegateCombatPhase;
import de.oglimmer.ggo.logic.phase.TutorialDelegateDeployPhase;
import de.oglimmer.ggo.logic.phase.TutorialDelegateDraftPhase;
import de.oglimmer.ggo.logic.phase.TutorialDelegateEndPhase;
import de.oglimmer.ggo.logic.phase.TutorialDelegateTextPhase;
import lombok.Getter;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import lombok.Setter;
import lombok.SneakyThrows;

public class TutorialStepFactory {

	public TutorialDelegateBasePhase build(Game game) {

		return new Builder(game)

				/* Some texts at the beginning */

				.newPhase(TextBuilder.class)
				.setTitle("Welcome, Commander. Learn the game by playing one turn. Choose Done to advance. The field manual is always available above.")
				.setHideScore(true).setHideInfo(true).end()

				.newPhase(TextBuilder.class)
				.setTitle("Score the most points over five turns to win. Each turn starts with a draft, followed by deployment and three rounds of combat. Choose Done to begin.")
				.setHideScore(true).setHideInfo(true).end()

				/* Draft */

				.newPhase(DraftBuilder.class)
				.setTitle("You earn 1,000 credits each turn. Unspent credits carry over. Recruit an infantry unit for 100 credits.")
				.setUnitType(UnitType.INFANTERY).end()

				.newPhase(DraftBuilder.class)
				.setTitle("Your infantry is in reserve. Recruit a tank for 250 credits. It has twice the strength of infantry.")
				.setUnitType(UnitType.TANK).end()

				.newPhase(DraftBuilder.class)
				.setTitle("Recruit a helicopter. It can bombard an enemy one hex away.")
				.setUnitType(UnitType.HELICOPTER).end()

				.newPhase(DraftBuilder.class)
				.setTitle("Recruit artillery. It has zero base strength but can bombard enemies up to two hexes away.")
				.setUnitType(UnitType.ARTILLERY).end()

				.newPhase(TextBuilder.class).setTitle("You have 50 credits left. Choose Done to finish your draft.")
				.end()

				.newPhase(CodeExecBuilder.class).exec(() -> {
					BasePhase currentPhase = game.getCurrentPhase();
					Player opponent = game.getPlayers().get(1);
					currentPhase.execCmd(opponent, "button", "buy" + UnitType.INFANTERY);
					currentPhase.execCmd(opponent, "button", "buy" + UnitType.TANK);
					currentPhase.execCmd(opponent, "button", "buy" + UnitType.HELICOPTER);

					currentPhase.execCmd(opponent, "button", "doneButton");
				}).end()

				/* Deploy */

				.newPhase(CodeExecBuilder.class).exec(() -> {
					Player opponent = game.getPlayers().get(1);
					game.getCurrentPhase().execCmd(opponent, "selectHandCard", opponent.getUnitInHand().get(0).getId());
					game.getCurrentPhase().execCmd(opponent, "selectTargetField", "5:5");
				}).end()

				.newPhase(DeployBuilder.class)
				.setTitle("Your opponent had more credits left, so they deployed first. Take turns placing one unit at a time. Select your infantry from the reserves.")
				.setUnitType(UnitType.INFANTERY).end()

				.newPhase(DeployBuilder.class)
				.setTitle("Normally you can deploy anywhere on your half. For this exercise, place your infantry on the highlighted hex beside the enemy infantry.")
				.setField(game.getBoard().getField("4:5")).end()

				.newPhase(TextBuilder.class)
				.setTitle("Your opponent gets the next deployment. Choose Done to see their move.").end()

				.newPhase(CodeExecBuilder.class).exec(() -> {
					Player opponent = game.getPlayers().get(1);
					game.getCurrentPhase().execCmd(opponent, "selectHandCard", opponent.getUnitInHand().get(0).getId());
					game.getCurrentPhase().execCmd(opponent, "selectTargetField", "5:4");
				}).end()

				.newPhase(DeployBuilder.class)
				.setTitle("A red tank has joined the enemy infantry. Select your tank from the reserves.")
				.setUnitType(UnitType.TANK).end()

				.newPhase(DeployBuilder.class).setTitle("Deploy your tank on the highlighted hex.")
				.setField(game.getBoard().getField("4:4")).end()

				.newPhase(CodeExecBuilder.class).exec(() -> {
					Player opponent = game.getPlayers().get(1);
					game.getCurrentPhase().execCmd(opponent, "selectHandCard", opponent.getUnitInHand().get(0).getId());
					game.getCurrentPhase().execCmd(opponent, "selectTargetField", "5:3");
				}).end()

				.newPhase(DeployBuilder.class).setTitle("Select your helicopter from the reserves.").setUnitType(UnitType.HELICOPTER)
				.end()

				.newPhase(DeployBuilder.class).setTitle("Deploy your helicopter on the highlighted hex.")
				.setField(game.getBoard().getField("4:3")).end()

				.newPhase(DeployBuilder.class)
				.setTitle("Your opponent is out of reserves. Select your artillery.")
				.setUnitType(UnitType.ARTILLERY).end()

				.newPhase(DeployBuilder.class).setTitle("Deploy your artillery on the highlighted hex.")
				.setField(game.getBoard().getField("3:5")).end()

				/* Combat */

				/* --round:1 */

				.newPhase(CombatBuilder.class)
				.setTitle("Each combat round gives every unit one order. Both sides plan in secret and reveal orders together. Select your infantry on the map.")
				.setUnit(game.getBoard().getField("4:5")).end()

				.newPhase(CombatBuilder.class)
				.setTitle("Select the highlighted enemy infantry to move into its hex.")
				.setField(game.getBoard().getField("5:5")).end()

				.newPhase(TextBuilder.class)
				.setTitle("A red arrow marks a move. Units marked F fortify for +1 defense. Choose Done to reveal the opposing orders.")
				.end()

				.newPhase(CodeExecBuilder.class).exec(() -> {
					Player opponent = game.getPlayers().get(1);
					BasePhase currentPhase = game.getCurrentPhase();
					currentPhase.execCmd(opponent, "selectUnit", game.getBoard().getField("5:5").getUnit().getId());
					currentPhase.execCmd(opponent, "selectTargetField", "4:5");

					currentPhase.execCmd(opponent, "button", "doneButton");
				}).end()

				.newPhase(TextBuilder.class)
				.setTitle("The two infantry units are crossing paths. They fight even though they are moving to different hexes. Their strengths match, so both fall. Choose Done to resolve the round.")
				.end()

				.newPhase(CodeExecBuilder.class).exec(() -> {
					Player opponent = game.getPlayers().get(1);
					BasePhase currentPhase = game.getCurrentPhase();
					currentPhase.execCmd(opponent, "button", "doneButton");
				}).end()

				/* --round:2 */

				.newPhase(CombatBuilder.class)
				.setTitle("Each side earned 10 points for a moving attack. In round two, try a bombardment worth 5 points. Select your artillery.")
				.setUnit(game.getBoard().getField("3:5")).end()

				.newPhase(CombatBuilder.class)
				.setTitle("Select the enemy tank two hexes away. A bombard kills any unit that does not fortify this round.")
				.setField(game.getBoard().getField("5:4")).end()

				.newPhase(CodeExecBuilder.class).exec(() -> {
					Player opponent = game.getPlayers().get(1);
					BasePhase currentPhase = game.getCurrentPhase();
					currentPhase.execCmd(opponent, "selectUnit", game.getBoard().getField("5:4").getUnit().getId());
					currentPhase.execCmd(opponent, "selectTargetField", "5:3");
					currentPhase.execCmd(game.getPlayers().get(0), "button", "doneButton");
					currentPhase.execCmd(opponent, "button", "doneButton");
				}).end()

				.newPhase(TextBuilder.class)
				.setTitle("The enemy tank supports its helicopter, so it is not fortified. Your bombard removes it. Choose Done to resolve this round.")
				.end()

				.newPhase(CodeExecBuilder.class).exec(() -> {
					Player opponent = game.getPlayers().get(1);
					BasePhase currentPhase = game.getCurrentPhase();
					currentPhase.execCmd(opponent, "button", "doneButton");
				}).end()

				/* --round:3 */

				.newPhase(CombatBuilder.class)
				.setTitle("In round three, try support. Any unit except artillery can give an adjacent ally +1 strength. Select your tank.")
				.setUnit(game.getBoard().getField("4:4")).end()

				.newPhase(CombatBuilder.class)
				.setTitle("Select your helicopter to support it. With support and fortification, its strength rises to three.")
				.setField(game.getBoard().getField("4:3")).end()

				.newPhase(CodeExecBuilder.class).exec(() -> {
					Player opponent = game.getPlayers().get(1);
					BasePhase currentPhase = game.getCurrentPhase();
					currentPhase.execCmd(opponent, "selectUnit", game.getBoard().getField("5:3").getUnit().getId());
					currentPhase.execCmd(opponent, "selectTargetField", "4:3");
					currentPhase.execCmd(opponent, "selectModalDialog", "BOMBARD");

					game.getCurrentPhase().execCmd(game.getPlayers().get(0), "button", "doneButton");
					game.getCurrentPhase().execCmd(game.getPlayers().get(1), "button", "doneButton");
				}).end()

				.newPhase(TextBuilder.class)
				.setTitle("The enemy helicopter chose bombardment. Your helicopter stays fortified, so it survives. Choose Done to finish the turn.")
				.end()

				.newPhase(CodeExecBuilder.class).exec(() -> {
					Player opponent = game.getPlayers().get(1);
					BasePhase currentPhase = game.getCurrentPhase();
					currentPhase.execCmd(opponent, "button", "doneButton");
				}).end()

				/* Draft */

				.newPhase(EndBuilder.class)
				.setTitle("Training complete. Each enemy city occupied at the end of a turn earns 25 points. Aim for the highest score after five turns.")
				.end()

				.newPhase(EndBuilder.class).setTitle("NEVER REACHABLE.").end()

				.getFirst();
	}

}

@RequiredArgsConstructor
abstract class BaseBuilder<T extends BaseBuilder<?>> {

	@Getter
	@NonNull
	private Builder build;

	private String title;

	@SuppressWarnings("unchecked")
	public T setTitle(String title) {
		this.title = title;
		return (T) this;
	}

	public Builder end() {
		return endIntern();
	}

	abstract protected <M extends TutorialDelegateBasePhase> Builder endIntern();

	@SneakyThrows
	protected <M extends TutorialDelegateBasePhase> Builder endIntern(Class<M> clazz, Consumer<M> cons) {
		M tutorialPhase = clazz.getConstructor(Game.class).newInstance(build.getGame());

		if (build.getFirst() == null) {
			build.setFirst(tutorialPhase);
		}
		if (build.getLast() != null) {
			build.getLast().setNextPhase(tutorialPhase);
		}

		tutorialPhase.setTitle(title);

		if (cons != null) {
			cons.accept(tutorialPhase);
		}

		build.setLast(tutorialPhase);
		return build;
	}

}

class TextBuilder extends BaseBuilder<TextBuilder> {

	private boolean hideScore;
	private boolean hideInfo;

	public TextBuilder(Builder build) {
		super(build);
	}

	public TextBuilder setHideScore(boolean hideScore) {
		this.hideScore = hideScore;
		return this;
	}

	public TextBuilder setHideInfo(boolean hideInfo) {
		this.hideInfo = hideInfo;
		return this;
	}

	@Override
	protected <M extends TutorialDelegateBasePhase> Builder endIntern() {
		return endIntern(TutorialDelegateTextPhase.class, p -> {
			p.setHideScore(this.hideScore);
			p.setHideInfo(this.hideInfo);
		});
	}

}

class DraftBuilder extends BaseBuilder<DraftBuilder> {

	private UnitType unitType;

	public DraftBuilder(Builder build) {
		super(build);
	}

	public DraftBuilder setUnitType(UnitType unitType) {
		this.unitType = unitType;
		return this;
	}

	@Override
	protected <M extends TutorialDelegateBasePhase> Builder endIntern() {
		return endIntern(TutorialDelegateDraftPhase.class, p -> {
			p.setUnitType(this.unitType);
		});
	}

}

class DeployBuilder extends BaseBuilder<DeployBuilder> {

	private UnitType unitType;
	private Field field;

	public DeployBuilder(Builder build) {
		super(build);
	}

	public DeployBuilder setField(Field field) {
		this.field = field;
		return this;
	}

	public DeployBuilder setUnitType(UnitType unitType) {
		this.unitType = unitType;
		return this;
	}

	@Override
	protected <M extends TutorialDelegateBasePhase> Builder endIntern() {
		return endIntern(TutorialDelegateDeployPhase.class, p -> {
			p.setUnitType(this.unitType);
			p.setField(this.field);
		});
	}

}

class CombatBuilder extends BaseBuilder<CombatBuilder> {

	private Field unit;
	private Field field;

	public CombatBuilder(Builder build) {
		super(build);
	}

	public CombatBuilder setField(Field field) {
		this.field = field;
		return this;
	}

	public CombatBuilder setUnit(Field unit) {
		this.unit = unit;
		return this;
	}

	@Override
	protected <M extends TutorialDelegateBasePhase> Builder endIntern() {
		return endIntern(TutorialDelegateCombatPhase.class, p -> {
			p.setUnit(this.unit);
			p.setField(this.field);
		});
	}

}

class EndBuilder extends BaseBuilder<EndBuilder> {

	public EndBuilder(Builder build) {
		super(build);
	}

	@Override
	protected <M extends TutorialDelegateBasePhase> Builder endIntern() {
		return endIntern(TutorialDelegateEndPhase.class, null);
	}

}

class CodeExecBuilder extends BaseBuilder<CodeExecBuilder> {

	private Runnable execCode;

	public CodeExecBuilder(Builder build) {
		super(build);
	}

	public CodeExecBuilder exec(Runnable execCode) {
		this.execCode = execCode;
		return this;
	}

	@Override
	protected <M extends TutorialDelegateBasePhase> Builder endIntern() {
		return endIntern(TutorialDelegateCodeExecPhase.class, p -> {
			p.setExecCode(execCode);
		});
	}
}

@RequiredArgsConstructor
class Builder {

	@NonNull
	@Getter
	private Game game;

	@Setter
	@Getter
	private TutorialDelegateBasePhase first;

	@Setter
	@Getter
	private TutorialDelegateBasePhase last;

	public <T extends BaseBuilder<?>> T newPhase(Class<T> clazz) {
		try {
			return clazz.getConstructor(Builder.class).newInstance(this);
		} catch (InstantiationException | IllegalAccessException | IllegalArgumentException | InvocationTargetException
				| NoSuchMethodException | SecurityException e) {
			throw new RuntimeException(e);
		}
	}

}
