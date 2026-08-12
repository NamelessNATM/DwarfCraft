package com.dwarfcraft.sim.recall;

import com.dwarfcraft.sim.id.SimId;
import com.dwarfcraft.sim.title.Binding;

import java.util.Optional;

/**
 * What a participant is called: an id in, a {@link Binding} out.
 *
 * <p>This is the seam §2.2 puts the ledger branch behind. Resolving an id needs a ledger, and which
 * ledger depends on the kind of thing — figures in one, sites in another — so a narrator or an
 * assembler that did it would grow a branch per nameable type. Whoever is doing the rendering
 * already holds those ledgers, so they supply this and nothing below them knows any of them exist.
 *
 * <p><b>An absence is an ordinary answer.</b> A figure who has been stripped to a tombstone, a site
 * in a region nobody has loaded, an id from a pack that is no longer installed — each resolves to
 * empty, and the slot is simply not bound, which narrates as an account that names one fewer person
 * (§S10.4). Nothing here throws on an id it cannot place.
 */
@FunctionalInterface
public interface Subjects {
	/** Nobody is nameable. What a caller with no ledgers to hand supplies, and what tests use. */
	Subjects NONE = who -> Optional.empty();

	/** {@code who} as meaning, never as text — the rendering happens per observer, later. */
	Optional<Binding> binding(SimId who);
}
