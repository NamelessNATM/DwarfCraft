package com.dwarfcraft.sim.artifact;

import com.dwarfcraft.sim.id.ArtifactId;
import com.dwarfcraft.sim.id.SimIdCodecs;
import com.dwarfcraft.sim.id.WorkId;
import com.dwarfcraft.sim.title.TitleTuple;
import com.dwarfcraft.sim.work.WorkCarrier;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import java.util.Objects;
import java.util.Optional;

/**
 * One locatable object: the record that makes a thing findable at all (§2.4).
 *
 * <p>§2.4 splits the world's named things in two. A <b>knowledge object</b> is a membership set —
 * you know it or you do not — and a text is one of those: {@link com.dwarfcraft.sim.work.WrittenContent}
 * holds no location, true or believed, and deliberately never will. A <b>locatable object</b> gets
 * the expensive half: a global prior plus per-knower deltas, which is per-holder storage in the
 * claim ledger and a query that composes at ask time.
 *
 * <p>A famous book bridges the two by having one of these minted for it — a <b>locatable proxy</b>.
 * Asking where a book is then resolves as an artifact question against {@link #id}, and for any
 * book with no proxy there is nothing to ask and the answer is silence rather than a guess (§S1).
 * That is what keeps the belief layer attached to a small, bounded set instead of to every ledger
 * entry any pass ever wrote.
 *
 * <h2>The item is a carrier, not a stack</h2>
 *
 * <p>{@link WorkCarrier} <em>is</em> the item's whole simulation state — which works, which pages —
 * and {@link com.dwarfcraft.sim.work.BookProjection} regenerates the physical object from it on
 * demand. Storing an {@code ItemStackTemplate} here would persist a projection instead of the
 * thing projected: it would bake one language's cover into the save, and it would drag the item
 * registry into a store that has to be readable without a world (§2.4 persists existence, and
 * derives placement).
 *
 * <p><b>One carrier, because an artifact is one object.</b> A work long enough to bind into several
 * volumes is proxied by the volume carrying its title page, not by the set: the belief layer
 * answers where a thing lies, and three volumes in three ruins are three answers to a question that
 * has room for one.
 *
 * <h2>The title is a snapshot</h2>
 *
 * <p>Copied off the work at mint and never re-read from it. The proxy is a different object from
 * the text — this is the name the world knows the artifact by, and §2.6's misattribution is exactly
 * a case where the ledger's account of a work and what the world calls the famous thing diverge.
 * Empty is ordinary: a form drawing from no text set ships untitled by design (§2.2), and an
 * untitled book that becomes famous is an untitled artifact.
 *
 * <p>Which work this proxies is read off the carrier rather than stored beside it. Two fields
 * naming one work is two answers to it, and they would disagree the first time one was written
 * without the other.
 */
public record ArtifactRecord(ArtifactId id, WorkCarrier item, Optional<TitleTuple> title) {
	public static final Codec<ArtifactRecord> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			SimIdCodecs.ARTIFACT.fieldOf("id").forGetter(ArtifactRecord::id),
			WorkCarrier.CODEC.fieldOf("item").forGetter(ArtifactRecord::item),
			TitleTuple.CODEC.optionalFieldOf("title").forGetter(ArtifactRecord::title))
			.apply(instance, ArtifactRecord::new));

	public ArtifactRecord {
		Objects.requireNonNull(id, "id");
		Objects.requireNonNull(item, "item");
		Objects.requireNonNull(title, "title");
	}

	/**
	 * The work this proxies. A reference like every other (§S2.1): it may resolve to a record or to
	 * nothing at all, and the artifact is locatable either way.
	 */
	public WorkId proxies() {
		return item.excerpts().getFirst().work();
	}

	/** Whether the world knows this object by a name. */
	public boolean isTitled() {
		return title.isPresent();
	}

	@Override
	public String toString() {
		return "ArtifactRecord[" + id.display() + " proxying " + proxies().display() + "]";
	}
}
