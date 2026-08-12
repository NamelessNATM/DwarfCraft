package com.dwarfcraft.sim.title;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.resources.Identifier;

import java.util.Objects;

/**
 * A title stored as the choices that made it, never as the text they made (§2.2): which authored
 * set, which line of it, what the {@code [NAME]} slot was bound to, and the stream the rest of the
 * line's slots were drawn from.
 *
 * <p>The line is held by key, not by position ({@link com.dwarfcraft.sim.text.TextSet#keyOf}).
 * Storing the index would mean that inserting a line into a shipped set retitled every book below
 * it — a one-line editorial change silently rewriting a save, with no error and nothing to notice
 * until somebody reread a book they had read before.
 *
 * <p><b>The obvious implementation stores the rendered string.</b> It is one field instead of four,
 * it needs no renderer at display, and it bakes English into every save on disk exactly as baking a
 * first name does (§S10.1) — permanently, because there is nothing left to re-render from. It also
 * freezes the authored files: rewriting {@code book_art.txt} is supposed to retitle every book in
 * every existing world, and a stored string is a book that keeps its old title forever. Neither
 * failure shows up in a test that only ever reads the title back in the language that wrote it,
 * which is why the absence of text here is asserted structurally rather than trusted.
 *
 * <h2>The seed</h2>
 * A line's {@code [ADJ]}, {@code [NOUN]} and {@code [ANY_PRONOUN]} slots are draws, and a book whose
 * title changes every time it is looked at is not a title. Storing the seed rather than the drawn
 * words keeps the draw <em>reproducible</em> without making it <em>English</em>: the same seed picks
 * the same concept, and the concept is said in whatever language the observer reads.
 *
 * <p>One binding, not a list: §2.2 gives a line exactly one subject slot and concatenates nothing
 * around it. A line wanting two subjects is a change to what a line may contain, not to what has to
 * be stored about one.
 *
 * <p>Rendering is therefore stable for a given tuple and a given pack, and only for those two — a
 * pack that rewrites the line this points at re-renders it. That is the feature: rewriting
 * {@code book_art.txt} is supposed to retitle the books that drew from it, and a title whose line
 * is gone re-rolls within its set off this same seed rather than losing its register.
 */
public record TitleTuple(Identifier set, int lineKey, Binding subject, long seed) {
	public static final Codec<TitleTuple> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			Identifier.CODEC.fieldOf("set").forGetter(TitleTuple::set),
			Codec.INT.fieldOf("line").forGetter(TitleTuple::lineKey),
			Binding.CODEC.fieldOf("subject").forGetter(TitleTuple::subject),
			Codec.LONG.fieldOf("seed").forGetter(TitleTuple::seed))
			.apply(instance, TitleTuple::new));

	public TitleTuple {
		Objects.requireNonNull(set, "set");
		Objects.requireNonNull(subject, "subject");
	}
}
