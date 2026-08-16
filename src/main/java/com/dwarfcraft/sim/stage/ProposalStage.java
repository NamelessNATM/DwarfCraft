package com.dwarfcraft.sim.stage;

import com.dwarfcraft.sim.figure.Relations;
import com.dwarfcraft.sim.id.SiteId;
import com.dwarfcraft.sim.marriage.Betrothals;
import com.dwarfcraft.sim.marriage.CandidatePools;
import com.dwarfcraft.sim.marriage.MarriageGate;
import com.dwarfcraft.sim.marriage.PendingMarriage;
import com.dwarfcraft.sim.marriage.Suitor;
import com.dwarfcraft.sim.race.Races;
import com.dwarfcraft.sim.worklist.WorkList;
import com.dwarfcraft.sim.worklist.WorkListKey;
import com.dwarfcraft.sim.worklist.WorkListKeys;

import net.minecraft.util.RandomSource;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * A year of each site trying to make a match (§A4 stage 6c, §3.1).
 *
 * <p>Per site, roughly one year in three: draw two candidates who live there, run the gate, and — if
 * it passes — schedule the marriage for the coming year. Nothing is married here. What this stage
 * produces is a promise that the next pass re-validates from scratch, and the gap between the two
 * <em>is</em> the design (§3.1): a year is long enough for either party to die or to marry somebody
 * else, and DF lets that happen rather than reserving the pairing.
 *
 * <p><b>Both draws come off one site's slice of the {@code single} list</b> (§A3, §3.1a). DF's
 * candidate pools are fields of a site's own populace, bucketed by sex and by which sexes a figure
 * would marry; the pool the second draw reads is the union of <em>that site's</em> buckets, not a
 * world pool. Marriages are local, and the gate still compares no location at all (§3.2) because it
 * never has to — the scheduler cannot offer it two people from different places.
 *
 * <p><b>Which is what makes a marriage able to produce children.</b> §4.2 gates births on the couple
 * living at the same site and nothing here moves a spouse to their partner, so a world pool across
 * six hundred settlements would have made nearly every marriage cross-site and every one of them
 * barren — thousands of marriages and no children, with nothing in the birth sweep wrong.
 *
 * <p><b>The pool is bucketed before either draw</b> (§C7). {@link CandidatePools} sorts the site's
 * singles into DF's six fields — sex crossed with which sexes they would marry — and the second
 * draw reads the union of the buckets the first figure's can pair with. This is the scheduler
 * spending its one roll on a pair that could work; it is not where orientation is enforced. The
 * gate still derives both sexes and both orientations and still refuses on them, and the
 * finalisation re-runs it a year later with no pools involved.
 *
 * <p><b>The two draws are distinct by construction.</b> The second reads the compatible union with
 * the first removed rather than re-rolling until it differs, so a site of two produces the only pair
 * it has and the gate is never offered a figure against itself — which it throws on, because for it
 * that could only be a scheduler defect (§C2).
 *
 * <p><b>One attempt per site per year, and no re-rolls.</b> A draw that lands on somebody ineligible
 * is a year that site made no match, exactly as a copying draw that lands on a work the site already
 * holds is a year nobody copied anything ({@link PerSiteStage}). A stage that kept drawing until it
 * found a pair would marry off every settlement every year it could, which is a different system
 * wearing this one's odds.
 */
public final class ProposalStage implements Stage {
	public static final String NAME = "proposal";

	/** One year in this many, a site tries to make a match. */
	public static final int PROPOSAL_ODDS = 3;

	private final int proposalOdds;

	public ProposalStage() {
		this(PROPOSAL_ODDS);
	}

	/** The same stage at a different rate. Tuning, and what the tests vary (§A10). */
	public ProposalStage(int proposalOdds) {
		if (proposalOdds < 1) {
			throw new IllegalArgumentException("odds are one-in-n and n must be at least 1, got "
					+ proposalOdds);
		}

		this.proposalOdds = proposalOdds;
	}

	/** The lists this stage steps, which is what makes them get built (§A3). */
	public static List<WorkListKey<?>> consumes() {
		return List.of(WorkListKeys.SITE, WorkListKeys.SINGLE);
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
		WorkList<SiteId> sites = context.lists().get(WorkListKeys.SITE);
		WorkList<Suitor> singles = context.lists().get(WorkListKeys.SINGLE);

		if (sites.isEmpty() || singles.isEmpty()) {
			return;
		}

		// One grouping per year rather than a filter per site: a site's candidates are a slice of the
		// one list, and filtering it per site would cost sites × singles in a pass that runs for three
		// centuries.
		Map<SiteId, List<Suitor>> byHome = new HashMap<>();

		for (Suitor single : singles.members()) {
			byHome.computeIfAbsent(single.home(), site -> new ArrayList<>()).add(single);
		}

		Races races = context.scope().races();
		Relations links = context.scope().relations();
		Betrothals betrothals = context.scope().betrothals();
		RandomSource random = context.random();
		int year = context.year();

		for (SiteId site : sites.members()) {
			// Rolled before anything is looked up, so how many draws a year costs is a function of how
			// many places there are and not of who happens to live in them (§S5.3).
			if (random.nextInt(proposalOdds) != 0) {
				continue;
			}

			List<Suitor> locals = byHome.get(site);

			if (locals == null || locals.size() < 2) {
				// Everyone here is married, or a child of the wilds, or nobody lives here at all — and a
				// place with one single person in it has nobody to offer them.
				continue;
			}

			// Bucketed after the roll rather than while grouping: sex and orientation are derived,
			// so only the site-years that actually propose pay for the digests (§C7).
			Optional<CandidatePools.Match> match =
					CandidatePools.of(locals, races, year).draw(random);

			if (match.isEmpty()) {
				// Fewer than two of them would marry anybody, or the one drawn has nobody here they
				// and their partner would both have. A year that site made no match, as before.
				continue;
			}

			Suitor one = match.get().one();
			Suitor other = match.get().other();

			if (!MarriageGate.allows(one.life(), other.life(), races, links, year)) {
				continue;
			}

			betrothals.schedule(PendingMarriage.inTheComingYear(one.life().figure(),
					other.life().figure(), year));
		}
	}
}
