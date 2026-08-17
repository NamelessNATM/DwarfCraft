package com.dwarfcraft.sim.history;

import com.dwarfcraft.sim.id.CivId;
import com.dwarfcraft.sim.id.EntityId;
import com.dwarfcraft.sim.race.CivTemplates;
import com.dwarfcraft.sim.value.EntityValues;
import com.dwarfcraft.sim.value.ValueProfile;
import com.dwarfcraft.sim.value.Values;

import java.util.Objects;
import java.util.Optional;

/**
 * The entity tier of §E4's chain as this build can fill it: out of the civilization a figure's
 * primary-entity slot names.
 *
 * <p>One kind, and the switch says so exhaustively rather than falling through. {@link EntityId} is
 * sealed, so the day a religion can be belonged to, this class stops compiling — which is where the
 * work of teaching the resolver about it should surface. A default arm returning empty would instead
 * give every member of that religion the values of nobody, correctly typed and quietly wrong.
 *
 * <p>Holds the history, the value table and the template table, all of which the caller already has,
 * and derives per call: a civilization's block is a function of its id (§S3.1.2), so there is nothing
 * here worth keeping and something to lose by keeping it — see
 * {@link com.dwarfcraft.sim.value.ValueChains}. A civ the world has lost, or whose template the pack
 * has dropped, resolves to nothing rather than failing (§S3.6.3).
 */
public record CivEntityValues(WorldHistory history, Values values, CivTemplates templates)
		implements EntityValues {
	public CivEntityValues {
		Objects.requireNonNull(history, "history");
		Objects.requireNonNull(values, "values");
		Objects.requireNonNull(templates, "templates");
	}

	@Override
	public Optional<ValueProfile> valuesOf(EntityId entity) {
		Objects.requireNonNull(entity, "entity");

		return switch (entity) {
			case CivId civ -> history.civilization(civ).map(found -> found.values(values, templates));
		};
	}
}
