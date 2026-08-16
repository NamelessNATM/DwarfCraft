package com.dwarfcraft.sim.work;

import com.dwarfcraft.sim.id.SiteId;
import com.dwarfcraft.sim.id.WorkId;

import java.util.List;
import java.util.Objects;

/**
 * Where the first copy of a work is, asked of whoever holds the location slots (§2.4).
 *
 * <p>Composing a work puts one book somewhere (§2.1), and that book is an object that moves: its
 * author carries it off, a scholar takes it away, a death leaves it wherever its holder fell. The
 * one record of where it went is the locatable proxy's slot, so a shelf that wants to say what is
 * <em>at</em> a place has to read it — which is the whole of this seam, and the reason
 * {@link SiteLibrary} cannot be built without one.
 *
 * <p><b>Two questions rather than one, because a shelf is folded in two directions.</b> A place's
 * holdings need to know which originals lie here, and whether a work composed here still does; a
 * single lookup could answer the second and not the first without enumerating every work there has
 * ever been. Both read the same slot, so nothing here can disagree with itself.
 *
 * <p><b>Not every work has one.</b> Only worldgen composition mints a proxy (§2.4), so a book
 * written during play has no slot at all and {@link #isLocatable} answers false for it permanently.
 * That is silence rather than a failure: a work nothing tracks is a work whose first copy is still
 * where it was written, because nothing has ever said otherwise.
 */
public interface Originals {
	/**
	 * Every work whose first copy lies at {@code site}. Empty for a place holding no originals, which
	 * is almost every place.
	 */
	List<WorkId> at(SiteId site);

	/**
	 * Whether the world tracks where {@code work}'s first copy is.
	 *
	 * <p>The question a shelf asks before counting a work it composed: a tracked work is at whatever
	 * place {@link #at} names and at no other, and an untracked one has never moved from where it was
	 * written.
	 */
	boolean isLocatable(WorkId work);

	/**
	 * A world in which nothing is locatable: no proxy has been minted, so no slot can contradict a
	 * shelf and every work is still where it was composed.
	 */
	static Originals none() {
		return new Originals() {
			@Override
			public List<WorkId> at(SiteId site) {
				Objects.requireNonNull(site, "site");
				return List.of();
			}

			@Override
			public boolean isLocatable(WorkId work) {
				Objects.requireNonNull(work, "work");
				return false;
			}
		};
	}
}
