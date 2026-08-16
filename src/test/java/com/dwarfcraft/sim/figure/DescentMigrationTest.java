package com.dwarfcraft.sim.figure;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.RegionId;
import com.dwarfcraft.sim.id.SimIdCodecs;
import com.dwarfcraft.sim.id.SiteId;
import com.dwarfcraft.sim.name.Name;
import com.dwarfcraft.sim.region.RegionPos;

import net.minecraft.core.UUIDUtil;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.resources.Identifier;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

/**
 * §S6.5 against real v4 bytes: the load that moves descent off the figure record and into the link
 * store (§5.2) must not lose a single lineage on its way.
 *
 * <p>This is the one migration in the tree that carries a fact rather than defaulting one. Every
 * other frozen reader supplies what an older save could not have written; this one reads a fact the
 * world still keeps and puts it somewhere else, so the failure it guards against is silent: a v4
 * world that opens under v5 with every figure intact and every parent forgotten.
 */
class DescentMigrationTest {
	private static final RegionId REGION = new RegionPos(0, 0).id(0x1234_5678_9ABC_DEF0L);

	private static final FigureId CHILD = FigureId.of(REGION, 1);
	private static final FigureId MOTHER = FigureId.of(REGION, 2);
	private static final FigureId FATHER = FigureId.of(REGION, 3);

	private static final SiteId HOME = SiteId.of(REGION, 0);

	private static final Name NAME = new Name(id("dwarvish"), id("person"),
			List.of(new Name.Part(id("iron"), id("noun"))));

	@Test
	void aVersionFourLedgerKeepsItsLineagesAsLinks() {
		FigureLedgerData loaded = FigureLedgerData.CODEC
				.parse(NbtOps.INSTANCE, ledger(withParents(entry(CHILD, 1102), MOTHER, FATHER),
						entry(MOTHER, 1060), entry(FATHER, 1058)))
				.getOrThrow();

		assertEquals(3, loaded.size());
		assertEquals(List.of(
				new Relationship(CHILD, MOTHER, LinkKind.MOTHER, 1102),
				new Relationship(CHILD, FATHER, LinkKind.FATHER, 1102)),
				loaded.salvagedDescent(),
				"a v4 world's descent was dropped on the load that upgraded it");

		// Dated to the birth, which is the only year the old layout could have meant.
		for (Relationship link : loaded.salvagedDescent()) {
			assertEquals(1102, link.since());
			assertEquals(CHILD, link.from(), "descent is stored on the child (§5.2)");
		}
	}

	/** And the parents land in the link store, once, however many times the world is opened. */
	@Test
	void theSalvageInstallsAndDoesNotDoubleOnASecondPass() {
		FigureLedgerData loaded = FigureLedgerData.CODEC
				.parse(NbtOps.INSTANCE, ledger(withParents(entry(CHILD, 1102), MOTHER, FATHER)))
				.getOrThrow();

		RelationLedger links = new RelationLedger(new RelationLedgerData());
		int installed = 0;

		for (Relationship link : loaded.salvagedDescent()) {
			installed += links.install(link) ? 1 : 0;
			links.install(link);
		}

		assertEquals(2, installed);
		assertEquals(2, links.size());
		assertEquals(Optional.of(MOTHER), Descent.mother(links, CHILD));
		assertEquals(Optional.of(FATHER), Descent.father(links, CHILD));
		assertEquals(List.of(CHILD), Descent.children(links, MOTHER),
				"the mother reads her child off the record the child stored");
	}

	@Test
	void onceMigratedTheFieldIsGoneAndTheNextSaveIsCurrent() {
		FigureLedgerData loaded = FigureLedgerData.CODEC
				.parse(NbtOps.INSTANCE, ledger(withParents(entry(CHILD, 1102), MOTHER, FATHER)))
				.getOrThrow();

		loaded.descentMigrated();
		assertEquals(List.of(), loaded.salvagedDescent());

		CompoundTag rewritten = (CompoundTag) FigureLedgerData.CODEC
				.encodeStart(NbtOps.INSTANCE, loaded).getOrThrow();

		assertEquals(FigureLedgerData.DATA_VERSION, rewritten.getIntOr("dataVersion", 0));
		assertTrue(!rewritten.toString().contains("parentage"),
				"the upgraded save still carries the field the descent was moved out of");
	}

	/** A world saved since v5 has nothing to migrate, and the step is a probe rather than a sweep. */
	@Test
	void aCurrentSaveCarriesNoSalvage() {
		CompoundTag current = ledger(entry(CHILD, 1102));
		current.putInt("dataVersion", FigureLedgerData.DATA_VERSION);

		FigureLedgerData loaded =
				FigureLedgerData.CODEC.parse(NbtOps.INSTANCE, current).getOrThrow();

		assertEquals(1, loaded.size());
		assertEquals(List.of(), loaded.salvagedDescent());
	}

	/** A lineage that cannot be written as links is a broken file, refused rather than guessed at. */
	@Test
	void aFigureSavedAsItsOwnParentIsADecodeError() {
		CompoundTag broken = ledger(withParents(entry(CHILD, 1102), CHILD, FATHER));

		assertTrue(FigureLedgerData.CODEC.parse(NbtOps.INSTANCE, broken).error().isPresent());
	}

	/** One figure exactly as v4 wrote it: no genes field, descent under {@code parentage}. */
	private static CompoundTag entry(FigureId id, int birthYear) {
		CompoundTag entry = new CompoundTag();
		entry.putIntArray("id", UUIDUtil.uuidToIntArray(id.uuid()));
		entry.put("name", Name.CODEC.encodeStart(NbtOps.INSTANCE, NAME).getOrThrow());
		entry.putString("race", "dwarfcraft:dwarf");
		entry.putInt("birthYear", birthYear);
		entry.putString("profession", "minecraft:mason");
		entry.putIntArray("homeSite", UUIDUtil.uuidToIntArray(HOME.uuid()));
		return entry;
	}

	private static CompoundTag withParents(CompoundTag entry, FigureId mother, FigureId father) {
		CompoundTag parents = new CompoundTag();
		parents.put("mother", SimIdCodecs.FIGURE.encodeStart(NbtOps.INSTANCE, mother).getOrThrow());
		parents.put("father", SimIdCodecs.FIGURE.encodeStart(NbtOps.INSTANCE, father).getOrThrow());
		entry.put("parentage", parents);
		return entry;
	}

	private static CompoundTag ledger(CompoundTag... entries) {
		ListTag figures = new ListTag();

		for (CompoundTag entry : entries) {
			figures.add(entry);
		}

		CompoundTag ledger = new CompoundTag();
		ledger.putInt("dataVersion", 4);
		ledger.put("figures", figures);
		return ledger;
	}

	private static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath("dwarfcraft", path);
	}
}
