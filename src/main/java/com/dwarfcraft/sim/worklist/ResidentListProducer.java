package com.dwarfcraft.sim.worklist;

import com.dwarfcraft.sim.figure.FigureBook;
import com.dwarfcraft.sim.id.SiteId;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Fills the {@code resident} list: everyone alive who lives in a settlement this pass can see
 * (§4.2, §A3).
 *
 * <p><b>The whole membership rule is "alive, and lives somewhere in scope".</b> Everything else the
 * site sweep asks of a candidate — a spouse link that resolves, a spouse who is alive and male, and
 * the two of them at one settlement — is asked of the pair rather than of the person, and a pair is
 * not a thing a list can hold. So the enrolment rule lives in one place next to the sweep
 * ({@link com.dwarfcraft.sim.birth.BirthEnrolment}) and this list decides only who exists to be
 * enrolled.
 *
 * <p><b>Which is also why this is not the {@code single} list with the filter turned round.</b>
 * That list's membership is "unmarried", and inverting it would give the married and nothing else —
 * but the quota counts <em>tracked residents</em>, married or not (§4.1), so the sweep needs the
 * whole settlement and not half of it.
 *
 * <p><b>The dead are absent and there is nothing to remove.</b> Membership is rebuilt every year
 * from {@link FigureBook#living()} (§A3), so a figure who died last year is simply not produced
 * this year — which is the same mechanism that makes a widow reappear in the singles pool.
 */
public enum ResidentListProducer implements WorkListProducer<Resident> {
	INSTANCE;

	@Override
	public WorkListKey<Resident> produces() {
		return WorkListKeys.RESIDENT;
	}

	@Override
	public Collection<Resident> produce(WorkListScope scope, int year) {
		Set<SiteId> inScope = new HashSet<>(scope.sites());

		if (inScope.isEmpty()) {
			// Nowhere to live, so nobody to count and nobody to draw. A region with no settlements
			// has no births by construction, which is the same answer the quota stage gives for the
			// same reason.
			return List.of();
		}

		List<Resident> residents = new ArrayList<>();

		for (FigureBook.Life life : scope.book().living()) {
			Optional<SiteId> home = life.home();

			if (home.isEmpty() || !inScope.contains(home.get())) {
				continue;
			}

			residents.add(new Resident(home.get(), life));
		}

		return List.copyOf(residents);
	}
}
