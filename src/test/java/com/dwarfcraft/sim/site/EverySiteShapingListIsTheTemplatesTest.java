package com.dwarfcraft.sim.site;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.race.CivTemplate;
import com.dwarfcraft.sim.race.CivTemplates;
import com.dwarfcraft.sim.race.Race;
import com.dwarfcraft.sim.race.ShippedCivTemplates;
import com.dwarfcraft.sim.race.ShippedRaces;

import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.biome.Biomes;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.lang.reflect.Field;
import java.lang.reflect.RecordComponent;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Set;

/**
 * F1.4: <b>every site-shaping list is a statement a civilization template makes</b>, and a people
 * makes none of them (§59.2, §59.4).
 *
 * <p>The direction is the whole point. This project has already put a civ template on a race once
 * and had to move it (T2.4b), and the reason it was wrong is the reason a biome list would be:
 * <b>one template can be founded by several peoples</b>, so a founding rule held by a people is a
 * rule two founders of one civilization can disagree about. Asserted from both ends — the record
 * that must not grow the field, and the loader that must refuse a file writing it.
 */
class EverySiteShapingListIsTheTemplatesTest {
	private static final CivTemplates TEMPLATES = ShippedCivTemplates.load();

	private static final Identifier MOUNTAIN = id("mountain");
	private static final Identifier FOREST = id("forest");
	private static final Identifier EVIL = id("evil");

	/**
	 * The words a site-shaping field would be spelled with, in any of the shapes it could arrive in.
	 * Crude on purpose: a guard that only knew the exact names {@link SiteShaping} uses today would
	 * pass on {@code homeBiomes}, which is the same field under a name somebody preferred.
	 */
	private static final Set<String> SITE_SHAPING_WORDS =
			Set.of("biome", "site", "settle", "found", "farm", "orchard", "tolerat", "likes");

	/** The record scan. A people says what it is and how long it lives, and nothing about ground. */
	@Test
	void theRaceRecordCarriesNoSiteShapingComponent() {
		for (RecordComponent component : Race.class.getRecordComponents()) {
			assertFalse(
					component.getType() == SiteShaping.class || component.getType() == BiomeSupport.class
							|| component.getType() == SiteShaping.FarmingGates.class,
					() -> "Race." + component.getName() + " is site-shaping data on a people; it "
							+ "belongs on the template, because one template can be founded by several "
							+ "peoples and they cannot be allowed to disagree about where it stands");

			String name = component.getName().toLowerCase(Locale.ROOT);

			for (String word : SITE_SHAPING_WORDS) {
				assertFalse(name.contains(word), () -> "Race." + component.getName()
						+ " reads as site-shaping data on a people (F1.4)");
			}
		}
	}

	/**
	 * The other end, and the one a pack author actually meets. {@code RaceLoader}'s whitelist is
	 * what makes this loud: a race file that writes a founding rule fails the reload naming the
	 * field, rather than carrying a list nothing will ever read.
	 */
	@Test
	void aRaceFileDeclaringASiteShapingFieldFailsTheReload(@TempDir Path pack) throws IOException {
		Path races = pack.resolve("data/dwarfcraft/dwarfcraft/race");
		Files.createDirectories(races);
		Files.writeString(races.resolve("elf.json"), "{\"language\": \"dwarfcraft:elven\", "
				+ "\"adult_age\": 20, \"maturity_age\": 20, "
				+ "\"start_biome\": [\"minecraft:forest\"]}");

		IllegalStateException refused = assertThrows(IllegalStateException.class,
				() -> ShippedRaces.load(java.util.List.of(pack)));

		assertTrue(refused.getMessage().contains("start_biome"),
				() -> "the failure does not name the field to delete: " + refused.getMessage());
	}

	/** All three ship all of it. A shipped people that founds nowhere is a world with no history. */
	@Test
	void everyShippedTemplateDeclaresEveryList() {
		for (Identifier id : TEMPLATES.ids()) {
			SiteShaping shaping = shaping(id);

			assertFalse(shaping.foundBiomes().isEmpty(),
					() -> id + " may found nowhere; an empty list is the restrictive answer and no "
							+ "shipped template means it");
			assertFalse(shaping.settleBiomes().isEmpty(), () -> id + " may settle nowhere");
			assertFalse(shaping.toleratedSites().isEmpty(), () -> id + " will live nowhere");
			assertFalse(shaping.support().isEmpty(), () -> id + " wants no biome in particular");
		}
	}

	/**
	 * The typo guard, and it is a test rather than a load rule for the reason the value table's
	 * completeness is: the biome registry lives on a level and the template loader is a reload
	 * listener, so nothing at load time has both tables in hand. Here they are both in hand, and a
	 * pack may still name a biome only it ships.
	 */
	@Test
	void everyBiomeAShippedTemplateNamesIsARealBiome() {
		Set<Identifier> vanilla = vanillaBiomes();

		for (Identifier id : TEMPLATES.ids()) {
			SiteShaping shaping = shaping(id);
			Set<Identifier> named = new LinkedHashSet<>(shaping.foundBiomes());
			named.addAll(shaping.settleBiomes());
			named.addAll(shaping.support().biomes());

			for (Identifier biome : named) {
				assertTrue(vanilla.contains(biome),
						() -> id + " names " + biome + ", which is not a biome this game has");
			}
		}
	}

	/**
	 * Every biome a shipped template will stand in is worth something to it. Not a load rule — a
	 * weight of zero is legal and means "no pull", which leaves the tie-break to decide — but a
	 * <em>shipped</em> filter row with no weight behind it is a line somebody forgot to finish.
	 */
	@Test
	void everyBiomeAShippedTemplateWillStandInCarriesAWeight() {
		for (Identifier id : TEMPLATES.ids()) {
			SiteShaping shaping = shaping(id);

			for (Identifier biome : shaping.settleBiomes()) {
				assertTrue(shaping.support().weight(biome) > 0,
						() -> id + " will settle in " + biome + " and gives it no support weight");
			}
		}
	}

	/** Founding is the narrower question: nowhere is foundable that is not also settleable. */
	@Test
	void whereAPeopleMayFoundIsAlsoWhereItMaySettle() {
		for (Identifier id : TEMPLATES.ids()) {
			SiteShaping shaping = shaping(id);

			for (Identifier biome : shaping.foundBiomes()) {
				assertTrue(shaping.canSettleIn(biome),
						() -> id + " may found in " + biome + " and may not settle there; the first "
								+ "site of a civilization is a site");
			}
		}
	}

	/**
	 * DF's whole texture in one assertion. Vanilla distinguishes the two biome arrays exactly once
	 * and it is the dwarves — found in the mountains, expand into forest and grassland — and that
	 * one distinction is why you meet dwarves everywhere and find their capitals in the peaks.
	 * Reproduced here, so a tidying pass that collapsed the pair would fail rather than flatten a
	 * people.
	 */
	@Test
	void onlyTheDwarvesFoundSomewhereNarrowerThanTheyLive() {
		assertTrue(shaping(MOUNTAIN).settleBiomes().size() > shaping(MOUNTAIN).foundBiomes().size(),
				"the dwarves stopped coming from the mountains");
		assertEquals(shaping(FOREST).foundBiomes(), shaping(FOREST).settleBiomes(),
				"the elves narrowed their founding; only one people is meant to");
		assertTrue(shaping(EVIL).settleBiomes().containsAll(shaping(EVIL).foundBiomes()));
	}

	/** The held type is not something anybody wants, for the reason nobody founds one. */
	@Test
	void noShippedTemplateWantsTheHeldCaveType() {
		for (Identifier id : TEMPLATES.ids()) {
			assertFalse(shaping(id).likes(SiteTypes.CAVE), () -> id + " would conquer a cave");
			assertFalse(shaping(id).tolerates(SiteTypes.CAVE), () -> id + " would live in a cave");
		}
	}

	/**
	 * Immutable after the registry load, and asserted on the object the loader actually produced
	 * rather than on one built here — the copy is made in the compact constructor, so a template
	 * that skipped it would still look right in a unit test that handed it a fresh list.
	 */
	@Test
	void aLoadedTemplateCannotBeEdited() {
		SiteShaping shaping = shaping(MOUNTAIN);

		assertThrows(UnsupportedOperationException.class,
				() -> shaping.foundBiomes().add(id("nowhere")));
		assertThrows(UnsupportedOperationException.class,
				() -> shaping.settleBiomes().clear());
		assertThrows(UnsupportedOperationException.class,
				() -> shaping.likedSites().add(SiteTypes.CAVE));
		assertThrows(UnsupportedOperationException.class,
				() -> shaping.toleratedSites().remove(SiteTypes.MOUNTAIN_HALL));
		assertThrows(UnsupportedOperationException.class,
				() -> shaping.support().biomes().clear());
	}

	private static SiteShaping shaping(Identifier id) {
		return template(id).siteShaping();
	}

	private static CivTemplate template(Identifier id) {
		return TEMPLATES.get(id).orElseThrow(() -> new AssertionError("no " + id + " loaded"));
	}

	/** Every biome id vanilla declares, read off the constants rather than off a loaded registry. */
	private static Set<Identifier> vanillaBiomes() {
		Set<Identifier> biomes = new HashSet<>();

		for (Field field : Biomes.class.getFields()) {
			if (!ResourceKey.class.isAssignableFrom(field.getType())) {
				continue;
			}

			try {
				biomes.add(((ResourceKey<?>) field.get(null)).identifier());
			} catch (IllegalAccessException unreachable) {
				throw new AssertionError(unreachable);
			}
		}

		assertFalse(biomes.isEmpty(), "no vanilla biome constants were read; the guard is vacuous");
		return biomes;
	}

	private static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath("dwarfcraft", path);
	}
}
