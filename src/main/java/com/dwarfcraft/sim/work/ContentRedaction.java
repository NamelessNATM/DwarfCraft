package com.dwarfcraft.sim.work;

import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.SimIdCodecs;
import com.dwarfcraft.sim.id.WorkId;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import java.util.Objects;
import java.util.Optional;

/**
 * What is left of a work an operator removed (§2.7): the id it was recorded under, whose hand it
 * was, and the two years — when it was written and when it was taken out.
 *
 * <p><b>A removal is an append, not a drop.</b> Deletions leave a tombstone everywhere else in the
 * simulation and this is no different: the record itself is gone from the ledger — which is the
 * whole point, since every physical copy resolves through it — and what stays behind is small,
 * inert and readable by an operator asking what happened. Nothing on the reading path may reach it.
 *
 * <p><b>The author stays, deliberately.</b> §2.7's griefing answer is attributability: a propagated
 * work names the figure who wrote it, and a server that removes one should still be able to say
 * whose it was. A redaction that dropped the hand would make removal the way to make authorship
 * unaskable, which is the opposite of what the removal is for.
 *
 * <p><b>It is not a byline.</b> {@link com.dwarfcraft.sim.figure.Tombstone} is read by
 * {@link AuthorView} because a book by a forgotten author is still a book; a removed work is not,
 * and a cover resolved from one of these would put the thing an operator deleted back on the shelf
 * under a slightly different name. Nothing projects from here, and {@code ContentRemovalTest} is
 * what says so.
 */
public record ContentRedaction(
		WorkId work,
		Optional<FigureId> author,
		int composedYear,
		int removedYear) {
	public static final Codec<ContentRedaction> CODEC = RecordCodecBuilder.create(
			instance -> instance.group(
					SimIdCodecs.WORK.fieldOf("work").forGetter(ContentRedaction::work),
					SimIdCodecs.FIGURE.optionalFieldOf("author").forGetter(ContentRedaction::author),
					Codec.INT.fieldOf("composed_year").forGetter(ContentRedaction::composedYear),
					Codec.INT.fieldOf("removed_year").forGetter(ContentRedaction::removedYear))
					.apply(instance, ContentRedaction::new));

	public ContentRedaction {
		Objects.requireNonNull(work, "work");
		Objects.requireNonNull(author, "author");

		if (removedYear < composedYear) {
			throw new IllegalArgumentException("work " + work.display() + " was removed in year "
					+ removedYear + ", before it was composed in " + composedYear);
		}
	}

	/** The stub {@code content} would leave behind if it were removed in {@code year}. */
	public static ContentRedaction of(WrittenContent content, int year) {
		Objects.requireNonNull(content, "content");
		return new ContentRedaction(content.id(), content.author(), content.composedYear(), year);
	}

	@Override
	public String toString() {
		return "ContentRedaction[" + work.display() + ", composed " + composedYear + ", removed "
				+ removedYear + "]";
	}
}
