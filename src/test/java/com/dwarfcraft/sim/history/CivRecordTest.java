package com.dwarfcraft.sim.history;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.ethics.ShippedRegistries;
import com.dwarfcraft.sim.id.CivId;
import com.dwarfcraft.sim.name.Name;
import com.dwarfcraft.sim.race.CivTemplate;
import com.dwarfcraft.sim.race.CivTemplates;
import com.dwarfcraft.sim.race.ShippedCivTemplates;
import com.dwarfcraft.sim.value.ValueDeclaration;
import com.dwarfcraft.sim.value.ValueProfile;
import com.dwarfcraft.sim.value.ValueTier;
import com.dwarfcraft.sim.value.Values;
import com.dwarfcraft.sim.region.RegionPos;
import com.mojang.serialization.Codec;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.Identifier;

import org.junit.jupiter.api.Test;

import java.lang.reflect.RecordComponent;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.TreeSet;

/**
 * T1.2: <b>the civilization record is small, and what it leaves out is the design</b> (§S3.1).
 *
 * <p>Two civilizations of one template are the whole test. They must agree about everything that
 * template declares — because they read the one instance rather than each carrying a copy — and they
 * are allowed to differ about exactly one thing, which is what they care about. The record itself
 * holds no default site type, no spheres and no language, and the last assertion here reads its
 * components to say so: a field added later would compile, run, and pass every behavioural test
 * right up until two civs of one race disagreed about a fact their template had already settled.
 */
class CivRecordTest {
	private static final long SEED = 0x0C1F_2E3D_4A5B_6C7DL;

	private static final Identifier DWARF = id("dwarf");
	private static final Identifier ELF = id("elf");

	private static final Identifier MOUNTAIN = id("mountain");
	private static final Identifier FOREST = id("forest");

	private static final Name NAME = new Name(id("dwarvish"), id("civ"),
			List.of(new Name.Part(id("iron"), id("noun"))));

	/** How many civs of one template the value assertions draw over. */
	private static final int CIVS = 16;

	/**
	 * The dereference: one template instance, not two equal ones. §S3.2.2's per-template quota
	 * tallies civilizations <em>by template identity</em>, so a record that copied the block would
	 * count every civ against a template of its own and erase nothing from the placement pool.
	 */
	@Test
	void twoCivsOfOneTemplateResolveTheOneTemplateObject() {
		CivTemplates templates = ShippedCivTemplates.load();

		CivTemplate first = civ(0, MOUNTAIN, DWARF).template(templates).orElseThrow();
		CivTemplate second = civ(1, MOUNTAIN, DWARF).template(templates).orElseThrow();

		assertSame(first, second, "two dwarven civilizations hold two templates");
		assertNotEquals(first, civ(2, FOREST, ELF).template(templates).orElseThrow(),
				"the mountain and the forest civilizations dereference the same block");
	}

	/** Ethics live on that template, so two civs of one template cannot hold different ones. */
	@Test
	void twoCivsOfOneTemplateHaveIdenticalEthics() {
		CivTemplates templates = ShippedCivTemplates.load();

		assertEquals(civ(0, MOUNTAIN, DWARF).template(templates).orElseThrow().ethics(),
				civ(1, MOUNTAIN, DWARF).template(templates).orElseThrow().ethics());

		assertNotEquals(civ(0, MOUNTAIN, DWARF).template(templates).orElseThrow().ethics(),
				civ(2, FOREST, ELF).template(templates).orElseThrow().ethics(),
				"the mountain and the forest peoples agree about everything");
	}

	/**
	 * §S3.1.1's one divergence, over the shipped data: a value the template bands differs between
	 * civilizations of the same people, and one it does not is flat across every one of them.
	 *
	 * <p>Both halves are asserted together because either alone passes on a defect. Flatness alone
	 * passes on a mint that draws nothing; difference alone passes on one that draws everything and
	 * loses the racial constants §S3.1.1 exists to express.
	 */
	@Test
	void twoCivsOfOneTemplateMayDifferInValuesAndMayNot() {
		Values values = ShippedRegistries.values();
		CivTemplates templates = ShippedCivTemplates.load();
		CivTemplate dwarves = civ(0, MOUNTAIN, DWARF).template(templates).orElseThrow();

		List<ValueProfile> profiles = new ArrayList<>(CIVS);

		for (int ordinal = 0; ordinal < CIVS; ordinal++) {
			profiles.add(civ(ordinal, MOUNTAIN, DWARF).values(values, templates));
		}

		for (Identifier type : dwarves.values().ids()) {
			ValueDeclaration declared = dwarves.values().get(type).orElseThrow();
			Set<Integer> held = new TreeSet<>();

			for (ValueProfile profile : profiles) {
				OptionalInt strength = profile.strength(type);
				assertTrue(strength.isPresent(), () -> "no dwarven civ holds a position on " + type);
				assertTrue(declared.range().map(band -> band.holds(strength.getAsInt())).orElse(true),
						() -> type + " was drawn outside the band " + declared + " declares it in");
				held.add(strength.getAsInt());
			}

			if (declared.range().isEmpty()) {
				assertEquals(Set.of(declared.base()), held,
						() -> type + " is a racial constant and two dwarven civs disagree about it");
			}
		}

		List<Identifier> rolled = dwarves.values().rolled();
		assertFalse(rolled.isEmpty(), "the dwarves band nothing, so this asserts nothing");
		assertTrue(rolled.stream().anyMatch(type -> differs(profiles, type)),
				() -> "all " + CIVS + " dwarven civilizations came out with the same character");
	}

	/**
	 * Derived, so the answer does not depend on who asks or when — including across a save, which
	 * carries none of it. This is the property that makes storing the block unnecessary (§S3.1.2),
	 * and the one a later "cache it at mint" would break silently.
	 */
	@Test
	void aCivsValuesSurviveTheRoundTripWithoutHavingBeenWritten() {
		Values values = ShippedRegistries.values();
		CivTemplates templates = ShippedCivTemplates.load();
		Civilization minted = civ(3, MOUNTAIN, DWARF);

		Tag encoded = Civilization.CODEC.encodeStart(NbtOps.INSTANCE, minted).getOrThrow();
		Civilization loaded = Civilization.CODEC.parse(NbtOps.INSTANCE, encoded).getOrThrow();

		assertEquals(minted, loaded);
		assertEquals(minted.values(values, templates), loaded.values(values, templates));
		assertEquals(ValueTier.ENTITY, loaded.values(values, templates).tier());
	}

	/**
	 * <b>What is not on the record</b>, read off the record itself. Everything §S3.1 lists as
	 * shared — the default site type, the ethics, the offices, the tongue — is reachable only through
	 * the template pointer, and a stored value block is reachable at all.
	 *
	 * <p><b>Nothing beside the identity, the template pointer and the span survives here.</b> The
	 * seat was the one exception until F1.1 — a region that depended on the terrain and on what the
	 * civilizations before it took, so neither shared nor derivable — and it left because a site link
	 * answers it better: a capital is a bit on a link, movable in one clear and one set, and a scalar
	 * beside it would be the copy that goes stale (D14). A field joining this list now needs an
	 * argument that survived the one the seat's did not.
	 */
	@Test
	void theRecordCarriesIdentityATemplateReferenceAndNothingElse() {
		List<String> components = new ArrayList<>();

		for (RecordComponent component : Civilization.class.getRecordComponents()) {
			components.add(component.getName());
		}

		assertEquals(List.of("id", "template", "race", "name", "span"), components,
				"the civilization record grew a field; §S3.1 says what a civ is allowed to hold");

		assertEquals(Set.of("id", "template", "race", "name", "from"),
				keys(Civilization.CODEC, civ(0, MOUNTAIN, DWARF)),
				"a civilization writes something to disk that §S3.1 keeps on the template");
	}

	/**
	 * A civ whose template the pack has since dropped. Its record still reads, its name is still its
	 * name, and it holds no position on anything — the degrading state {@link CivTemplates#get}
	 * promises, rather than a load that fails on a dangling id (§S3.6.3).
	 */
	@Test
	void aCivWhoseTemplateIsGoneStillReadsAndCaresAboutNothing() {
		Values values = ShippedRegistries.values();
		Civilization orphan = civ(0, id("kobold_kingdom"), id("kobold"));

		assertEquals(Optional.empty(), orphan.template(ShippedCivTemplates.load()));
		assertTrue(orphan.values(values, ShippedCivTemplates.load()).isEmpty());
		assertTrue(orphan.stoodIn(500));
	}

	private static boolean differs(List<ValueProfile> profiles, Identifier type) {
		OptionalInt first = profiles.get(0).strength(type);

		for (ValueProfile profile : profiles) {
			if (!profile.strength(type).equals(first)) {
				return true;
			}
		}

		return false;
	}

	/** The top-level keys the record actually writes. Sorted, so the failure names the new field. */
	private static <T> Set<String> keys(Codec<T> codec, T value) {
		Tag encoded = codec.encodeStart(NbtOps.INSTANCE, value).getOrThrow();
		return new TreeSet<>(((CompoundTag) encoded).keySet());
	}

	private static Civilization civ(int ordinal, Identifier template, Identifier race) {
		return Civilization.founded(CivId.of(SEED, ordinal), template, race, NAME, 1);
	}

	private static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath("dwarfcraft", path);
	}
}
