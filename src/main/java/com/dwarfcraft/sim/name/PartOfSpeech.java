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
 * <p>The split of who reads what is the point. {@code joined} and {@code group} are structural — a
 * compound is one word in every language, and a group is one phrase in every language — so every
 * renderer honours them. {@code form}, {@code glue} and {@code attach} are English artifacts: the
 * English renderer pulls the right word form, injects the glue word and hyphenates, while the
 * native renderer ignores all three, because a cipher has one word per concept and no "of".
 *
 * <p><b>{@code group} is what makes §S10.9's glue a spec rather than a set of independent
 * phrases.</b> The article is emitted <em>once</em> before the first filled slot of {adjective,
 * adjective, the_x, name_noun} — a latch that spans slots and therefore cannot live on any one of
 * them. Declaring the group on each member puts it where a renderer can see it: the glue of a
 * group's first filled slot is the group's glue, and the rest of the group is silent however many
 * of them land. Two adjectives is the first name shape where two slots of one group are both
 * filled, which is why the notion arrives now.
 *
 * @param form   the word-form id to pull from the lexicon entry ({@code dwarfcraft:noun},
 *               {@code dwarfcraft:noun_plural}, …). A concept lacking that form widens to its noun
 *               rather than rendering to nothing (§S10.4).
 * @param glue   a function word placed before this slot ({@code of}, {@code the}). English only, and
 *               within a group it is emitted at most once — see {@code group}.
 * @param group  the glue group this slot belongs to (§S10.9). Slots of one group share a single glue
 *               word, and a cipher fuses the whole group into one agglutinated token (§S10.9).
 *               Absent means the slot is its own group, which is every slot that existed before.
 * @param attach what separates this slot from the next one <em>of the same group</em>, instead of a
 *               space — the {@code -} of "Gem-Anvil" (§S10.9). English only; a cipher fuses the group
 *               regardless. Ignored when this slot ends its group, so a prefix that lands last does
 *               not trail a hyphen.
 * @param joined whether this slot attaches to the previous one with no space —
 *               {@code iron} + {@code oath} is "Ironoath", not "Iron Oath". Structural, and stronger
 *               than {@code group}: a joined slot fuses in every language.
 */
public record PartOfSpeech(Identifier form, Optional<String> glue, Optional<Identifier> group,
		Optional<String> attach, boolean joined) {
	/** The noun form of the word, standing alone. What an unknown tag widens to (§S10.4). */
	public static final PartOfSpeech DEFAULT = new PartOfSpeech(DwarfCraft.id("noun"),
			Optional.empty(), Optional.empty(), Optional.empty(), false);

	public static final Codec<PartOfSpeech> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			Identifier.CODEC.fieldOf("form").forGetter(PartOfSpeech::form),
			Codec.STRING.optionalFieldOf("glue").forGetter(PartOfSpeech::glue),
			Identifier.CODEC.optionalFieldOf("group").forGetter(PartOfSpeech::group),
			Codec.STRING.optionalFieldOf("attach").forGetter(PartOfSpeech::attach),
			Codec.BOOL.optionalFieldOf("joined", false).forGetter(PartOfSpeech::joined))
			.apply(instance, PartOfSpeech::new));

	public PartOfSpeech {
		Objects.requireNonNull(form, "form");
		Objects.requireNonNull(glue, "glue");
		Objects.requireNonNull(group, "group");
		Objects.requireNonNull(attach, "attach");

		if (glue.isPresent() && glue.get().isBlank()) {
			throw new IllegalArgumentException("blank glue word; omit the field instead");
		}

		// A blank separator would render as fusion, which is what `joined` says and says in every
		// language. Two spellings of one behaviour is how the two drift apart.
		if (attach.isPresent() && attach.get().isBlank()) {
			throw new IllegalArgumentException("blank attach separator; declare \"joined\" instead, "
					+ "which fuses in every language rather than only in English");
		}

		if (attach.isPresent() && group.isEmpty()) {
			throw new IllegalArgumentException("attach separator \"" + attach.get() + "\" on a slot in "
					+ "no group; it separates a slot from the next one of its own group, and a slot "
					+ "with no group has none");
		}
	}
}
