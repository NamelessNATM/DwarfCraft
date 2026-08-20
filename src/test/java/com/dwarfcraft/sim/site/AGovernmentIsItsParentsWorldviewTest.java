package com.dwarfcraft.sim.site;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.ethics.ShippedRegistries;
import com.dwarfcraft.sim.history.Civilization;
import com.dwarfcraft.sim.id.GovernmentId;
import com.dwarfcraft.sim.race.CivTemplates;
import com.dwarfcraft.sim.race.ShippedCivTemplates;
import com.dwarfcraft.sim.value.ValueProfile;
import com.dwarfcraft.sim.value.Values;

import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.Identifier;

import org.junit.jupiter.api.Test;

import java.lang.reflect.RecordComponent;
import java.util.Arrays;
import java.util.List;

/**
 * F2.6's copy guard: <b>a derived entity begins as its parent's worldview, never its estate</b>
 * (§S3.5.1, §59.8).
 *
 * <p>The two halves are asserted against each other, because either alone passes on the wrong code.
 * "It copied the template" is green on a mint that copied the whole civilization, and "it has no
 * parent field" is green on a mint that copied nothing at all. So every item §S3.5.1 lists as copied
 * is checked present <em>and</em> checked to be the parent's rather than a fresh one, and every item
 * it lists as not copied is checked absent from the record.
 */
class AGovernmentIsItsParentsWorldviewTest {
	private static final CivTemplates TEMPLATES = ShippedCivTemplates.load();

	private static final Values VALUES = ShippedRegistries.values();

	/**
	 * The template pointer is <b>shared, not deep-copied</b>, and the assertion is identity rather
	 * than equality. That is what carries the rest of §S3.5.1's copy list on this tree: the ethics
	 * block, the roster and the value declarations all live on the one block, so a government and its
	 * parent cannot come to disagree about any of them (§S3.1).
	 */
	@Test
	void theTemplateIsTheParentsOwnBlockAndNotACopyOfIt() {
		Civilization parent = Fixtures.civilization("mountain", "dwarf", 0);
		SiteGovernment government = derive(parent, SiteTypes.MOUNTAIN_HALL);

		assertEquals(parent.template(), government.template());
		assertSame(parent.template(TEMPLATES).orElseThrow(),
				government.template(TEMPLATES).orElseThrow(),
				"the government dereferenced a different template instance from its parent's, so the "
						+ "two can be given different ethics by anything that edits one");
		assertSame(parent.template(TEMPLATES).orElseThrow().ethics(),
				government.ethics(TEMPLATES).orElseThrow(),
				"a government criminalises something other than what its people does");
	}

	/** Race is copied outright: it is a second fact from the template, not derivable from it (T2.4b). */
	@Test
	void thePeopleIsCopied() {
		Civilization parent = Fixtures.civilization("forest", "elf", 1);

		assertEquals(parent.race(), derive(parent, SiteTypes.FOREST_RETREAT).race());
	}

	/**
	 * The one item stored as a value, and the one that could have gone wrong invisibly.
	 *
	 * <p>A civilization's block is a function of its <em>own</em> id (§S3.1.2). A government that
	 * derived one from its own id would produce a complete, correctly-typed, plausible profile that
	 * was nobody's inheritance — so this asserts the numbers are the parent's, and that two
	 * governments of two parents do not share them, which is what separates a copy from a constant.
	 */
	@Test
	void theValueBlockIsTheParentsAndNotAFreshRoll() {
		Civilization first = Fixtures.civilization("mountain", "dwarf", 0);
		Civilization second = Fixtures.civilization("mountain", "dwarf", 7);

		ValueProfile inherited = derive(first, SiteTypes.MOUNTAIN_HALL).values();

		assertEquals(first.values(VALUES, TEMPLATES), inherited);
		assertFalse(inherited.isEmpty(), "the inherited block is empty, so the equality above holds "
				+ "between two nothings and would hold for a mint that copied no values at all");
		assertNotEquals(second.values(VALUES, TEMPLATES), inherited,
				"two civilizations of one people handed their governments the same block, so what "
						+ "was copied is the template's declarations rather than the parent's draw");
	}

	/**
	 * The snapshot has no back-reference. What an entity inherited is unrecoverable from the entity
	 * afterwards, so nothing on the record names the civilization it came from, and nothing names the
	 * site either — which is the link list's answer and never a field (§59.9, D12).
	 */
	@Test
	void theRecordNamesNeitherItsParentNorItsEstate() {
		List<String> components = Arrays.stream(SiteGovernment.class.getRecordComponents())
				.map(RecordComponent::getName)
				.toList();

		assertEquals(List.of("id", "template", "race", "values", "positions"), components,
				"the government record's shape moved; every absence below is asserted against this list");

		for (String forbidden : List.of("parent", "civ", "civilization", "maker", "founder", "site",
				"name", "seat", "span", "links", "holder", "incumbent", "law", "diplomacy", "honors",
				"resources", "beliefs")) {
			assertFalse(components.contains(forbidden),
					() -> "a site government carries a " + forbidden + " field. §S3.5.1's copy is a "
							+ "one-shot snapshot with no back-reference, and its not-copied list — "
							+ "belief systems, resources, position assignments, law, diplomacy, "
							+ "honors, artifact claims, site links, entity links, id, name — is "
							+ "load-bearing rather than incidental");
		}
	}

	/** It is written down as it stands, value block and all. */
	@Test
	void aGovernmentSurvivesASave() {
		SiteGovernment government =
				derive(Fixtures.civilization("evil", "goblin", 3), SiteTypes.DARK_FORTRESS);

		Tag written = SiteGovernment.codec(VALUES).encodeStart(NbtOps.INSTANCE, government).getOrThrow();

		assertEquals(government,
				SiteGovernment.codec(VALUES).parse(NbtOps.INSTANCE, written).getOrThrow());
		assertTrue(government.values().size() > 0, "an empty block round-trips under any codec");
	}

	private static SiteGovernment derive(Civilization parent, Identifier type) {
		return GovernmentMint.derive(GovernmentId.of(Fixtures.SITE, 0), parent, TEMPLATES, VALUES,
				type);
	}
}
