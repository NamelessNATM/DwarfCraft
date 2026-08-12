package com.dwarfcraft.sim.name;

import com.dwarfcraft.DwarfCraft;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.resources.Identifier;

import java.util.Objects;
import java.util.Optional;

/**
 * What one part-of-speech tag means when a name slot carrying it is rendered. This is the whole of
 * the grammar: the tuple stores a tag, this table says how to say it, and both renderers (§S10.2)
 * read the same entry.
 *
 * <p>The split of who reads what is the point. {@code joined} is structural — a compound is one
 * word in every language — so every renderer honours it. {@code form} and {@code glue} are English
 * artifacts: the English renderer pulls the right word form and injects the glue word, while the
 * native renderer ignores both, because a cipher has one word per concept and no "of".
 *
 * @param form   the word-form id to pull from the lexicon entry ({@code dwarfcraft:noun},
 *               {@code dwarfcraft:noun_plural}, …). A concept lacking that form widens to its noun
 *               rather than rendering to nothing (§S10.4).
 * @param glue   a function word placed before this slot ({@code of}, {@code the}). English only.
 * @param joined whether this slot attaches to the previous one with no space —
 *               {@code iron} + {@code oath} is "Ironoath", not "Iron Oath".
 */
public record PartOfSpeech(Identifier form, Optional<String> glue, boolean joined) {
	/** The noun form of the word, standing alone. What an unknown tag widens to (§S10.4). */
	public static final PartOfSpeech DEFAULT =
			new PartOfSpeech(DwarfCraft.id("noun"), Optional.empty(), false);

	public static final Codec<PartOfSpeech> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			Identifier.CODEC.fieldOf("form").forGetter(PartOfSpeech::form),
			Codec.STRING.optionalFieldOf("glue").forGetter(PartOfSpeech::glue),
			Codec.BOOL.optionalFieldOf("joined", false).forGetter(PartOfSpeech::joined))
			.apply(instance, PartOfSpeech::new));

	public PartOfSpeech {
		Objects.requireNonNull(form, "form");
		Objects.requireNonNull(glue, "glue");

		if (glue.isPresent() && glue.get().isBlank()) {
			throw new IllegalArgumentException("blank glue word; omit the field instead");
		}
	}
}
