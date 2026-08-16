package com.dwarfcraft.sim.stage;

import com.dwarfcraft.sim.birth.BirthEnrolment;
import com.dwarfcraft.sim.birth.BirthQuota;
import com.dwarfcraft.sim.birth.Conceptions;
import com.dwarfcraft.sim.birth.Expectant;
import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.SiteId;
import com.dwarfcraft.sim.population.Settlements;
import com.dwarfcraft.sim.race.Races;
import com.dwarfcraft.sim.worklist.Resident;
import com.dwarfcraft.sim.worklist.WorkList;
import com.dwarfcraft.sim.worklist.WorkListKey;
import com.dwarfcraft.sim.worklist.WorkListKeys;

import net.minecraft.util.RandomSource;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * A year of each site deciding how many children it wants and booking them (§A4 stage 6e, §4).
 *
 * <p><b>Births are swept, not polled.</b> Nothing here walks the figure ledger looking for fertile
 * couples: a per-site quota is turned into a small number of bookings, and the per-couple work
 * happens when a booking is drained a year later (§4.3). What the stage costs a site is its own
 * quota in draws, however many people live there.
 *
 * <p><b>The quota is a target, not a rate</b> (§4.1). Capacity minus the people already tracked
 * there, floored at zero — so birth pressure is a function of how developed a place is, and it is
 * self-limiting without a cooldown to tune: as tracked residents accumulate, the wanted count falls
 * to zero on its own. {@link BirthQuota} states it; this stage only asks.
 *
 * <p><b>The pool is rebuilt from scratch every pass and is never persisted</b> (§4.2). There is no
 * membership to keep in sync and nothing to remove from: the pool is what this year's residents,
 * this year's spouse links and this year's addresses amount to. A woman who was widowed, moved, or
 * died since last year is simply not in it, and nothing had to notice.
 *
 * <p><b>Grouped once per year rather than filtered per site.</b> A site's candidates are a slice of
 * the one {@code resident} list, and filtering it per site would cost sites × residents in a pass
 * that runs for three centuries — the same reason the proposal groups (§S5.3). That walk is what
 * scales with population; everything after it scales with the quota.
 *
 * <p><b>Draws are uniform and without replacement.</b> A drawn candidate is taken out of the pool,
 * so a site short of candidates books every one of them once rather than booking one woman its whole
 * quota — the pool is exhausted, not re-rolled against.
 *
 * <p><b>A booking is not a pregnancy and reserves nobody</b> (§4.3). Nothing filters the pool on who
 * is already booked: the store is keyed by the mother, so a woman booked last year and drawn again
 * this year keeps her first booking, exactly as a pending match keeps its first (§3.1). Every hop —
 * booked, conceived, born — re-runs the eligibility test rather than trusting the one before it,
 * which is what makes the deferral safe.
 */
public final class BirthSweepStage implements Stage {
	public static final String NAME = "birth_sweep";

	private final BirthQuota quota;

	public BirthSweepStage() {
		this(BirthQuota.STANDARD);
	}

	/** The same stage against a different ceiling. Tuning, and what the tests vary (§A10). */
	public BirthSweepStage(BirthQuota quota) {
		this.quota = Objects.requireNonNull(quota, "quota");
	}

	/** The lists this stage steps, which is what makes them get built (§A3). */
	public static List<WorkListKey<?>> consumes() {
		return List.of(WorkListKeys.SITE, WorkListKeys.RESIDENT);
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
		WorkList<Resident> residents = context.lists().get(WorkListKeys.RESIDENT);

		if (sites.isEmpty() || residents.isEmpty()) {
			return;
		}

		Races races = context.scope().races();
		Settlements settlements = context.scope().settlements();
		Conceptions conceptions = context.scope().conceptions();
		RandomSource random = context.random();
		int year = context.year();

		// One walk for both halves of the quota's arithmetic and for every site's pool. The husband
		// index is what makes "he is alive and lives here" a lookup rather than a search, and the
		// spouse index behind it is one walk of the link store rather than a probe per resident.
		Map<FigureId, Resident> byFigure = new HashMap<>();
		Map<SiteId, Integer> tracked = new HashMap<>();

		for (Resident resident : residents.members()) {
			byFigure.put(resident.life().figure(), resident);
			tracked.merge(resident.home(), 1, Integer::sum);
		}

		Map<FigureId, FigureId> spouses = BirthEnrolment.spouses(context.scope().relations());
		Map<SiteId, List<Expectant>> pools = new HashMap<>();

		for (Resident resident : residents.members()) {
			Optional<Expectant> enrolled = BirthEnrolment.enrol(resident, spouses, byFigure, races);

			enrolled.ifPresent(candidate -> pools
					.computeIfAbsent(candidate.home(), site -> new ArrayList<>())
					.add(candidate));
		}

		for (SiteId site : sites.members()) {
			int wanted = quota.wantedAt(settlements.capacity(site),
					tracked.getOrDefault(site, 0));

			if (wanted == 0) {
				// Full, or over — a site that has accumulated its capacity in tracked people wants
				// nobody, which is the whole of §4.1's self-limiting half and needs no cooldown.
				continue;
			}

			List<Expectant> pool = pools.get(site);

			if (pool == null) {
				// Nobody here is married to somebody who lives here, which is most settlements for
				// most of a young world's history. Not an error and not a shortfall to report.
				continue;
			}

			// Drawn out of a copy: the pool is this pass's and the members are values, but a draw
			// that shortened the map's own list would leave the next year's grouping to rebuild what
			// this one consumed — and would make a site's pool depend on the order sites were swept.
			List<Expectant> drawable = new ArrayList<>(pool);

			for (int drawn = 0; drawn < wanted && !drawable.isEmpty(); drawn++) {
				// Uniform over who is left, and without replacement: a site whose pool is smaller
				// than its quota books everybody once rather than booking one woman repeatedly.
				Expectant candidate = drawable.remove(random.nextInt(drawable.size()));

				conceptions.book(candidate.bookedIn(year));
			}
		}
	}
}
