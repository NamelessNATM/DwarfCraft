package com.dwarfcraft.sim.value;

import com.dwarfcraft.sim.id.EntityId;

import java.util.Optional;

/**
 * What an entity holds, looked up by id at the moment it is asked (§E4).
 *
 * <p>One method, because the entity tier of §E4's chain is one question: given the id in a figure's
 * primary-entity slot, what does that thing care about. A civilization answers it out of
 * {@link CivValues}; a religion answers it out of whatever generator religions get; neither needs
 * the resolver to learn about it, which is the point of the id being the only thing that crosses
 * this boundary.
 *
 * <p><b>This exists so that {@code sim.value} stays a leaf.</b> Civilizations live in
 * {@code sim.history}, which reads this package already; an assembler here that held a
 * {@code WorldHistory} would close that loop and would also hard-code the one entity kind that
 * happens to exist. The implementation sits on the side that owns the records.
 *
 * <p>Empty is a legal answer and the ordinary one for a dangling reference: an entity the world no
 * longer has is a member inheriting nothing, not a load failure. §E6 promises resolution never
 * fails, and an implementation that threw on an unknown id would break that promise from outside.
 */
@FunctionalInterface
public interface EntityValues {
	/**
	 * A world where nothing can be belonged to. Not a stub for tests: it is the honest lookup for
	 * any caller resolving values before entities exist, and it makes every entity tier empty rather
	 * than absent.
	 */
	EntityValues NONE = entity -> Optional.empty();

	/**
	 * What {@code entity} holds, as a {@link ValueTier#ENTITY} profile, or empty if the world has no
	 * such entity.
	 *
	 * <p>Called on every chain assembly. Implementations resolve — they do not cache the profile
	 * against the id, because the entity behind it can change what it holds and the figure in front
	 * of it can stop pointing at it.
	 */
	Optional<ValueProfile> valuesOf(EntityId entity);
}
