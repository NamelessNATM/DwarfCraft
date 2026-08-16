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
 * @param adjectiveDistance How far from the noun this concept sits when two adjectives stack, 1 to
 *                     7, higher being farther out (§S10.11). Present exactly when the concept has
 *                     an adjective form, and absent exactly when it does not — see below. It is on
 *                     the concept and not on a language because generated languages create no
 *                     words, only ciphers of these, so every language in a world orders modifiers
 *                     identically and there is no per-language table to build (§S10.11). The one
 *                     reader is the name generator (§S10.11, fenced by a source scan).
 */
public record LexiconEntry(Map<Identifier, String> forms, Set<Identifier> usage,
		Set<Identifier> symbolGroups, Optional<Integer> adjectiveDistance) {

	/** What every other form widens to (§S10.4). */
	private static final Identifier NOUN = DwarfCraft.id("noun");

	/**
	 * The form whose presence makes a concept adjective-capable. Eligibility is this string existing
	 * and never the ordering value (§S10.11), which is what makes the pairing rule below a rule about
	 * dead data rather than about behaviour.
	 */
	private static final Identifier ADJECTIVE = DwarfCraft.id("adjective");

	private static final int MIN_ADJECTIVE_DISTANCE = 1;
	private static final int MAX_ADJECTIVE_DISTANCE = 7;

	public static final Codec<LexiconEntry> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			Codec.unboundedMap(Identifier.CODEC, Codec.STRING)
					.validate(LexiconEntry::rejectFormless)
					.fieldOf("forms")
					.forGetter(LexiconEntry::forms),
			idSet().optionalFieldOf("usage", Set.of()).forGetter(LexiconEntry::usage),
			idSet().optionalFieldOf("symbol_groups", Set.of()).forGetter(LexiconEntry::symbolGroups),
			Codec.INT.optionalFieldOf("adj_dist").forGetter(LexiconEntry::adjectiveDistance))
			.apply(instance, LexiconEntry::new));

	public LexiconEntry {
		forms = Map.copyOf(forms);
		usage = Set.copyOf(usage);
		symbolGroups = Set.copyOf(symbolGroups);
		Objects.requireNonNull(adjectiveDistance, "adjectiveDistance");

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

		checkAdjectivePairing(forms, adjectiveDistance);
	}

	/**
	 * §S10.11, both directions. A word with an adjective form must carry an ordering value; a word
	 * without one must not.
	 *
	 * <p>Required rather than defaulted because the rule fires visibly about once per world (§S10.12)
	 * and nothing else in the game reads the value (§S10.11). A word that should have been 7 and
	 * silently read as 2 produces a slightly-wrong name in a fraction of that once-per-world, looks
	 * like an ordinary name to anyone who does not already know the rule, and is never reported —
	 * the same rarity that makes the mechanic feel like a discovery makes a wrong default
	 * permanently undetectable (§S10.11). Load is the only place the mistake can surface, so this is
	 * where it fails.
	 *
	 * <p>The other direction is not symmetry for its own sake. Eligibility is the adjective form
	 * string, never the ordering value, so a value on a non-adjective word is unreachable data
	 * declaring an intent nothing will ever honour — an author who wrote it believes they have
	 * ordered a word that cannot be drawn as an adjective at all.
	 *
	 * <p>Range is checked here rather than by {@code Codec.intRange} so that a hand-built entry and
	 * a datapack entry fail identically, with the same message naming the same word.
	 *
	 * <p>Messages name the word by its text, because the concept id is the file path and the entry
	 * does not carry it (see the class doc); {@link LexiconLoader} supplies the id.
	 */
	private static void checkAdjectivePairing(Map<Identifier, String> forms,
			Optional<Integer> adjectiveDistance) {
		boolean adjectival = forms.containsKey(ADJECTIVE);

		if (adjectival && adjectiveDistance.isEmpty()) {
			throw new IllegalArgumentException("\"" + word(forms) + "\" has an adjective form but no "
					+ "adj_dist. §S10.11 requires the pair: give it one, 1 (colour, direction) to 7 "
					+ "(abstract, temporal), and 2 absent a reason");
		}

		if (!adjectival && adjectiveDistance.isPresent()) {
			throw new IllegalArgumentException("\"" + word(forms) + "\" carries adj_dist "
					+ adjectiveDistance.orElseThrow() + " but has no adjective form, so nothing can "
					+ "ever read it. Add the adjective form the value was written for, or drop the "
					+ "value (§S10.11)");
		}

		adjectiveDistance.ifPresent(distance -> {
			if (distance < MIN_ADJECTIVE_DISTANCE || distance > MAX_ADJECTIVE_DISTANCE) {
				throw new IllegalArgumentException("\"" + word(forms) + "\" has adj_dist " + distance
						+ ", outside " + MIN_ADJECTIVE_DISTANCE + ".." + MAX_ADJECTIVE_DISTANCE
						+ ". The comparison is signed and there is no wrap-around reading (§S10.11)");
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
		return form(form).orElseGet(() -> word(forms));
	}

	public boolean hasUsage(Identifier flag) {
		return usage.contains(flag);
	}

	public boolean inSymbolGroup(Identifier group) {
		return symbolGroups.contains(group);
	}

	/**
	 * What to call this concept when there is no particular form in hand: its noun, or failing that
	 * whichever form it does have. Never empty — the constructor refuses a concept with no forms.
	 *
	 * <p>The fallback is the lowest-keyed form rather than the first in the map: a hash-ordered pick
	 * would say the same concept differently on different JVMs, and a seeded name or title has to
	 * reproduce. Load-failure messages take the same route so a broken pack reports the same word
	 * twice running.
	 */
	private static String word(Map<Identifier, String> forms) {
		return Optional.ofNullable(forms.get(NOUN))
				.orElseGet(() -> forms.entrySet().stream()
						.min(Map.Entry.comparingByKey())
						.orElseThrow()
						.getValue());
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
