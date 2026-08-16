package com.dwarfcraft.sim.marriage;

import com.dwarfcraft.sim.figure.FigureBook;
import com.dwarfcraft.sim.figure.LinkKind;
import com.dwarfcraft.sim.figure.Relationship;
import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.SiteId;
import com.dwarfcraft.sim.worklist.WorkListKey;
import com.dwarfcraft.sim.worklist.WorkListKeys;
import com.dwarfcraft.sim.worklist.WorkListProducer;
import com.dwarfcraft.sim.worklist.WorkListScope;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Fills the {@code single} list: everyone alive who lives in a settlement this pass can see and
 * holds no spouse (§3.1, §A3).
 *
 * <p><b>The pool is drawn from sites, and that is a decision rather than an implementation.</b>
 * Membership is "a resident of a place in scope", so the beasts are absent because they have no
 * place — they were roused out of the wilds against no headcount (§A6.5) and carry no home site.
 * The alternative shape, walking the figure ledger and refusing anybody whose actor category is
 * beast, would produce the same list today and would be the weaker thing: a category check is a rule
 * somebody has to remember to keep correct as categories are added, and it would quietly start
 * marrying whatever the next uncategorised non-person turns out to be.
 *
 * <p><b>The spouse filter lives here, not in the gate.</b> DF's callers carry it and its gate does
 * not (§3.2), and the split is what makes it cheap: the whole store is walked once per year to
 * collect who is married, rather than each candidate being asked at the moment it is drawn. The pass
 * then draws from a pool that is already right.
 *
 * <p><b>A widow is single again</b> (§3.4). Only {@link LinkKind#SPOUSE} takes somebody out of this
 * list; {@link LinkKind#DECEASED_SPOUSE} is a marriage that has ended, and the survivor is eligible
 * — which is the whole of what keeps a two-century world from being nothing but widows.
 *
 * <p><b>Children stay in.</b> Adulthood is the gate's question, asked against the race's own
 * threshold (§3.2), and answering it twice in two places is how the two answers start disagreeing
 * about which year somebody grew up. What this list decides is who exists to be drawn; who may
 * marry is decided in exactly one place.
 */
public enum SingleListProducer implements WorkListProducer<Suitor> {
	INSTANCE;

	@Override
	public WorkListKey<Suitor> produces() {
		return WorkListKeys.SINGLE;
	}

	@Override
	public Collection<Suitor> produce(WorkListScope scope, int year) {
		Set<SiteId> inScope = new HashSet<>(scope.sites());

		if (inScope.isEmpty()) {
			// Nowhere to live, so nobody to draw. A region with no settlements has no marriages by
			// construction, which is the same answer the quota stage gives for the same reason.
			return List.of();
		}

		Set<FigureId> married = married(scope);
		List<Suitor> singles = new ArrayList<>();

		for (FigureBook.Life life : scope.book().living()) {
			Optional<SiteId> home = life.home();

			if (home.isEmpty() || !inScope.contains(home.get()) || married.contains(life.figure())) {
				continue;
			}

			singles.add(new Suitor(home.get(), life));
		}

		return List.copyOf(singles);
	}

	/**
	 * Everyone holding a live spouse link, from one walk of the store.
	 *
	 * <p>One walk and not a probe per figure: the scratch tier answers {@code of(figure)} by scanning
	 * every link it holds, so asking it once per living figure per year would cost figures × links in
	 * a pass that runs for three centuries. What this needs is the whole set anyway.
	 */
	private static Set<FigureId> married(WorkListScope scope) {
		Set<FigureId> married = new HashSet<>();

		for (Relationship bond : scope.relations().all()) {
			if (bond.kind() == LinkKind.SPOUSE) {
				married.add(bond.from());
				married.add(bond.to());
			}
		}

		return married;
	}
}
