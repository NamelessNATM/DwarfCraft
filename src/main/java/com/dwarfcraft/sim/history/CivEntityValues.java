package com.dwarfcraft.sim.history;

import com.dwarfcraft.sim.id.CivId;
import com.dwarfcraft.sim.id.DeityId;
import com.dwarfcraft.sim.id.EntityId;
import com.dwarfcraft.sim.id.GovernmentId;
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
 * <p>The switch is exhaustive rather than falling through. {@link EntityId} is sealed, so the day
 * another kind can be belonged to, this class stops compiling — which is where the work of teaching
 * the resolver about it should surface. A default arm returning empty would instead give every
 * member of that entity the values of nobody, correctly typed and quietly wrong.
 *
 * <p><b>That is not a hypothetical any more: the site government arrived and this is where it
 * landed.</b> Its arm answers empty, and unlike a default arm it says why — there is no store to
 * resolve a {@link GovernmentId} against. A government's block is on its own record, copied from its
 * parent at derivation because it is not a function of its own id (§S3.5.1), so the resolver's work
 * on the day the founding door commits governments to a ledger is one lookup and a field read, not a
 * second derivation. Nothing can reach this arm before then: a figure's primary-entity slot is
 * written by {@link CivFounder} alone and it writes a civilization.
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

			// Empty because there is nowhere to look, not because a government has no values — see
			// the class note. The block is on SiteGovernment; what is missing is the ledger holding
			// one, which lands with the founding door that mints them.
			case GovernmentId _ -> Optional.empty();

			// Empty because a god has no values, which is a different absence from the one above and
			// is why it gets its own arm rather than sharing that one. A Deity is an id and a name;
			// there is no block to find, in a store or by derivation, and a pantheon that grew one
			// would be inventing what a people believes out of a hash. Nothing reaches this arm
			// either — the primary-entity slot is written by CivFounder and it writes a civilization,
			// while a worshipper's tie to a god is a link and never an affiliation (§59.7).
			case DeityId _ -> Optional.empty();
		};
	}
}
