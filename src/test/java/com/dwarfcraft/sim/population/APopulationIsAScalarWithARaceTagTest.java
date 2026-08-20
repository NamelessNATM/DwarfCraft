package com.dwarfcraft.sim.population;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.harness.SourceScan;
import com.dwarfcraft.sim.id.RegionId;
import com.dwarfcraft.sim.id.SiteId;

import net.minecraft.resources.Identifier;

import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.lang.reflect.RecordComponent;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * F1.3's guard: <b>exactly one population record and one inhabitant record per founded site</b>
 * (§59.5).
 *
 * <p>DF writes one {@code entity_population} and one {@code world_site_inhabitant} per site and
 * <b>never one per race or caste</b> — provable from its allocation census rather than argued from
 * its design. The two records are one object here because DF moves them in lockstep, so what this
 * asserts is the cardinality: one headcount, one race tag, one pair.
 *
 * <p><b>The guard is the type, and the tests are here to keep it that way.</b> The shape this
 * replaces stored a list of per-race headcounts, so founding a site holding two peoples was a loop
 * anybody could write and nothing would refuse. A list cannot come back without one of the
 * assertions below going red, and each absence is asserted alongside the presence of what a pool
 * <em>does</em> carry, so a rename cannot quietly satisfy it.
 */
class APopulationIsAScalarWithARaceTagTest {
	private static final long SEED = 0x0F1_3000_0000_0001L;
	private static final RegionId REGION = RegionId.of(SEED, 3, -7);
	private static final SiteId HALL = SiteId.of(REGION, 0);

	private static final Identifier DWARF = race("dwarf");

	/** The record's own side of it: four components, one of each, and no collection among them. */
	@Test
	void aStoredPoolIsOneHeadcountWithOneRaceTagAndOnePair() {
		List<String> components = Arrays.stream(PopulationPoolData.SitePool.class.getRecordComponents())
				.map(RecordComponent::getName)
				.toList();

		assertEquals(List.of("site", "race", "base", "current"), components,
				"a site's stored population is one race tag and the pair (§59.5)");

		for (RecordComponent component : PopulationPoolData.SitePool.class.getRecordComponents()) {
			assertFalse(Iterable.class.isAssignableFrom(component.getType()),
					() -> "a pool's " + component.getName() + " is a collection; a site holds one "
							+ "headcount, and a list of them is the shape that lets a founding write "
							+ "one per race");
		}
	}

	/**
	 * And the door's side. The race arrives as one argument next to one count, so "one population
	 * record per site" is not something a founding has to remember to do — there is no second record
	 * it could write, and no loop it could write one in.
	 */
	@Test
	void theEstablishingDoorTakesOneRaceAndOneNumber() {
		List<Method> doors = Arrays.stream(PopulationPoolData.class.getDeclaredMethods())
				.filter(method -> Modifier.isPublic(method.getModifiers()))
				.filter(method -> method.getName().equals("establish"))
				.toList();

		assertEquals(1, doors.size(), "a site is established through one door or through none");
		assertEquals(List.of(SiteId.class, Identifier.class, int.class),
				List.of(doors.getFirst().getParameterTypes()),
				"establishing takes a site, the one people who live there, and how many of them");
	}

	/**
	 * Behaviourally, at the door: a founding writes the race, the headcount and the base in one act,
	 * and the two halves of the pair are equal at birth because DF's are — a single 8-byte store on
	 * every creation arm, never set independently.
	 */
	@Test
	void aFoundingWritesTheRaceAndBothHalvesOfThePairAtOnce() {
		PopulationPoolData pools = new PopulationPoolData();
		pools.establish(HALL, DWARF, 100);

		assertEquals(1, pools.siteCount());
		assertEquals(1, pools.pools().size(), "one record per founded site");
		assertEquals(Optional.of(DWARF), pools.pools().getFirst().race());
		assertEquals(100, pools.pools().getFirst().base());
		assertEquals(100, pools.pools().getFirst().current(),
				"current and base are always equal at birth (§59.5)");
	}

	/**
	 * The base is write-once, so nothing in the build may move one. Promotion is the mechanism that
	 * eventually does — {@code current = base + 100 × infrastructure[TOWN]} — and it is not built; a
	 * setter appearing before it is a base moving for a reason nobody named.
	 */
	@Test
	void nothingWritesABaseExceptTheFounding() {
		String pool = SourceScan.code(read("src/main/java/com/dwarfcraft/sim/population/PopulationPoolData.java"));

		assertTrue(pool.contains("new Pool(race, population, population)"),
				"the founding no longer writes the pair, so the absences below assert nothing");
		assertTrue(pool.contains("private final int base"),
				"a pool's base is no longer final; write-once is what makes it a base rather than a "
						+ "second current");

		// The field being final is what makes it write-once inside the class; this is the other
		// half — no re-bounding door outside it. v1 had one, and nothing ever called it.
		assertEquals(Set.of(), SourceScan.filesMatching(Pattern.compile("setCapacity|setBase|reBound")),
				"something in the build re-bounds a settlement. A base is write-once until market "
						+ "promotion lands, and promotion is then its only writer (§59.5)");
	}

	private static String read(String path) {
		try {
			return java.nio.file.Files.readString(java.nio.file.Path.of(path));
		} catch (java.io.IOException failure) {
			throw new java.io.UncheckedIOException("cannot read " + path, failure);
		}
	}

	private static Identifier race(String path) {
		return Identifier.fromNamespaceAndPath("dwarfcraft", path);
	}
}
