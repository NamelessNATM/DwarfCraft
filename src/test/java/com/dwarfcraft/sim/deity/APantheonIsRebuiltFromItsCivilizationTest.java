package com.dwarfcraft.sim.deity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.id.CivId;
import com.dwarfcraft.sim.id.DeityId;
import com.dwarfcraft.sim.lexicon.Lexicon;
import com.dwarfcraft.sim.lexicon.ShippedLexicon;
import com.dwarfcraft.sim.name.NameGrammar;
import com.dwarfcraft.sim.name.ShippedNameTypes;
import com.dwarfcraft.sim.race.ShippedRaces;
import com.dwarfcraft.sim.region.RegionTables;

import net.minecraft.resources.Identifier;

import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;

/**
 * F2.9: a pantheon is a function of the civilization that has it, and of nothing else (§59.7).
 *
 * <p>That is what lets the gods stay out of the save. What is written down is the {@code DEITY} link
 * a founder carries — a target id and a strength that was rolled — and the god behind that id is
 * rebuilt on demand from the {@link CivId} alone. <b>If the derivation is not total and not
 * reproducible, every worship link in every save is a dangling reference</b>, so the two properties
 * asserted here are the ones the storage decision rests on.
 */
class APantheonIsRebuiltFromItsCivilizationTest {
	private static final long SEED = 0xDE1_7000L;

	private static final RegionTables TABLES = RegionTables.of(
			ShippedLexicon.load(), ShippedNameTypes.load(), ShippedRaces.load());

	private static final Lexicon LEXICON = TABLES.requireLexicon();

	private static final NameGrammar GRAMMAR = TABLES.requireGrammar();

	private static final Identifier DWARVEN = tongueOf("dwarf");

	/**
	 * <b>The same civilization always has the same gods, whoever asks and whenever.</b> Built from
	 * nothing but the id — no caller's stream, no draw order, no state — so a reader five hundred
	 * years and one save later resolves a worship link to the god it was written against.
	 */
	@Test
	void oneCivilizationAlwaysHasOnePantheon() {
		CivId mountainhome = CivId.of(SEED, 0);

		Pantheon first = Pantheon.of(mountainhome, DWARVEN, LEXICON, GRAMMAR);
		Pantheon again = Pantheon.of(mountainhome, DWARVEN, LEXICON, GRAMMAR);

		assertEquals(first, again,
			"one civilization built two different pantheons, so every DEITY link in every save "
					+ "points at a god that may not be there on the next load (§59.7)");

		assertEquals(first.gods().size(), again.gods().size());

		for (Deity god : first.gods()) {
			assertEquals(god, again.god(god.id()).orElseThrow(
					() -> new AssertionError("a god of this pantheon does not resolve inside it")));
		}
	}

	/**
	 * <b>And two civilizations do not share one.</b> The gods of a people's polity are its own; an id
	 * derived from anything coarser — the world, the race — would make every dwarven civilization in
	 * a world worship the same list and the {@code +100000} of worship heterogeneity vanish.
	 */
	@Test
	void twoCivilizationsHaveTwoPantheons() {
		Pantheon one = Pantheon.of(CivId.of(SEED, 0), DWARVEN, LEXICON, GRAMMAR);
		Pantheon other = Pantheon.of(CivId.of(SEED, 1), DWARVEN, LEXICON, GRAMMAR);

		assertNotEquals(one, other, "two civilizations of one world share a pantheon");

		Set<DeityId> ids = new HashSet<>();
		one.gods().forEach(god -> ids.add(god.id()));

		for (Deity god : other.gods()) {
			assertTrue(ids.add(god.id()),
				"two civilizations name the same god id; a deity is derived from the civilization "
						+ "and an ordinal, so a collision means the parent is not in the hash");
		}
	}

	/** Never empty, because a founder's one worship link has to have somewhere to point. */
	@Test
	void everyPantheonHasGodsInIt() {
		for (int ordinal = 0; ordinal < 32; ordinal++) {
			Pantheon pantheon = Pantheon.of(CivId.of(SEED, ordinal), DWARVEN, LEXICON, GRAMMAR);

			assertTrue(pantheon.size() >= Pantheon.SMALLEST && pantheon.size() <= Pantheon.LARGEST,
				"a pantheon of " + pantheon.size() + " gods, outside " + Pantheon.SMALLEST + ".."
						+ Pantheon.LARGEST);
		}
	}

	private static Identifier tongueOf(String race) {
		return TABLES.races().get(Identifier.fromNamespaceAndPath("dwarfcraft", race))
				.orElseThrow(() -> new AssertionError("no shipped people " + race))
				.language();
	}
}
