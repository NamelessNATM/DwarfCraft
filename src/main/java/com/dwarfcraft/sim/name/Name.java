package com.dwarfcraft.sim.name;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.resources.Identifier;

import java.util.List;
import java.util.Objects;

/**
 * A name stored as meaning: concept ids plus part-of-speech tags, a language and a name type
 * (§S10.1). No slot is ever baked to a string, including the first part — baking destroys
 * translatability permanently, and renderers (§S10.2) read this tuple rather than replacing it.
 *
 * <p>Only the storage shape exists so far. Composition (§S10.3) and rendering (§S10.5) are their
 * own systems; nothing here resolves a concept id to text.
 */
public record Name(Identifier language, Identifier nameType, List<Part> parts) {
	public static final Codec<Name> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			Identifier.CODEC.fieldOf("language").forGetter(Name::language),
			Identifier.CODEC.fieldOf("type").forGetter(Name::nameType),
			Part.CODEC.listOf().validate(Name::rejectEmpty).fieldOf("parts").forGetter(Name::parts))
			.apply(instance, Name::new));

	public Name {
		Objects.requireNonNull(language, "language");
		Objects.requireNonNull(nameType, "nameType");
		parts = List.copyOf(parts);

		if (parts.isEmpty()) {
			throw new IllegalArgumentException("a name with no parts renders to nothing; "
					+ "a filter that can produce an empty candidate table is a defect (§S10.4)");
		}
	}

	/**
	 * A nameless-in-this-build placeholder is deliberately absent: there is no empty {@code Name}.
	 * Callers that have no name yet hold no figure yet, because a figure is minted with one.
	 */
	private static DataResult<List<Part>> rejectEmpty(List<Part> parts) {
		return parts.isEmpty()
				? DataResult.error(() -> "name has no parts")
				: DataResult.success(parts);
	}

	/**
	 * One slot of a name: what it means, and how it is used grammatically. Both are ids into
	 * data-driven tables, so a culture or language pack adds concepts and parts of speech without
	 * touching Java.
	 */
	public record Part(Identifier concept, Identifier partOfSpeech) {
		public static final Codec<Part> CODEC = RecordCodecBuilder.create(instance -> instance.group(
				Identifier.CODEC.fieldOf("concept").forGetter(Part::concept),
				Identifier.CODEC.fieldOf("pos").forGetter(Part::partOfSpeech))
				.apply(instance, Part::new));

		public Part {
			Objects.requireNonNull(concept, "concept");
			Objects.requireNonNull(partOfSpeech, "partOfSpeech");
		}
	}
}
