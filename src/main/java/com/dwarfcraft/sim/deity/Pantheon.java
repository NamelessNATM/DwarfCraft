package com.dwarfcraft.sim.deity;

import com.dwarfcraft.sim.id.CivId;
import com.dwarfcraft.sim.id.DeityId;
import com.dwarfcraft.sim.lexicon.Lexicon;
import com.dwarfcraft.sim.name.NameComposer;
import com.dwarfcraft.sim.name.NameGrammar;
import com.dwarfcraft.sim.random.RandomScope;

import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * The gods one civilization's members worship: derived from the civilization, stored nowhere
 * (§59.7).
 *
 * <h2>Derived, for the reason a value block is derived</h2>
 *
 * <p>A pantheon is a pure function of a {@link CivId} and the pack that was loaded — its size, its
 * ids and its names all fall out of one hash of one id — so nothing writes it down and nothing can
 * come to disagree about it (§S3.1.2). What <em>is</em> written down is the
 * {@code DEITY} link a founder carries, because who a particular person worships and how strongly
 * is a roll that happened rather than a fact about the civilization.
 *
 * <p><b>Its stream is its own root and not a child of the founding's.</b> A pantheon has to be
 * rebuildable centuries later from a {@link CivId} alone, by a reader that has no access to the
 * founding's scope tree and no idea how many numbers the founding had drawn by the time it got
 * here. Rooting it at the civ's own id makes the derivation reproducible without a caller, which is
 * what "derived" has to mean if it is not to be "recomputed only in the place that first computed
 * it".
 *
 * <h2>What is DF's here, and what is ours</h2>
 *
 * <p><b>DF's pantheon comes out of the raws' spheres</b> — a people declares which domains its gods
 * cover and the generator mints one god per sphere it rolled, with a name built from that sphere's
 * word list. <b>We ship no spheres</b>, so the count is not derivable from anything a template
 * says, and {@link #SMALLEST} to {@link #LARGEST} is ours: chosen so that a ten-figure founder
 * cohort neither converges on one god nor scatters one worshipper per god, because the interesting
 * state — a settlement with a majority faith and a minority one — only exists between those.
 *
 * <p><b>A god is named through {@code NameTypes.PERSON}'s grammar</b>, which is also ours and is
 * the smaller of two divergences available. DF gives its gods their own name type; adopting that
 * would mean authoring a name-type row and a word palette for an object whose whole record is two
 * fields, and inventing a grammar is a bigger claim than reusing one. A god of a people bears a
 * name built the way that people's own names are built, in that people's tongue, and the day
 * spheres land is the day this gets a row of its own.
 */
public record Pantheon(CivId civ, List<Deity> gods) {
	/**
	 * The smallest pantheon a civilization can have. <b>Ours, not DF's</b> — see the class note.
	 * One god would make worship uniform across a settlement and the per-figure strength draw the
	 * only thing distinguishing two worshippers, which is not what §59.7 means by heterogeneous.
	 */
	public static final int SMALLEST = 5;

	/** The largest. Ours, and bounded below the cohort size for the reason {@link #SMALLEST} is. */
	public static final int LARGEST = 15;

	public Pantheon {
		Objects.requireNonNull(civ, "civ");
		gods = List.copyOf(Objects.requireNonNull(gods, "gods"));

		if (gods.isEmpty()) {
			throw new IllegalArgumentException("civilization " + civ.display() + " has a pantheon of "
					+ "no gods; a founder is minted with one DEITY link and a pantheon that could be "
					+ "empty would make that link's target conditional (§59.7)");
		}
	}

	/**
	 * The gods {@code civ}, a people speaking {@code language}, worships.
	 *
	 * <p>Takes no {@link RandomSource}. The stream is rooted at the civilization's own id, so two
	 * callers a thousand years apart with nothing in common but that id build the same pantheon —
	 * and so building one costs the caller's own stream nothing, which matters because the founding
	 * calls this in the middle of minting a cohort.
	 */
	public static Pantheon of(CivId civ, Identifier language, Lexicon lexicon, NameGrammar grammar) {
		Objects.requireNonNull(civ, "civ");
		Objects.requireNonNull(language, "language");
		Objects.requireNonNull(lexicon, "lexicon");
		Objects.requireNonNull(grammar, "grammar");

		List<Deity> gods = new ArrayList<>();

		try (RandomScope pantheon = RandomScope.root(civ.uuid().getMostSignificantBits(),
				"pantheon:" + Long.toUnsignedString(civ.uuid().getLeastSignificantBits()))) {
			RandomSource random = pantheon.random();
			int size = SMALLEST + random.nextInt(LARGEST - SMALLEST + 1);

			for (int ordinal = 0; ordinal < size; ordinal++) {
				gods.add(new Deity(DeityId.of(civ, ordinal),
						NameComposer.person(lexicon, language, grammar, random)));
			}
		}

		return new Pantheon(civ, gods);
	}

	/**
	 * The god {@code random} lands on. The draw a founder takes, and the reason worship inside one
	 * settlement is not uniform: it runs on the founding's stream rather than on the pantheon's, so
	 * ten founders of one civilization take ten independent draws over one fixed list.
	 */
	public Deity draw(RandomSource random) {
		Objects.requireNonNull(random, "random");
		return gods.get(random.nextInt(gods.size()));
	}

	/** The god under {@code id}, or empty if it belongs to some other civilization's pantheon. */
	public Optional<Deity> god(DeityId id) {
		Objects.requireNonNull(id, "id");

		for (Deity god : gods) {
			if (god.id().equals(id)) {
				return Optional.of(god);
			}
		}

		return Optional.empty();
	}

	public int size() {
		return gods.size();
	}

	@Override
	public String toString() {
		return "Pantheon[" + civ.display() + ", " + gods.size() + " gods]";
	}
}
