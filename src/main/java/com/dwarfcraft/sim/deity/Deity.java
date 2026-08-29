package com.dwarfcraft.sim.deity;

import com.dwarfcraft.sim.id.DeityId;
import com.dwarfcraft.sim.name.Name;

import java.util.Objects;

/**
 * One god of one civilization's pantheon: an id and a name, and nothing else (§59.7).
 *
 * <p><b>Two fields is the whole record, and the shortness is the point.</b> DF's god carries
 * spheres, a domain, a sex, a shape and a relationship graph with the rest of its pantheon; none of
 * those has a reader in this tree, and a field for each would be five fields nothing writes. What
 * the founder cohort needs is something to point a link at and something to render when it is
 * asked who a figure worships, which is exactly an id and a name.
 *
 * <p>Never stored. A pantheon is a pure function of the civilization it belongs to
 * ({@link Pantheon}), so a god is rebuilt on every read rather than persisted — the same posture a
 * civilization's value block takes (§S3.1.2), and for the same reason: what is written down is the
 * link that names the god, which is the half that cannot be recomputed.
 */
public record Deity(DeityId id, Name name) {
	public Deity {
		Objects.requireNonNull(id, "id");
		Objects.requireNonNull(name, "name");
	}

	@Override
	public String toString() {
		return "Deity[" + id.display() + ", " + name + "]";
	}
}
