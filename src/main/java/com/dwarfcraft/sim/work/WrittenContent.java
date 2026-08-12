package com.dwarfcraft.sim.work;

import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.SimIdCodecs;
import com.dwarfcraft.sim.id.SiteId;
import com.dwarfcraft.sim.id.WorkId;
import com.dwarfcraft.sim.title.TitleTuple;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.resources.Identifier;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * The global record of a work: composed once, lightweight, permanent (§2.1).
 *
 * <p>The content half of the content/carrier split. One of these backs a hundred physical copies,
 * and one physical codex binds several of them by carrying several {@link WorkCarrier} entries. It
 * is a few dozen bytes and is never culled and never pruned, which is what lets a book in a
 * player's inventory still say what it is after the monastery that wrote it has been evicted and
 * the region it stood in has been dropped and re-derived.
 *
 * <h2>What is deliberately not here</h2>
 *
 * <p><b>No location, of any kind.</b> Not where the work is, not where a copy is, not where anyone
 * believes either to be. A text is a knowledge object — you know it or you do not — and only a
 * <em>locatable proxy</em>, an artifact record minted for the small famous set, carries the belief
 * layer (§2.4). DF builds the full believed-location claim structure for written content, produces
 * it at five sites, serializes it, and reads it from nowhere: zero consumers against ten for the
 * artifact equivalent. That is the field this record exists without, and
 * {@code WrittenContentTest} fails if one arrives.
 *
 * <p><b>No copy count.</b> Copying emits an event and events are never pruned (§1.9), so how many
 * copies exist is a query against the log. A stored count would be a second answer to a question
 * the log already answers, and the two would disagree the first time a copy was made in a region
 * that was later dropped. Rarity falls out of the same query: a work in two copies is rare because
 * two copy events exist, with no fame flag and no curated list.
 *
 * <p><b>No rendered text.</b> The title is a {@link TitleTuple} — the set, the line and the
 * bindings that made it — so a save written in one language reads in another and a pack that
 * rewrites {@code book_art.txt} retitles every book in every existing save (§1.8, §2.2).
 *
 * <h2>What may fail to resolve, and must</h2>
 *
 * <p>{@code author} may outlive expansion. A book from year 200 read in year 400 refers to a figure
 * whose region was evicted long ago; the ledger answers with a tombstone stub and the byline reads
 * <em>of whom nothing else is remembered</em>. That is a normal state, not an exceptional one, and
 * it is the concrete case tombstones were built to pay for. Absent, by contrast, means anonymous —
 * nobody was ever recorded, which is the ordinary case for an old manuscript.
 *
 * <p>{@code form} and every {@link ContentReference} are references too, resolved at use. Nothing
 * here is ever repaired: there is no integrity sweep and no reconciliation pass anywhere in §2, and
 * readers tolerate failed lookups because they must.
 */
public record WrittenContent(
		WorkId id,
		Optional<TitleTuple> title,
		Optional<FigureId> author,
		Identifier form,
		List<ContentReference> refs,
		SiteId composedAt,
		int composedYear,
		Judgement judgement) {
	public static final Codec<WrittenContent> CODEC = codec(Judgement.CODEC);

	/**
	 * Frozen, and kept forever: an entry as written while the judgement still carried a page count.
	 *
	 * <p>Entries carry no version of their own — the ledger versions its whole file (§S6.5) — so the
	 * choice between this and {@link #CODEC} is made by whichever {@link ContentLedgerData} reader
	 * is running, and never by sniffing an entry.
	 */
	public static final Codec<WrittenContent> LEGACY_CODEC = codec(Judgement.LEGACY_CODEC);

	private static Codec<WrittenContent> codec(MapCodec<Judgement> judgement) {
		return RecordCodecBuilder.create(instance -> instance.group(
				SimIdCodecs.WORK.fieldOf("id").forGetter(WrittenContent::id),
				TitleTuple.CODEC.optionalFieldOf("title").forGetter(WrittenContent::title),
				SimIdCodecs.FIGURE.optionalFieldOf("author").forGetter(WrittenContent::author),
				Identifier.CODEC.fieldOf("form").forGetter(WrittenContent::form),
				ContentReference.CODEC.listOf().optionalFieldOf("refs", List.of())
						.forGetter(WrittenContent::refs),
				SimIdCodecs.SITE.fieldOf("composed_at").forGetter(WrittenContent::composedAt),
				Codec.INT.fieldOf("composed_year").forGetter(WrittenContent::composedYear),
				// Flattened, not nested: the judgement's fields sit directly in the entry's map,
				// which is where this record has always written them.
				judgement.forGetter(WrittenContent::judgement))
				.apply(instance, WrittenContent::new));
	}

	public WrittenContent {
		Objects.requireNonNull(id, "id");
		Objects.requireNonNull(title, "title");
		Objects.requireNonNull(author, "author");
		Objects.requireNonNull(form, "form");
		Objects.requireNonNull(composedAt, "composedAt");

		// The one field with no sensible default. Quality used to be a loose int that every
		// composing call site filled with zero, which reads as judged-worthless; requiring the
		// judgement is what makes that state unbuildable rather than merely discouraged (§2.6).
		Objects.requireNonNull(judgement, "judgement");

		// Deduplicated in declared order: one reference said twice is one reference, and a
		// set-shaped field whose encoding depends on insertion order would make an unchanged ledger
		// write different bytes on every save.
		refs = List.copyOf(new LinkedHashSet<>(Objects.requireNonNull(refs, "refs")));
	}

	/** How well it was written (§2.6). One of the signals the title page asks a player to weigh. */
	public int quality() {
		return judgement.quality();
	}

	/**
	 * Whether anything titled this work. Not every written thing is titled — a form matching no
	 * text set gets no title at all, by design (§2.2), and letters and dialogs ship that way.
	 */
	public boolean isTitled() {
		return title.isPresent();
	}

	/** Every reference in {@code role}, in the order the composer recorded them. */
	public List<ContentReference> refs(ReferenceRole role) {
		Objects.requireNonNull(role, "role");
		return refs.stream().filter(ref -> ref.role() == role).toList();
	}

	@Override
	public String toString() {
		// No length: how long this work runs is what its author had to say, which is Pages' answer
		// and needs ledgers a record has no business reaching for to describe itself.
		return "WrittenContent[" + id.display() + ", " + form + ", year " + composedYear + "]";
	}
}
