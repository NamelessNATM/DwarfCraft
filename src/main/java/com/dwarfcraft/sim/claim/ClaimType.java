package com.dwarfcraft.sim.claim;

import com.dwarfcraft.sim.id.SimId;
import com.mojang.serialization.Codec;

import net.minecraft.resources.Identifier;

import java.util.Objects;

/**
 * What kind of assertion a claim is making, and therefore what type its asserted value has.
 *
 * <p>This is the aspect of a subject being claimed about — where something is, who someone is —
 * paired with the codec for whatever answer that question takes. It is what makes one
 * {@link Claim} record able to carry a position for one system and a figure id for another
 * without either system growing its own storage (§S12.3).
 *
 * <p>Adding a claimable aspect is adding one of these to {@link ClaimTypes}. It is not adding a
 * table, a ledger, or a belief/truth pair — if a new system needs one of those, the primitive has
 * been worked around rather than used.
 */
public record ClaimType<T>(Identifier id, Codec<T> codec) {
	public ClaimType {
		Objects.requireNonNull(id, "id");
		Objects.requireNonNull(codec, "codec");
	}

	/** The subject "this aspect of {@code about}", which claims are then made against. */
	public ClaimSubject<T> about(SimId about) {
		return new ClaimSubject<>(about, this);
	}

	@Override
	public String toString() {
		return id.toString();
	}
}
