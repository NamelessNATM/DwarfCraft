package com.dwarfcraft.sim.artifact;

import com.dwarfcraft.DwarfCraft;
import com.dwarfcraft.sim.id.ArtifactId;
import com.dwarfcraft.sim.id.SiteId;
import com.dwarfcraft.sim.id.WorkId;
import com.dwarfcraft.sim.title.TitleTuple;
import com.dwarfcraft.sim.work.WorkCarrier;

import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;

import java.util.Objects;
import java.util.Optional;

/**
 * The object a copy is (Artifacts §8.1): a wholly separate artifact carrying the same text.
 *
 * <p><b>A copy is not a printing.</b> This pipeline used to hand back the same carriers the original
 * was bound from, byte for byte, so two copies of a chronicle were two identical items and the only
 * number that told them apart was which volume each was. They are now two objects — two ids, two
 * names, two dated creations, two places to be — and the volume ordinal goes back to meaning the
 * one thing it always should have: which part of a long work this book holds.
 *
 * <p><b>Neither object points at the other, and that is the design rather than an omission.</b>
 * There is no copied-from, no lineage, no depth and no refcount here, so destroying either leaves
 * nothing to reconcile: the record of a burned copy survives as a thing that <em>was</em> (§7.2) and
 * the other copies never knew about it. What relates them is a third party — the copy log, which
 * says a scribe made this object out of that work in that year — and a log is the one shape that
 * can hold the relation without either object depending on the other existing.
 *
 * <p><b>They share a text, so they do not share a name.</b> Both carry the same {@link WorkId}, so
 * the author fact, the title and the narration are one record and stay one however many copies are
 * made (§2.1) — a copy is attributable to whoever wrote it, permanently. The <em>object</em> is
 * named separately, out of the object register (§1.0.1), because what is being named is a book
 * somebody made rather than a book somebody wrote.
 *
 * <p>Static and stateless, and a pure function of its arguments, like {@link WorldgenProxyMint}: a
 * re-run of the same pass allocates the same id, seeds the same name off it and mints the same
 * record, which is what lets the commit land in the ledger's no-op instead of installing a second
 * history (§S3.5).
 */
public final class CopyMint {
	/**
	 * Why the naming happened, which is what picks the register (§1.0.1) — <b>a copy being made</b>,
	 * never what was copied. A pack giving scriptoria their own voice ships
	 * {@code object_name/copying.txt} and touches no Java.
	 */
	public static final Identifier OCCASION = DwarfCraft.id("copying");

	private CopyMint() {
	}

	/**
	 * The object a year of a site's scribes produced: the volume carrying the work's title page, and
	 * the name the world will know that book by.
	 *
	 * <p>The first volume rather than all of them, for {@link WorldgenProxyMint}'s reason — an
	 * artifact is one locatable object, and minting must not need a narrator to ask how long the work
	 * currently runs to (§2.3).
	 *
	 * <p><b>Its creation names the place and nobody</b> (§7.4). A generation copy is an annual pass
	 * operation with a site and no person in it, which is the same vocabulary the copy event has and
	 * for the same reason — naming one of the site's figures would invent a hand the pass never
	 * produced. The scribe, where there was one, is on the copy event and is read from there.
	 *
	 * <p><b>It is kept where it was made.</b> A place copies a book onto its own shelf, and it
	 * demonstrably keeps books — it just made one. So there is no shelf question here of the kind the
	 * proxy mint has to ask, and no carried case: a copy starts at the site that wanted it, and every
	 * later mover overwrites the slot from there.
	 */
	public static Proxied forWorldgen(WorkId work, SiteId site, int year, ArtifactId id,
			ArtifactNames names) {
		Objects.requireNonNull(work, "work");
		Objects.requireNonNull(site, "site");
		Objects.requireNonNull(id, "id");
		Objects.requireNonNull(names, "names");

		WorkCarrier first = WorkCarrier.of(work, WorkCarrier.Excerpt.FIRST_VOLUME);

		return Proxied.of(OCCASION, ArtifactRecord.unclaimed(id, Named.text(first),
				Optional.of(name(id, names)), Creation.atSite(site, year),
				Whereabouts.kept(site)));
	}

	/**
	 * A name for one copy, drawn out of the object register.
	 *
	 * <p><b>Seeded off the object's own id, which is what keeps this a pure function.</b> The id is
	 * derived from the region and an ordinal (§S3.4), so the same pass re-run names the same copy the
	 * same thing — and a pass threading a shared {@link RandomSource} through here would instead have
	 * every copy's name depend on how many were minted before it, which makes a name move when an
	 * unrelated stage changes how often it draws.
	 *
	 * <p>Named after nothing: a copy is not made in honour of a figure, a site or an event, so the
	 * subject is §2.2's self-referential fallback and the register's {@code [NAME]} slot fills with a
	 * noun. What the occasion is — copying — is what the register was chosen by, and that is where
	 * the meaning of the name comes from.
	 */
	private static TitleTuple name(ArtifactId id, ArtifactNames names) {
		RandomSource random = RandomSource.create(
				id.uuid().getMostSignificantBits() ^ id.uuid().getLeastSignificantBits());

		return names.name(OCCASION, ArtifactNames.NOTHING_NAMED, random);
	}
}
