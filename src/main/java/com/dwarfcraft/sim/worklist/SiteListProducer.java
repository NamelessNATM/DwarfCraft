package com.dwarfcraft.sim.worklist;

import com.dwarfcraft.sim.id.SiteId;

import java.util.Collection;
import java.util.List;

/**
 * Fills the {@code site} list: the places in scope (§A3).
 *
 * <p>The simplest producer there is, and the one that shows the registry is not an actor mechanism
 * with a general name on it — a site has no standing, no category and no promotion, and it reaches
 * its stage through exactly the same seam a beast does.
 */
public enum SiteListProducer implements WorkListProducer<SiteId> {
	INSTANCE;

	@Override
	public WorkListKey<SiteId> produces() {
		return WorkListKeys.SITE;
	}

	@Override
	public Collection<SiteId> produce(WorkListScope scope, int year) {
		return List.copyOf(scope.sites());
	}
}
