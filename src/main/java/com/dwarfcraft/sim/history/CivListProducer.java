package com.dwarfcraft.sim.history;

import com.dwarfcraft.sim.id.CivId;
import com.dwarfcraft.sim.worklist.WorkListKey;
import com.dwarfcraft.sim.worklist.WorkListKeys;
import com.dwarfcraft.sim.worklist.WorkListProducer;
import com.dwarfcraft.sim.worklist.WorkListScope;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/**
 * Fills the {@code civ} list: the civilizations standing in this year (§A3, §A8).
 *
 * <p>This is what A1's declared-but-empty {@code civ} slot was waiting for, and it arrives as a
 * registration: no stage changed, no ordering moved, and the key's member type went from "some
 * simulation id" to {@link CivId} in one line — which the compiler could check precisely because
 * nothing had used it yet.
 *
 * <p><b>The year filter is the point.</b> A region catching up at year 40 gets the civilizations
 * that stood in year 40, including ones that have since fallen and excluding ones not yet founded.
 * Reading a "still standing" flag would give it the year-300 answer and quietly date three
 * centuries of local history against a world that had not happened yet (§A8.1).
 */
public enum CivListProducer implements WorkListProducer<CivId> {
	INSTANCE;

	@Override
	public WorkListKey<CivId> produces() {
		return WorkListKeys.CIV;
	}

	@Override
	public Collection<CivId> produce(WorkListScope scope, int year) {
		List<Civilization> standing = scope.history().state().civilizationsIn(year);
		List<CivId> ids = new ArrayList<>(standing.size());

		for (Civilization civilization : standing) {
			ids.add(civilization.id());
		}

		return ids;
	}
}
