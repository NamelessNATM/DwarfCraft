package com.dwarfcraft.sim.work;

import net.minecraft.resources.Identifier;

import java.util.Objects;

/**
 * One specific performed form somebody has learned, and which of DF's three registries it came
 * from — an entry in §2.4's known-forms vector.
 *
 * <p><b>The kind travels with the entry (C1f).</b> The vector used to be bare
 * {@link Identifier}s, and a bare id cannot say whether {@code tumbling_verse} is a poetic form or
 * a dance, so any non-empty vector admitted all three of {@link FormCandidates#PERFORMED_TYPES} and
 * a dancer could be admitted to {@code poem}. That failed <em>open</em>: the wrong form composed
 * rather than none, which is the failure nobody notices. Carrying the kind on the entry makes the
 * partition a thing the producer has to state rather than a thing the chooser has to infer — and
 * there is nothing here to infer it from, because the registries these ids live in are not ours to
 * enumerate.
 *
 * <p>The three kinds are DF's, not a division invented here: {@code df.written_content.xml}'s
 * {@code poetic_form} field is an id into a separate registry, commented "or musical composition or
 * dance", which is three registries behind one reference. Each kind names exactly the content form
 * a work in it is written as, and that pairing is the whole content of C1f.
 */
public record PerformedForm(Kind kind, Identifier id) {
	public PerformedForm {
		Objects.requireNonNull(kind, "kind");
		Objects.requireNonNull(id, "id");
	}

	/**
	 * Which registry a learned form came from, and therefore which content form its holder can write.
	 *
	 * <p>Declaration order is the order {@link FormCandidates} admits in, so an author who has
	 * learned one of each is offered the three in the same order on any JVM regardless of what order
	 * they learned them in (§S7.7).
	 */
	public enum Kind {
		/** Poetic forms — tumbling verse and the rest. Their works are poems. */
		POETIC(form("poem")),

		/** Musical forms. Their works are musical compositions. */
		MUSICAL(form("musical_composition")),

		/** Dance forms. Their works are choreographies. */
		DANCE(form("choreography"));

		private final Identifier type;

		Kind(Identifier type) {
			this.type = type;
		}

		/**
		 * The content form a work in this kind is written as — {@code written_content.type}, never the
		 * learned form itself, which belongs to its own registry and is no pack's content form.
		 */
		public Identifier type() {
			return type;
		}
	}

	private static Identifier form(String path) {
		return Identifier.fromNamespaceAndPath("dwarfcraft", path);
	}
}
