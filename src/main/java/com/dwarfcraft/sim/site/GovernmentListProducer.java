package com.dwarfcraft.sim.site;

import com.dwarfcraft.sim.id.GovernmentId;
import com.dwarfcraft.sim.worklist.WorkListKey;
import com.dwarfcraft.sim.worklist.WorkListKeys;
import com.dwarfcraft.sim.worklist.WorkListProducer;
import com.dwarfcraft.sim.worklist.WorkListScope;

import java.util.Collection;

/**
 * Fills the {@code government} list: the site governments in scope (§A3, §S3.5).
 *
 * <p><b>No year filter, and its absence is the honest shape rather than an oversight.</b> A
 * civilization carries a span and is listed by the years it stood ({@code CivListProducer}); a
 * government carries none — {@link SiteGovernment} is a template pointer, a race, a value block and
 * a roster, and nothing in it records when the site was founded or when it was abandoned. So the
 * list is what the scope holds, and the day a government gains a span this producer gains the same
 * dated read the civ list has, in one line.
 *
 * <p>Empty in every shipped world: no store commits a government yet, so the list is built and its
 * step iterates nothing. That is what makes registering it additive — it is appended last, so it is
 * shuffled after every list that already existed and none of their permutations move (§S7.7).
 */
public enum GovernmentListProducer implements WorkListProducer<GovernmentId> {
	INSTANCE;

	@Override
	public WorkListKey<GovernmentId> produces() {
		return WorkListKeys.GOVERNMENT;
	}

	@Override
	public Collection<GovernmentId> produce(WorkListScope scope, int year) {
		return scope.governments();
	}
}
