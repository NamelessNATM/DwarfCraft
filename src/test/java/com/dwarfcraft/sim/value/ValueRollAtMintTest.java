package com.dwarfcraft.sim.value;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.ethics.ShippedRegistries;
import com.dwarfcraft.sim.history.Civilization;
import com.dwarfcraft.sim.id.CivId;
import com.dwarfcraft.sim.name.Name;
import com.dwarfcraft.sim.race.CivTemplates;
import com.dwarfcraft.sim.race.ShippedCivTemplates;
import com.dwarfcraft.sim.region.RegionPos;

import net.minecraft.resources.Identifier;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

/**
 * T1.3: <b>one roll per value slot</b> (§S3.1.1, §1.1). The declaration decides which of the two
 * arms a value takes — absent range is the template's flat base, present range is a uniform draw
 * inside it — and this is where both arms are shown to be different arms.
 *
 * <h2>Why this does not run on the shipped peoples</h2>
 *
 * <p>{@code CivRecordTest} asserts the same rule over dwarves, and it has to: the mechanism must be
 * live in the pack we ship. But shipped data cannot <em>discriminate</em> it. Every dwarven band is
 * authored symmetrically around its base, every base sits in the same middle stretch of the scale,
 * and no two values share a band — so a mint that centred every draw on the base, or drew one offset
 * per civilization and applied it to every slot, would agree with the correct rule on every number
 * a dwarf can produce. Things that agree under current data are not the same rule.
 *
 * <p>So the fixtures here are pushed away from anything shipped, each shape aimed at one wrong mint:
 *
 * <ul>
 *   <li><b>Constants at the ends of the scale</b> (±50), outside every band any fixture declares —
 *       a mint that drew the unbanded arm anyway lands somewhere visible rather than somewhere
 *       plausible.
 *   <li><b>Bands with the base at an edge</b> rather than the centre — kills any reconstruction of
 *       the band from {@code base ± width/2}.
 *   <li><b>Two values sharing one band</b> — kills one roll per civ reused across slots, which is
 *       the defect §1.1's "per value slot" exists to exclude and the one shipped data hides best.
 *   <li><b>A band of zero width</b> — separates "flat because the declaration bands nothing" from
 *       "flat because the band has one member", which no shipped value distinguishes.
 *   <li><b>One value type declared both ways by two templates</b> — kills a mint keyed on the value
 *       type rather than on what the template says about it.
 * </ul>
 */
class ValueRollAtMintTest {
	private static final long SEED = 0x5E3D_1C7A_9B04_2F61L;

	/** A second world. The same ordinal there is a different civilization, so a different draw. */
	private static final long OTHER_SEED = 0x1A2B_3C4D_5E6F_7081L;

	/** How many civs of one template each assertion draws over. Wide bands need fewer; 5 need this. */
	private static final int CIVS = 240;

	private static final Identifier PINNED = id("fixture_pinned");
	private static final Identifier LOOSE = id("fixture_loose");

	/** The people both fixtures are founded by. Values come off the template, so it is a constant. */
	private static final Identifier ELF = id("elf");

	/** The pinned template's racial constants, at strengths no band it declares can produce. */
	private static final Identifier LAW = id("law");
	private static final Identifier TRUTH = id("truth");
	private static final Identifier PEACE = id("peace");

	/** Its banded values. POWER and COMMERCE share one band; NATURE's base is at the top of its. */
	private static final Identifier POWER = id("power");
	private static final Identifier COMMERCE = id("commerce");
	private static final Identifier NATURE = id("nature");
	private static final Identifier MERRIMENT = id("merriment");

	private static final Name NAME = new Name(id("elvish"), id("civ"),
			List.of(new Name.Part(id("iron"), id("noun"))));

	private Values values;
	private CivTemplates templates;

	@BeforeEach
	void loadFixtures(@TempDir Path pack) throws IOException {
		Path directory = pack.resolve("data/dwarfcraft/dwarfcraft/civ_template");
		Files.createDirectories(directory);

		Files.writeString(directory.resolve("fixture_pinned.json"), template(
				"\"dwarfcraft:law\": {\"base\": 50}, "
						+ "\"dwarfcraft:truth\": {\"base\": -50}, "
						+ "\"dwarfcraft:peace\": {\"base\": 0}, "
						+ "\"dwarfcraft:power\": {\"base\": -30, "
						+ "\"range\": {\"min\": -30, \"max\": -26}}, "
						+ "\"dwarfcraft:commerce\": {\"base\": -30, "
						+ "\"range\": {\"min\": -30, \"max\": -26}}, "
						+ "\"dwarfcraft:nature\": {\"base\": 30, "
						+ "\"range\": {\"min\": 26, \"max\": 30}}, "
						+ "\"dwarfcraft:merriment\": {\"base\": 7, "
						+ "\"range\": {\"min\": 7, \"max\": 7}}"));

		// The same two types the pinned template fixes, declared the other way round and the same way
		// round: law is where the two templates disagree about the rule, power is where they agree.
		Files.writeString(directory.resolve("fixture_loose.json"), template(
				"\"dwarfcraft:law\": {\"base\": 0, \"range\": {\"min\": -50, \"max\": 50}}, "
						+ "\"dwarfcraft:truth\": {\"base\": -50}, "
						+ "\"dwarfcraft:power\": {\"base\": -30, "
						+ "\"range\": {\"min\": -30, \"max\": -26}}"));

		values = ShippedRegistries.values();
		templates = ShippedCivTemplates.load(List.of(pack));
	}

	/**
	 * <b>The discriminating case.</b> One template, both arms, over the same civilizations: what it
	 * bands spreads across the band, and what it does not is the one number it declared — at ±50,
	 * where a draw that happened anyway could not pass for a constant.
	 */
	@Test
	void aBandlessValueIsFlatAcrossEveryCivAndABandedOneSpreadsAcrossItsBand() {
		assertEquals(Set.of(50), spread(PINNED, LAW),
				"law is bandless and two civs of one template disagree about it");
		assertEquals(Set.of(-50), spread(PINNED, TRUTH));
		assertEquals(Set.of(0), spread(PINNED, PEACE));

		assertEquals(bandOf(-30, -26), spread(PINNED, POWER),
				"power is banded -30..-26 and " + CIVS + " civs do not cover it");
		assertEquals(bandOf(26, 30), spread(PINNED, NATURE));
	}

	/**
	 * The declaration is the rule, not the type. One value type, two templates: fixed for one and
	 * spread for the other, over the same ids in the same world.
	 */
	@Test
	void theSameValueTypeIsAConstantForOnePeopleAndCharacterForAnother() {
		assertEquals(Set.of(50), spread(PINNED, LAW));

		Set<Integer> loose = spread(LOOSE, LAW);

		assertTrue(loose.size() > 50,
				() -> "law is banded across the whole scale and came out in " + loose.size()
						+ " strengths over " + CIVS + " civilizations");
		assertTrue(loose.stream().allMatch(strength -> ValueStrength.isValid(strength)), "off scale");
	}

	/**
	 * §1.1's "per value slot", which is the half shipped data cannot see: two values of one civ,
	 * declared across the identical band, are two draws and not one. A mint rolling one offset per
	 * civilization would put every pair on the diagonal — five outcomes where there are twenty-five.
	 */
	@Test
	void twoValuesSharingOneBandAreTwoRollsAndNotOne() {
		List<Integer> power = strengths(PINNED, POWER);
		List<Integer> commerce = strengths(PINNED, COMMERCE);
		Set<String> pairs = new LinkedHashSet<>();

		for (int civ = 0; civ < CIVS; civ++) {
			pairs.add(power.get(civ) + "/" + commerce.get(civ));
		}

		assertEquals(25, pairs.size(),
				() -> "power and commerce are drawn across one band and produced " + pairs.size()
						+ " of the 25 pairs; one roll per civ reused across slots produces 5");
	}

	/**
	 * A band of one member is a band, and its flatness comes from the width rather than from the
	 * arm the unbanded values take. The two look identical from outside and are not the same path.
	 */
	@Test
	void aZeroWidthBandIsARangeThatHappensToProduceOneValue() {
		assertTrue(declaration(PINNED, MERRIMENT).range().isPresent(),
				"merriment lost its band and this test now asserts the other arm");

		assertEquals(Set.of(7), spread(PINNED, MERRIMENT));
	}

	/**
	 * The draw is across the band, not around the base. Both fixtures put the base on an edge, so a
	 * mint centring on it would produce strengths off the far end — and one reading the base as a
	 * midpoint would never reach the other.
	 */
	@Test
	void theBandIsDrawnAcrossRatherThanCentredOnTheBase() {
		assertEquals(-30, declaration(PINNED, POWER).base());
		assertEquals(30, declaration(PINNED, NATURE).base());

		assertTrue(strengths(PINNED, POWER).stream().anyMatch(strength -> strength > -30),
				"every civ landed on power's base, which is the bottom of its band");
		assertTrue(strengths(PINNED, POWER).stream().noneMatch(strength -> strength < -30),
				"a civ was drawn below the bottom of power's band");

		assertTrue(strengths(PINNED, NATURE).stream().anyMatch(strength -> strength < 30));
		assertTrue(strengths(PINNED, NATURE).stream().noneMatch(strength -> strength > 30));
	}

	/**
	 * Deterministic in the civ id, and in nothing else the civ carries: two templates declaring one
	 * band give the same civ id the same strength, which is §S3.1.2's claim that the race is not a
	 * term in the digest. A template's contribution is the declaration this reads.
	 */
	@Test
	void theDrawIsAFunctionOfTheCivIdAndTheDeclarationAlone() {
		for (int ordinal = 0; ordinal < 8; ordinal++) {
			CivId id = CivId.of(SEED, ordinal);

			assertEquals(civ(id, PINNED).values(values, templates).strength(POWER),
					civ(id, LOOSE).values(values, templates).strength(POWER),
					"two templates declaring one band drew one id differently");

			assertEquals(civ(id, PINNED).values(values, templates),
					civ(id, PINNED).values(values, templates),
					"the same civilization was asked twice and answered twice");
		}
	}

	/** A different world seed is a different civilization, so a different character. */
	@Test
	void theSameOrdinalInAnotherWorldIsAnotherCivilization() {
		List<Integer> here = new ArrayList<>();
		List<Integer> there = new ArrayList<>();

		for (int ordinal = 0; ordinal < 32; ordinal++) {
			here.add(civ(CivId.of(SEED, ordinal), LOOSE).values(values, templates)
					.strength(LAW).getAsInt());
			there.add(civ(CivId.of(OTHER_SEED, ordinal), LOOSE).values(values, templates)
					.strength(LAW).getAsInt());
		}

		assertNotEquals(here, there, "two worlds minted the same civilizations");
	}

	/**
	 * The mint fills the taxonomy we arrived at and not DF's array: 33 slots, with the 31 its parser
	 * never reaches left unbuilt (§1.1). A civ's block is complete over them, because this tier is
	 * what its members inherit by falling through — a slot missing here is neutral for a whole
	 * people rather than absent from one record.
	 */
	@Test
	void aShippedCivIsMintedOverThirtyThreeSlots() {
		CivTemplates shipped = ShippedCivTemplates.load();

		assertEquals(33, values.size(), "Entry 7's value taxonomy");
		assertEquals(33, civ(CivId.of(SEED, 0), id("mountain")).values(values, shipped).size(),
				"a dwarven civilization is minted short of a value its template declares");
	}

	/** Every strength one template's civs hold {@code type} at, over {@link #CIVS} of them. */
	private Set<Integer> spread(Identifier template, Identifier type) {
		return new TreeSet<>(strengths(template, type));
	}

	private List<Integer> strengths(Identifier template, Identifier type) {
		List<Integer> held = new ArrayList<>(CIVS);

		for (int ordinal = 0; ordinal < CIVS; ordinal++) {
			held.add(civ(CivId.of(SEED, ordinal), template).values(values, templates)
					.strength(type)
					.orElseThrow(() -> new AssertionError(template + " holds no position on " + type)));
		}

		return held;
	}

	private ValueDeclaration declaration(Identifier template, Identifier type) {
		return templates.get(template).orElseThrow().values().get(type)
				.orElseThrow(() -> new AssertionError(template + " declares nothing about " + type));
	}

	/** A civilization of {@code template}, founded by the elves — whose people is not a term here. */
	private static Civilization civ(CivId id, Identifier template) {
		return Civilization.founded(id, template, ELF, NAME, 1);
	}

	private static Set<Integer> bandOf(int min, int max) {
		Set<Integer> band = new TreeSet<>();

		for (int strength = min; strength <= max; strength++) {
			band.add(strength);
		}

		return band;
	}

	/** A well-formed civ template, founded by the shipped elves, carrying {@code values} verbatim. */
	/**
	 * A well-formed template of the shape this test needs. The site-shaping half is required (F1.4)
	 * and is not what is under test here; it is the smallest legal block, and "smallest" is one
	 * biome rather than none, because an empty list is the restrictive answer rather than the
	 * unopinionated one.
	 */
	private static String template(String values) {
		return "{\"default_site_type\": \"dwarfcraft:forest_retreat\", "
				+ "\"biome_support\": {\"minecraft:forest\": 100}, "
				+ "\"start_biome\": [\"minecraft:forest\"], "
				+ "\"settlement_biome\": [\"minecraft:forest\"], "
				+ "\"likes_site\": [\"dwarfcraft:forest_retreat\"], "
				+ "\"tolerates_site\": [\"dwarfcraft:forest_retreat\"], "
				+ "\"farming\": {\"indoor_farming\": false, \"outdoor_farming\": true, "
				+ "\"indoor_orchards\": false, \"outdoor_orchards\": true}, "
				+ "\"races\": [\"dwarfcraft:elf\"], "
				+ "\"positions\": [\"dwarfcraft:archon\"], "
				+ "\"ethics\": {\"dwarfcraft:theft\": \"dwarfcraft:acceptable\"}, "
				+ "\"values\": {" + values + "}}";
	}

	private static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath("dwarfcraft", path);
	}
}
