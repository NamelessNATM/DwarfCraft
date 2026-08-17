package com.dwarfcraft.sim.stage;

import com.dwarfcraft.sim.figure.FigureBook;
import com.dwarfcraft.sim.figure.Relationship;
import com.dwarfcraft.sim.history.Civilization;
import com.dwarfcraft.sim.history.Incumbency;
import com.dwarfcraft.sim.history.Reign;
import com.dwarfcraft.sim.history.War;
import com.dwarfcraft.sim.history.WorldHistory;
import com.dwarfcraft.sim.id.CivId;
import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.worklist.WorkList;
import com.dwarfcraft.sim.worklist.WorkListKey;
import com.dwarfcraft.sim.worklist.WorkListKeys;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Checks the pass's own invariants before the year closes (§A4 stage 10, §A8.3).
 *
 * <p>DF validates entity diplomacy every year and hard-fails on self-referential state. A pass that
 * runs unattended for three hundred years on a worker thread should assert what it believes about
 * itself, because the alternative to failing in the year the invariant broke is discovering it in a
 * save nobody can reconstruct.
 *
 * <p><b>Every failure names the year it was detected in, which is not the year the state was
 * written.</b> A relationship dated to year 12 that first contradicts the book in year 40 reports
 * both, because "what broke" and "when we noticed" are different facts and only the second one
 * narrows down which pass wrote it.
 *
 * <p>What is checked here is what exists to check. The actor lists:
 *
 * <ul>
 * <li><b>An actor holds one standing.</b> A figure on two actor lists in one year would be stepped
 * twice, as two different kinds of thing, and the roster that backs the lists can only say one
 * (§A3) — so seeing both means a producer is inventing membership.
 * <li><b>Everyone stepped is in scope.</b> A figure on a list the scope does not contain is a
 * region acting on somebody it cannot see, which is how a region's history starts depending on
 * another region's residency.
 * <li><b>Every civilization stepped stood in this year.</b> Checked against the spans rather than
 * against whoever built the list (§A8.1), so a future producer that reads a "still standing" flag —
 * and therefore hands a year-40 pass the year-300 answer — fails here rather than dating a century
 * of local history against a world that had not happened yet.
 * </ul>
 *
 * <p>The relationships the actor step writes (§A4 stage 8):
 *
 * <ul>
 * <li><b>Both parties are in scope, whatever the kind.</b> Same reasoning as the actor lists, one
 * layer down: a bond to somebody the region cannot see is a region reaching into another's
 * residency, and it survives into the commit as a dangling half of a web. Marriage briefly looked
 * like the exception — a loosening was added for the two marriage kinds when one half of a pair was
 * drawn from a pool wider than the site — but §3.1a puts both draws in one settlement, so no pass
 * writes a marriage it cannot see both ends of, and a permission nothing uses is a hole waiting for
 * a caller.
 * <li><b>No bond is dated after the year running.</b> The relation book belongs to the scope that is
 * writing it and is only ever written forward, so a bond from a year this pass has not reached is
 * history written ahead of itself — the exact failure §A2 is shaped to prevent, seen from the
 * inside.
 * <li><b>Nobody befriends anyone before they were born.</b> Checked against the living, whose birth
 * years the book hands out for the universal pass anyway. The dead are not checked, because the book
 * hands out birth years for the living and a scan of the ledger for the rest is the shape §A7 rules
 * out — but they were checked in every year they lived, which is every year in which a bond of
 * theirs could still have been written.
 * </ul>
 *
 * <p>And the world's spans (§A8.1), which are small, always resident, and read by every region:
 *
 * <ul>
 * <li><b>A reign fits inside the civilization it ruled, and that civilization exists.</b> A reign
 * running past its civ's fall says somebody ruled nothing; a reign over an unknown civ is a
 * dangling reference that every later "who ruled in year N" resolves against.
 * <li><b>An office fits inside the civilization that declared it</b>, on the same terms and for a
 * sharper reason (§S3.6.1a). {@code WorldHistory}'s by-id queries gate on the civ's span, so a tenure
 * running past the fall would never be reported — it would simply stop being visible, which is a
 * record contradicting itself in a way nothing else in the tree would ever notice. This is the check
 * that makes the gate's silence provably an absence of work rather than a loss of state.
 * <li><b>A war fits inside both belligerents.</b> A civilization at war before it was founded or
 * after it fell is the same defect wearing a different record.
 * </ul>
 *
 * <p><b>The spans are not checked against the year being validated, and that is deliberate.</b>
 * Global history legitimately runs ahead of a region catching up: a region at year 40 holds the
 * world's spans out to 300 and asks them about 40 (§A8). Refusing a span dated later than this pass
 * would fail every catch-up in the world. What is checked is that the spans are consistent with
 * <em>each other</em>, which is true in every year regardless of who is asking.
 *
 * <p>Throwing rather than logging is the point: this is the fail-loudly discipline applied to the
 * one part of the system that runs with nobody watching.
 */
public final class ValidateStage implements Stage {
	public static final String NAME = "validate";

	private static final List<WorkListKey<FigureId>> ACTOR_LISTS =
			List.of(WorkListKeys.BEAST, WorkListKeys.CIV_ACTOR, WorkListKeys.PLOTTER);

	@Override
	public String name() {
		return NAME;
	}

	@Override
	public StagePhase phase() {
		return StagePhase.CLOSE;
	}

	@Override
	public void run(StageContext context) {
		Set<FigureId> inScope = new HashSet<>(context.scope().figures());
		checkCivilizations(context);
		checkActorStandings(context, inScope);
		checkRelationships(context, inScope);
		checkSpans(context);
	}

	private static void checkActorStandings(StageContext context, Set<FigureId> inScope) {
		YearLists lists = context.lists();
		Map<FigureId, WorkListKey<FigureId>> seen = new HashMap<>();

		for (WorkListKey<FigureId> key : ACTOR_LISTS) {
			if (!lists.has(key)) {
				continue;
			}

			WorkList<FigureId> actors = lists.get(key);

			for (FigureId actor : actors.members()) {
				WorkListKey<FigureId> other = seen.putIfAbsent(actor, key);

				if (other != null) {
					throw new IllegalStateException("figure " + actor.display() + " is on both "
							+ other + " and " + key + " in year " + context.year() + " for "
							+ context.scope().name() + "; a figure holds one actor standing (§A3)");
				}

				if (!inScope.contains(actor)) {
					throw new IllegalStateException("figure " + actor.display() + " is on " + key
							+ " in year " + context.year() + " but is not in scope "
							+ context.scope().name() + "; a pass steps what it can see (§A1)");
				}
			}
		}
	}

	private static void checkCivilizations(StageContext context) {
		if (!context.lists().has(WorkListKeys.CIV)) {
			return;
		}

		int year = context.year();

		for (CivId civ : context.lists().get(WorkListKeys.CIV).members()) {
			if (!context.scope().history().state().stoodIn(civ, year)) {
				throw new IllegalStateException("civilization " + civ.display() + " is on the civ "
						+ "list for year " + year + " in " + context.scope().name()
						+ " but its span says it did not stand then; world-scale state is read by "
						+ "year, never as a current value (§A8.1)");
			}
		}
	}

	private static void checkRelationships(StageContext context, Set<FigureId> inScope) {
		List<Relationship> bonds = context.scope().relations().all();

		if (bonds.isEmpty()) {
			return;
		}

		int year = context.year();
		String scope = context.scope().name();
		Map<FigureId, Integer> born = birthYears(context.scope().book());

		for (Relationship bond : bonds) {
			if (bond.since() > year) {
				throw new IllegalStateException("relationship " + bond + " is dated to year "
						+ bond.since() + ", detected in year " + year + " for " + scope
						+ "; a pass cannot have written a bond in a year it has not reached (§A2)");
			}

			checkReach(bond, inScope, year, scope);
			checkParty(bond, bond.from(), born, year, scope);
			checkParty(bond, bond.to(), born, year, scope);
		}
	}

	/**
	 * Both parties in scope, whatever the kind (§A8.3).
	 *
	 * <p>No kind is exempt. Marriage was, for exactly as long as one half of a pair came from a pool
	 * wider than the site; §3.1a draws both halves from one settlement, so the exemption bought
	 * nothing and is gone rather than left standing for whoever finds it later.
	 */
	private static void checkReach(Relationship bond, Set<FigureId> inScope, int year, String scope) {
		boolean from = inScope.contains(bond.from());
		boolean to = inScope.contains(bond.to());

		if (from && to) {
			return;
		}

		String absent = from ? bond.to().display()
				: to ? bond.from().display()
				: bond.from().display() + " and " + bond.to().display();

		throw new IllegalStateException("relationship " + bond + " involves " + absent
				+ ", not in scope " + scope + ", detected in year " + year + "; a pass relates people "
				+ "it can see, and a bond it cannot see both ends of commits as half a web (§A1)");
	}

	private static void checkParty(Relationship bond, FigureId party, Map<FigureId, Integer> born,
			int year, String scope) {
		// The book hands out birth years for the living, so a dead party has none here. Bounded: they
		// were checked in every year they lived, which is every year a bond of theirs could have been
		// written.
		Integer birthYear = born.get(party);

		if (birthYear != null && bond.since() < birthYear) {
			throw new IllegalStateException("relationship " + bond + " is dated to year "
					+ bond.since() + ", before figure " + party.display() + " was born in "
					+ birthYear + ", detected in year " + year + " for " + scope + " (§A8.3)");
		}
	}

	private static Map<FigureId, Integer> birthYears(FigureBook book) {
		Map<FigureId, Integer> born = new HashMap<>();

		for (FigureBook.Life life : book.living()) {
			born.put(life.figure(), life.birthYear());
		}

		return born;
	}

	private static void checkSpans(StageContext context) {
		WorldHistory history = context.scope().history().state();

		if (history.isEmpty()) {
			return;
		}

		int year = context.year();
		String scope = context.scope().name();

		for (Reign reign : history.reigns()) {
			Civilization civilization = civilizationOf(history, reign.civ(), "reign of "
					+ reign.ruler().display() + " " + reign.span(), year, scope);

			if (!civilization.span().containsAll(reign.span())) {
				throw new IllegalStateException("figure " + reign.ruler().display() + " reigned over "
						+ reign.civ().display() + " " + reign.span() + ", outside the years that "
						+ "civilization stood (" + civilization.span() + "), detected in year " + year
						+ " for " + scope + "; a reign is a span inside its civilization's (§A8.1)");
			}
		}

		for (Incumbency incumbency : history.incumbencies()) {
			Civilization civilization = civilizationOf(history, incumbency.civ(), "tenure of "
					+ incumbency.position() + " by " + incumbency.holder().display() + " "
					+ incumbency.span(), year, scope);

			if (!civilization.span().containsAll(incumbency.span())) {
				throw new IllegalStateException("figure " + incumbency.holder().display() + " held "
						+ incumbency.position() + " of " + incumbency.civ().display() + " "
						+ incumbency.span() + ", outside the years that civilization stood ("
						+ civilization.span() + "), detected in year " + year + " for " + scope
						+ "; an office is a span inside its civilization's (§A8.1, §S3.6.1a)");
			}
		}

		for (War war : history.wars()) {
			checkBelligerent(history, war, war.aggressor(), year, scope);
			checkBelligerent(history, war, war.defender(), year, scope);
		}
	}

	private static void checkBelligerent(WorldHistory history, War war, CivId civ, int year,
			String scope) {
		Civilization civilization = civilizationOf(history, civ, "war " + war.id().display() + " "
				+ war.span(), year, scope);

		if (!civilization.span().containsAll(war.span())) {
			throw new IllegalStateException("civilization " + civ.display() + " fought war "
					+ war.id().display() + " over " + war.span() + ", outside the years it stood ("
					+ civilization.span() + "), detected in year " + year + " for " + scope
					+ "; a war is a span inside both belligerents' (§A8.1)");
		}
	}

	private static Civilization civilizationOf(WorldHistory history, CivId civ, String what, int year,
			String scope) {
		Optional<Civilization> civilization = history.civilization(civ);

		if (civilization.isEmpty()) {
			throw new IllegalStateException(what + " names civilization " + civ.display()
					+ ", which is not in world history, detected in year " + year + " for " + scope
					+ "; a span that references nothing answers every later query with nothing (§A8.1)");
		}

		return civilization.get();
	}
}
