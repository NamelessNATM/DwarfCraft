package com.dwarfcraft.sim.journal;

import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.SimIdCodecs;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import java.util.Objects;

/**
 * Something the player worked out for themselves (§2.5).
 *
 * <p>The journal's other half, and the only half that is authored rather than recorded. An
 * {@link Acquisition} is what a source said; this is what the reader made of it — the connection
 * between two accounts, the guess about which range the tower stood behind, the reminder that the
 * mayor lied. The design rule the journal exists under is that it holds what you were told and
 * <b>what it means is yours to work out</b>, so this is where the working-out goes and nothing in
 * the simulation ever writes one.
 *
 * <h2>A standalone record, not a field on an entry</h2>
 *
 * <p>A note is not attached to the acquisition that prompted it. Hanging it off an entry would make
 * the entry mutable — it would have to be rewritten to carry the note — and an entry that can be
 * rewritten once can be rewritten when better information arrives, which is the oracle failure
 * {@link Acquisition} is shaped to make impossible. It would also be wrong on its own terms: the
 * notes worth writing are exactly the ones that span two sources, and a note filed under one of
 * them would have to pick which.
 *
 * <h2>Keyed to the figure</h2>
 *
 * <p>The author is a {@link FigureId}, so the note lives with the person rather than with an item.
 * It survives death, inventory loss and the book the thought came from being sold — the journal
 * cannot be lost, and a note stored on a carried object is one grave away from being lost. This is
 * the same reason a knowledge pool is not on the book (§2.5).
 *
 * <p>Immutable and append-only, like everything else here. There is no edit: a player who thinks
 * better of a note writes another one, and the two sit side by side exactly as two sources do.
 */
public record JournalNote(FigureId author, int writtenYear, String text) {
	/**
	 * How long a note may run. Generous for a sentence or two of working-out and far short of a
	 * transcript, because this file grows only by hand and a bound nobody notices is the right kind:
	 * it exists so that a stuck key cannot make a save unloadable, not to ration what a player says.
	 */
	public static final int TEXT_LIMIT = 512;

	public static final Codec<JournalNote> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			SimIdCodecs.FIGURE.fieldOf("author").forGetter(JournalNote::author),
			Codec.INT.fieldOf("year").forGetter(JournalNote::writtenYear),
			Codec.string(1, TEXT_LIMIT).fieldOf("text").forGetter(JournalNote::text))
			.apply(instance, JournalNote::new));

	public JournalNote {
		Objects.requireNonNull(author, "author");
		Objects.requireNonNull(text, "text");

		// Refused rather than trimmed. A note is the one thing here a person typed, and silently
		// storing 512 characters of what they wrote would lose the end of a sentence in a record
		// whose entire purpose is that nothing in it is quietly altered.
		if (text.isBlank()) {
			throw new IllegalArgumentException("a journal note with nothing in it is not a note");
		}

		if (text.length() > TEXT_LIMIT) {
			throw new IllegalArgumentException("journal note runs " + text.length() + " characters, "
					+ "over the " + TEXT_LIMIT + " a note may hold; this is refused rather than cut "
					+ "because the journal never alters what was put in it (§2.5)");
		}
	}

	@Override
	public String toString() {
		return "JournalNote[" + author.display() + ", year " + writtenYear + ": " + text + "]";
	}
}
