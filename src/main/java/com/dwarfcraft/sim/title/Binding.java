package com.dwarfcraft.sim.title;

import com.dwarfcraft.sim.name.Name;
import com.dwarfcraft.sim.name.NameRenderer;
import com.dwarfcraft.sim.text.TextSet;
import com.dwarfcraft.sim.text.TextSets;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.resources.Identifier;
import net.minecraft.util.StringRepresentable;

import java.util.Objects;
import java.util.Optional;

/**
 * What a {@link TitleSubject} hands back for the {@code [NAME]} slot (§2.2): the subject as
 * <em>meaning</em>, not as the text it will read as.
 *
 * <p>Three shapes and no more, because a title is stored as the set, the line and its bindings
 * (§2.2) and every subject in the game reduces to one of them — a name that renders per observer, a
 * line of an authored noun table addressed by index, or nothing to be named after at all. A fourth
 * shape would be a fourth thing to persist and migrate; a subject that wants one is a subject that
 * should be picking from a table.
 *
 * <p><b>Text is produced here, at display time, and never stored.</b> Baking a subject to a string
 * when the title is generated would destroy translatability exactly as baking a first name does
 * (§S10.1) — and it would also freeze the noun tables, when the point of shipping them as data is
 * that rewriting {@code site_noun/fortress.txt} retitles every book in every existing save.
 *
 * <p>Resolution branches on which of the three shapes it holds. That is not the branch §2.2
 * forbids: it is two storage forms plus an absence, and it does not grow when a nameable type is
 * added. {@link TitleSubject} is the seam that does not branch.
 */
public sealed interface Binding {
	/**
	 * The subject of a work with no titleable reference at all — the literal token {@code [NOUN]}
	 * (§2.2). Substitution loops, so {@code [NAME]} becomes the text {@code [NOUN]} and the next
	 * pass turns that into a random noun from the language tables.
	 *
	 * <p>A missing subject becomes a random one for free, with no special case anywhere in the
	 * pipeline. It silently produces the literal string {@code [NOUN]} as a title if the substituter
	 * is ever made single-pass, which is why that property has a test of its own.
	 */
	Binding FALLBACK = new Token();

	/**
	 * What goes on disk for a {@code [NAME]} slot: a tag plus the ids the shape holds, and no text
	 * in any of the three. Dispatched rather than guessed at from which fields are present, so a
	 * fourth shape would have to be declared here rather than arriving by inference.
	 */
	Codec<Binding> CODEC = Kind.CODEC.dispatch("kind", Binding::kind, Kind::codec);

	/** Which of the three shapes this is, for storage. Not a branch anything reads to render. */
	Kind kind();

	/**
	 * This subject as the text that fills {@code [NAME]}.
	 *
	 * @param names the renderer for the observer being rendered for — the same one that renders
	 *              people, never a second name-to-text path (§S10.5)
	 * @param sets  the text sets of the current datapack load, for a binding that points into one
	 * @return never blank; every shape here widens to something legible (§S10.4)
	 */
	String subject(NameRenderer names, TextSets sets);

	/**
	 * A proper name: a figure, or a site named well enough to be titled after by name. Rendered by
	 * the shared renderer, so a title written by a dwarven scribe reads in whatever language the
	 * observer has.
	 */
	record OfName(Name name) implements Binding {
		public OfName {
			Objects.requireNonNull(name, "name");
		}

		@Override
		public Kind kind() {
			return Kind.NAME;
		}

		@Override
		public String subject(NameRenderer names, TextSets sets) {
			return names.render(name);
		}
	}

	/**
	 * A line of an authored noun table, addressed by set and index — <em>the Fortress</em>,
	 * <em>the Razing</em>.
	 *
	 * <p>A key rather than the text is what makes a noun table moddable after the fact (§2.2), and a
	 * key rather than a position ({@link TextSet#keyOf}) is what makes adding a noun to a shipped
	 * table safe: an insert would otherwise re-point every binding below it at its neighbour.
	 *
	 * <p>A pack may still delete or reword the line this refers to. That widens to {@link #FALLBACK}
	 * rather than throwing — a random noun for a noun, which is the same register — because a book
	 * that was already written is not a good place to discover that somebody edited a file.
	 */
	record OfNoun(Identifier set, int key) implements Binding {
		public OfNoun {
			Objects.requireNonNull(set, "set");
		}

		@Override
		public Kind kind() {
			return Kind.NOUN;
		}

		@Override
		public String subject(NameRenderer names, TextSets sets) {
			return sets.get(set)
					.flatMap(table -> table.byKey(key))
					.orElseGet(() -> FALLBACK.subject(names, sets));
		}
	}

	/** The {@link #FALLBACK} shape. Construct {@code FALLBACK}, not this — they are equal anyway. */
	record Token() implements Binding {
		private static final String NOUN = "[NOUN]";

		@Override
		public Kind kind() {
			return Kind.TOKEN;
		}

		@Override
		public String subject(NameRenderer names, TextSets sets) {
			return NOUN;
		}
	}

	/** The three shapes, as they are tagged on disk. */
	enum Kind implements StringRepresentable {
		NAME("name", RecordCodecBuilder.<OfName>mapCodec(instance -> instance.group(
				Name.CODEC.fieldOf("name").forGetter(OfName::name))
				.apply(instance, OfName::new))),

		NOUN("noun", RecordCodecBuilder.<OfNoun>mapCodec(instance -> instance.group(
				Identifier.CODEC.fieldOf("set").forGetter(OfNoun::set),
				Codec.INT.fieldOf("key").forGetter(OfNoun::key))
				.apply(instance, OfNoun::new))),

		// Constructed rather than FALLBACK: an enum initialised before the interface's own fields
		// would read a null there, and the two are equal anyway.
		TOKEN("token", MapCodec.unit(new Token()));

		static final Codec<Kind> CODEC = StringRepresentable.fromEnum(Kind::values);

		private final String id;
		private final MapCodec<? extends Binding> codec;

		Kind(String id, MapCodec<? extends Binding> codec) {
			this.id = id;
			this.codec = codec;
		}

		MapCodec<? extends Binding> codec() {
			return codec;
		}

		@Override
		public String getSerializedName() {
			return id;
		}
	}
}
