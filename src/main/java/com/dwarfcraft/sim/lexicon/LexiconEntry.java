package com.dwarfcraft.sim.lexicon;

import com.dwarfcraft.DwarfCraft;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.resources.Identifier;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * One concept in the lexicon: what it can be said as in English, where a name composer is allowed
 * to put it, and which semantic groups it belongs to.
 *
 * <p>The concept id itself is not a field. It is the resource path the entry was loaded from
 * ({@code data/<ns>/dwarfcraft/lexicon/fire.json} is {@code <ns>:fire}), which is what makes a
 * generated lexicon indistinguishable from this one downstream (§S11.1) — the generator emits
 * files, not ids in a table.
 *
 * <p>Nothing here is an enum. Forms, usage flags and symbol groups are all {@link Identifier}s into
 * data-driven tables, so a language pack adds a verb tense or a semantic group without touching
 * Java (§S10.3).
 *
 * @param forms        English text per word form. Keys are word-form ids ({@code dwarfcraft:noun},
 *                     {@code dwarfcraft:noun_plural}, {@code dwarfcraft:adjective}, …); the English
 *                     renderer (§S10.2) picks the key from the part of speech on the name slot plus
 *                     its grammatical context. A native renderer ignores this map entirely and
 *                     ciphers the concept id, which is why forms are not the identity of the entry.
 * @param usage        Which name slots may take this concept ({@code dwarfcraft:front_compound},
 *                     {@code dwarfcraft:of_x}, …). Flat by design for now: DF scopes usage per part
 *                     of speech, and if that turns out to matter the key becomes a pair rather than
 *                     usage growing a Java-side special case.
 * @param symbolGroups The semantic groups this concept sits in ({@code dwarfcraft:fire},
 *                     {@code dwarfcraft:war}). Culture palettes select over these (§S10.3).
 */
public record LexiconEntry(Map<Identifier, String> forms, Set<Identifier> usage,
		Set<Identifier> symbolGroups) {

	/** What every other form widens to (§S10.4). */
	private static final Identifier NOUN = DwarfCraft.id("noun");

	public static final Codec<LexiconEntry> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			Codec.unboundedMap(Identifier.CODEC, Codec.STRING)
					.validate(LexiconEntry::rejectFormless)
					.fieldOf("forms")
					.forGetter(LexiconEntry::forms),
			idSet().optionalFieldOf("usage", Set.of()).forGetter(LexiconEntry::usage),
			idSet().optionalFieldOf("symbol_groups", Set.of()).forGetter(LexiconEntry::symbolGroups))
			.apply(instance, LexiconEntry::new));

	public LexiconEntry {
		forms = Map.copyOf(forms);
		usage = Set.copyOf(usage);
		symbolGroups = Set.copyOf(symbolGroups);

		if (forms.isEmpty()) {
			throw new IllegalArgumentException("a concept with no forms renders to nothing; "
					+ "a name slot that can select it is a defect (§S10.4)");
		}

		forms.forEach((form, text) -> {
			Objects.requireNonNull(text, () -> "null text for form " + form);

			if (text.isBlank()) {
				throw new IllegalArgumentException("blank text for form " + form);
			}
		});
	}

	/** The English text for {@code form}, or empty if this concept has no such form. */
	public Optional<String> form(Identifier form) {
		return Optional.ofNullable(forms.get(form));
	}

	/**
	 * The English text for {@code form}, widening to the concept's noun and then to whichever form
	 * it does have (§S10.4). Never empty: the constructor refuses a concept with no forms, so this
	 * cannot bottom out.
	 *
	 * <p>The last step is the lowest-keyed form rather than the first in the map: a hash-ordered pick
	 * would say the same concept differently on different JVMs, and a seeded name or title has to
	 * reproduce.
	 */
	public String formOrWiden(Identifier form) {
		return form(form)
				.or(() -> form(NOUN))
				.orElseGet(() -> forms.entrySet().stream()
						.min(Map.Entry.comparingByKey())
						.orElseThrow()
						.getValue());
	}

	public boolean hasUsage(Identifier flag) {
		return usage.contains(flag);
	}

	public boolean inSymbolGroup(Identifier group) {
		return symbolGroups.contains(group);
	}

	/**
	 * A JSON list on disk, a set in memory. Set order is unspecified and nothing may depend on it:
	 * {@link Lexicon} sorts before exposing any candidate table, because a seeded pick over a
	 * hash-ordered list would differ between JVMs.
	 */
	private static Codec<Set<Identifier>> idSet() {
		return Identifier.CODEC.listOf().xmap(Set::copyOf, List::copyOf);
	}

	private static DataResult<Map<Identifier, String>> rejectFormless(Map<Identifier, String> forms) {
		return forms.isEmpty()
				? DataResult.error(() -> "concept has no forms")
				: DataResult.success(forms);
	}
}
