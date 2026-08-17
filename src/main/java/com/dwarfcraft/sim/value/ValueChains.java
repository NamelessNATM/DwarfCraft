package com.dwarfcraft.sim.value;

import com.dwarfcraft.sim.id.EntityId;
import com.dwarfcraft.sim.id.FigureId;

import net.minecraft.resources.Identifier;

import java.util.Objects;
import java.util.Optional;

/**
 * Assembles §E4's chain for one figure, at the moment somebody asks (§E6).
 *
 * <p><b>Nothing built here is kept, and that is the entry point's whole job.</b> A chain is three
 * profiles and no route back to their owners, so it cannot notice that the figure in front of it was
 * reassigned or that the entity behind it changed. Held across either, it answers with an
 * affiliation the figure no longer has — silently, because a stale chain resolves exactly as well as
 * a fresh one. The defence is that the only supported way to obtain a chain rebuilds it, and no
 * field anywhere holds the result.
 *
 * <p>That is the same decision as the tongue being resolved at every render rather than at mint
 * (§S3.1.2), and for the same reason: a cache here outlives what it was derived from. DF caches this
 * and its cache is stale-capable by construction — a figure's stored values keep answering for an
 * entity they have left. If a later pass wants the cache back for cost, it invalidates explicitly
 * and says what it invalidates on; a memo discarded with the pass is already permitted by §E6 and is
 * not this.
 *
 * <p><b>The slot is read off the figure at the call.</b> The {@code primaryEntity} parameter is
 * whatever {@code Figure.primaryEntity} says right now — a caller that stored one earlier and passes
 * it here has moved the cache one frame up rather than avoided it.
 *
 * <h2>The culture tier is empty in every chain this builds</h2>
 *
 * <p>Nothing in the mod produces a cultural profile yet, so the tier is constructed empty and walked
 * through. That is the state the retired belief tier was retired for, and it is not the same case:
 * culture is a rung of the chain in DF and in §E4, drifting from the baseline over time (§E9.5),
 * while religion turned out to be an entity that belongs in the slot below. The tier stays, and what
 * it needs is a producer and the explicit decision §8's divergence table already owes it — not a
 * removal.
 */
public final class ValueChains {
	private ValueChains() {
	}

	/**
	 * The chain for a figure: their own profile, their culture, and whatever they belong to.
	 *
	 * @param primaryEntity the figure's slot as it reads at this instant, empty for anybody
	 *        affiliated with nothing — which is everybody, until something founds them
	 * @param entities the lookup for the tier below; {@link EntityValues#NONE} where the caller has
	 *        no entity records to resolve against
	 */
	public static ValueChain of(Values values, FigureId id, Identifier race, long worldSeed,
			Optional<EntityId> primaryEntity, EntityValues entities) {
		Objects.requireNonNull(values, "values");
		Objects.requireNonNull(id, "id");
		Objects.requireNonNull(race, "race");
		Objects.requireNonNull(primaryEntity, "primaryEntity");
		Objects.requireNonNull(entities, "entities");

		return new ValueChain(values, entityProfile(primaryEntity, entities),
				ValueProfile.empty(ValueTier.CULTURE),
				PersonalValues.derive(values, id, race, worldSeed));
	}

	/**
	 * What the slot resolves to now. An empty slot and a slot naming an entity the world has lost
	 * both give an empty tier: a figure inherits from what they belong to, and belonging to nothing
	 * and belonging to something that is gone are the same amount of inheritance.
	 */
	private static ValueProfile entityProfile(Optional<EntityId> primaryEntity,
			EntityValues entities) {
		return primaryEntity.flatMap(entities::valuesOf)
				.orElseGet(() -> ValueProfile.empty(ValueTier.ENTITY));
	}
}
