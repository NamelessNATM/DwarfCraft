package com.dwarfcraft.sim.site;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.ethics.ShippedRegistries;
import com.dwarfcraft.sim.harness.SourceScan;
import com.dwarfcraft.sim.history.Civilization;
import com.dwarfcraft.sim.history.Incumbency;
import com.dwarfcraft.sim.id.GovernmentId;
import com.dwarfcraft.sim.race.CivTemplates;
import com.dwarfcraft.sim.race.ShippedCivTemplates;
import com.dwarfcraft.sim.value.Values;

import net.minecraft.resources.Identifier;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;

/**
 * F2.6's conditional arm and its input: <b>positions are deep-copied only for a government not
 * seated at a fortress, and whether it is a fortress is the only thing the site says</b> (§S3.5,
 * §S3.5.1, §59.8).
 *
 * <p>DF's mint reads the site six ways and five of them are linkage, which is the caller's work on
 * every founding path. What is left is one {@code sete(type == 8 Fortress)} suppressing the position
 * copy — so the arm is reproduced rather than smoothed, and the narrowness of the input is asserted
 * structurally rather than trusted.
 */
class AFortressGovernmentInheritsNoOfficesTest {
	private static final Path MINT =
			Path.of("src/main/java/com/dwarfcraft/sim/site/GovernmentMint.java");

	private static final CivTemplates TEMPLATES = ShippedCivTemplates.load();

	private static final Values VALUES = ShippedRegistries.values();

	/**
	 * The general arm. The roster is copied whole and <b>in declaration order</b>, which is not
	 * cosmetic: the law-making office is defined as the last entry, so a mint that sorted or reversed
	 * the list would hand the government a different throne from its parent's (§S3.1).
	 */
	@Test
	void anOrdinarySeatInheritsTheWholeRosterInOrder() {
		Civilization parent = Fixtures.civilization("mountain", "dwarf", 0);

		assertEquals(parent.template(TEMPLATES).orElseThrow().positions(),
				derive(parent, SiteTypes.MOUNTAIN_HALL).positions());
	}

	/** The conditional arm: no offices at all, rather than a shorter roster. */
	@Test
	void aFortressSeatInheritsNoOfficesAtAll() {
		Civilization parent = Fixtures.civilization("mountain", "dwarf", 0);
		SiteGovernment fortress = derive(parent, SiteTypes.FORTRESS);

		assertEquals(List.of(), fortress.positions());

		// And the bit changes nothing else. A mint that armed on the type more widely than the
		// position copy would still pass the assertion above.
		SiteGovernment hall = derive(parent, SiteTypes.MOUNTAIN_HALL);

		assertEquals(hall.template(), fortress.template());
		assertEquals(hall.race(), fortress.race());
		assertEquals(hall.values(), fortress.values());
		assertFalse(hall.positions().isEmpty(),
				"the general arm inherits nothing either, so the fortress assertion is vacuous");
	}

	/**
	 * <b>A dark fortress is not a fortress.</b> DF's DarkFortress is type 1 and its Fortress is type
	 * 8, and the suppression is on 8 alone — so a goblin civilization's site government keeps its
	 * warlord, its lasher, its snatcher and its demon. A predicate written against the word rather
	 * than the type would leave every goblin site in the world headless, and nothing else in the
	 * build would notice.
	 */
	@Test
	void aDarkFortressIsNotOne() {
		Civilization goblins = Fixtures.civilization("evil", "goblin", 3);

		assertFalse(SiteTypes.isFortress(SiteTypes.DARK_FORTRESS));
		assertTrue(SiteTypes.isFortress(SiteTypes.FORTRESS));
		assertEquals(goblins.template(TEMPLATES).orElseThrow().positions(),
				derive(goblins, SiteTypes.DARK_FORTRESS).positions());
	}

	/**
	 * The input is one type id, and the site cannot be reached through it. A {@code Site} parameter
	 * would put the position, the maker and the depth pair in reach of a function that must not read
	 * them — and the natural implementation reads what it is handed, which is why this is a guard.
	 */
	@Test
	void theMintTakesNoSiteAndAsksTheTypeOneQuestion() {
		for (Method method : GovernmentMint.class.getDeclaredMethods()) {
			for (Class<?> parameter : method.getParameterTypes()) {
				assertFalse(parameter.getPackageName().equals(Site.class.getPackageName())
								&& !parameter.equals(Identifier.class),
						() -> "GovernmentMint." + method.getName() + " takes a " + parameter
								.getSimpleName() + ". The site contributes exactly one bit to the "
								+ "derivation copy; everything else it is read for is linkage, and "
								+ "that is the caller's on every founding path (§59.9)");
			}
		}

		String code = SourceScan.code(read(MINT));

		assertTrue(code.contains("SiteTypes.isFortress("),
				"the mint no longer tests the fortress bit, so the absences below assert nothing");

		for (String reach : List.of("SiteTypes.MOUNTAIN_HALL", "SiteTypes.FOREST_RETREAT",
				"SiteTypes.DARK_FORTRESS", "SiteTypes.CAVE", "SiteTypes.FORTRESS", "SiteId",
				".position()", "maker", "depth", "Farming", "SiteLinks", "EntitySiteLink")) {
			assertFalse(code.contains(reach),
					() -> "the government mint names " + reach + ". The only question it may ask of "
							+ "a site is whether it is a fortress, and it may ask it once — a second "
							+ "type test here is a per-type government the entry found nothing of");
		}
	}

	/**
	 * Offices, never incumbents (§3.2, §59.6). The derivation produces the roster and seats nobody;
	 * the universal vacancy pass fills every seat immediately afterwards, and derive-empty-then-fill
	 * is one mechanism rather than an ordering that happens to hold.
	 *
	 * <p>A vacancy is the absence of an {@link com.dwarfcraft.sim.history.Incumbency} rather than a
	 * record holding nobody, so "zero incumbents" is asserted as the mint not being able to write
	 * one: it names no assignment type, and there is no store it could put one in.
	 */
	@Test
	void everySeatIsDerivedEmpty() {
		String code = SourceScan.code(read(MINT));

		for (String seating : List.of("Incumbency", "FigureId", "Reign", "holder", "seated",
				"lawMakingOffice")) {
			assertFalse(code.contains(seating),
					() -> "the government mint names " + seating + ". The derivation copy carries the "
							+ "position roster and never the assignments — every seat starts vacant, "
							+ "including the law-making one, and the vacancy pass is what fills them");
		}

		assertTrue(Arrays.stream(SiteGovernment.class.getRecordComponents())
						.noneMatch(component -> component.getType().equals(Incumbency.class)),
				"a site government stores an incumbency; an office with no incumbent is not a fact "
						+ "worth a row, and one row per office per government would store nothing");
	}

	private static SiteGovernment derive(Civilization parent, Identifier siteType) {
		return GovernmentMint.derive(GovernmentId.of(Fixtures.SITE, 0), parent, TEMPLATES, VALUES,
				siteType);
	}

	private static String read(Path path) {
		try {
			return Files.readString(path);
		} catch (IOException failure) {
			throw new UncheckedIOException("cannot read " + path.toAbsolutePath(), failure);
		}
	}
}
