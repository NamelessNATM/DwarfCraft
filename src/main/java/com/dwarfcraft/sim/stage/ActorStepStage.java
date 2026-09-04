package com.dwarfcraft.sim.stage;

import com.dwarfcraft.sim.ethics.Cultures;
import com.dwarfcraft.sim.figure.DeathCauses;
import com.dwarfcraft.sim.figure.Deeds;
import com.dwarfcraft.sim.figure.FigureBook;
import com.dwarfcraft.sim.figure.LinkKind;
import com.dwarfcraft.sim.figure.Relations;
import com.dwarfcraft.sim.id.CivId;
import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.worklist.WorkList;
import com.dwarfcraft.sim.worklist.WorkListKey;
import com.dwarfcraft.sim.worklist.WorkListKeys;

import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;

import java.util.List;

/**
 * The expensive stage (§A4 stage 8, §A7): what the actors of a year actually did.
 *
 * <p>Three things are live, and they are the three §A4 names: relationships, deeds, and §E3's
 * cultural drift. War, intrigue, relics and outcasts are deferred and are not smuggled in here as
 * special cases — a system that is not built is not a branch in this method.
 *
 * <p><b>It touches the work-lists and nothing else.</b> §A7's whole cost argument rests on the
 * expensive stage never walking the figure ledger: it steps {@code civ_actor}, {@code beast} and
 * {@code civ}, all of which are already built and already shuffled, so the year costs
 * {@code actors} rather than {@code figures}. The universal pass is what touches everybody, and it
 * is trivial.
 *
 * <p><b>Order is the shuffle's, and that matters here more than anywhere.</b> Relationships form
 * between neighbours in the list and beasts are hunted by whoever is drawn — so a stable order
 * would hand the same low-ordinal figures every friendship and every kill for three centuries
 * (§A5).
 */
public final class ActorStepStage implements Stage {
	public static final String NAME = "actor_step";

	/** Friends, or rivals — the two ways a pair of actors can end a year knowing each other. */
	public static final LinkKind FRIEND = LinkKind.FRIEND;

	public static final LinkKind RIVAL = LinkKind.RIVAL;

	/** One pair in this many meets in a way that lasts. */
	public static final int BOND_ODDS = 3;

	/** One beast in this many is hunted down in a given year. */
	public static final int HUNT_ODDS = 12;

	/** One culture in this many drifts on one trigger in a given year (§E3). */
	public static final int DRIFT_ODDS = 25;

	/** The lists this stage steps (§A3). */
	public static List<WorkListKey<?>> consumes() {
		return List.of(WorkListKeys.CIV, WorkListKeys.BEAST, WorkListKeys.CIV_ACTOR);
	}

	@Override
	public String name() {
		return NAME;
	}

	@Override
	public StagePhase phase() {
		return StagePhase.STEP;
	}

	@Override
	public void run(StageContext context) {
		relate(context);
		hunt(context);
		drift(context);
	}

	/**
	 * Bonds form between figures who are next to each other in this year's shuffled order.
	 *
	 * <p>Adjacency rather than every pair: all-pairs is {@code actors²} per year, which is the one
	 * shape §A7 rules out of the expensive stage. Because the order is reshuffled annually, over
	 * three centuries everybody is eventually adjacent to everybody — the web that builds is the
	 * same one, paid for linearly.
	 */
	private static void relate(StageContext context) {
		WorkList<FigureId> actors = context.lists().get(WorkListKeys.CIV_ACTOR);

		if (actors.size() < 2) {
			return;
		}

		Relations relations = context.scope().relations();
		RandomSource random = context.random();
		int year = context.year();
		List<FigureId> order = actors.members();

		for (int i = 0; i + 1 < order.size(); i++) {
			if (random.nextInt(BOND_ODDS) != 0) {
				continue;
			}

			relations.relate(order.get(i), random.nextBoolean() ? FRIEND : RIVAL,
					order.get(i + 1), year);
		}
	}

	/**
	 * A beast is put down by one of the civilized actors: a deed for the hunter, a death for the
	 * beast, dated to this year and caused by what actually happened (§A7.1).
	 *
	 * <p>The hunter is drawn rather than chosen on merit. §A6.3's reasoning applies to deeds as
	 * much as to placement — the world records who did it and lets later history explain why they
	 * were the one who could.
	 */
	private static void hunt(StageContext context) {
		WorkList<FigureId> beasts = context.lists().get(WorkListKeys.BEAST);
		WorkList<FigureId> heroes = context.lists().get(WorkListKeys.CIV_ACTOR);

		if (beasts.isEmpty() || heroes.isEmpty()) {
			return;
		}

		FigureBook book = context.scope().book();
		RandomSource random = context.random();
		int year = context.year();

		for (FigureId beast : beasts.members()) {
			if (random.nextInt(HUNT_ODDS) != 0) {
				continue;
			}

			FigureId hunter = heroes.members().get(random.nextInt(heroes.size()));
			book.recordDeath(beast, year, DeathCauses.SLAIN);

			// The same route as the aging pass's, at the other place a death is written (§5). A
			// beast belongs to nothing and so leaves no seat, and going through the route anyway is
			// what keeps that a fact about beasts rather than a rule this stage knows.
			SuccessionStep.died(beast, context);
			book.recordDeed(hunter, Deeds.SLEW_BEAST);
		}
	}

	/**
	 * A culture moves one step away from its civ's baseline (§E3).
	 *
	 * <p>Rare per year on purpose: cultural identity that moved often would be noise, and the point
	 * of the tier is that three centuries of rare small steps leave two cultures of one civilization
	 * holding visibly different opinions.
	 */
	private static void drift(StageContext context) {
		WorkList<CivId> civs = context.lists().get(WorkListKeys.CIV);

		if (civs.isEmpty()) {
			return;
		}

		Cultures cultures = context.scope().cultures();
		RandomSource random = context.random();
		int year = context.year();

		for (CivId civ : civs.members()) {
			if (random.nextInt(DRIFT_ODDS) == 0) {
				cultures.drift(civ, year, random);
			}
		}
	}
}
