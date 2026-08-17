package com.dwarfcraft.sim.figure;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.gene.Genome;
import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.RegionId;
import com.dwarfcraft.sim.id.SiteId;
import com.dwarfcraft.sim.name.Name;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.Dynamic;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.Identifier;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;

class FigureViewTest {
	private static final RegionId REGION = RegionId.of(0x1234_5678_9ABC_DEF0L, -3, 42);
	private static final FigureId ID = FigureId.of(REGION, 7);

	private static final Identifier LANGUAGE = id("dwarvish");
	private static final Identifier NAME_TYPE = id("person");

	private static final Name NAME = new Name(LANGUAGE, NAME_TYPE, List.of(
			new Name.Part(id("iron"), id("noun")),
			new Name.Part(id("bright"), id("adjective"))));

	/**
	 * The done-criterion of the split: a caller written against the minimal view compiles, and its
	 * body has no way to reach {@code profession}, {@code deeds} or any other full-record field —
	 * deleting the {@code FigureView} qualifier below is what would let it, and that is a review
	 * signal rather than a silent nullable.
	 */
	private static String epitaph(FigureView view) {
		return view.name().parts().size() + " parts, born " + view.birthYear()
				+ (view.isDead() ? ", died " + view.deathYear().getAsInt() : ", living");
	}

	@Test
	void aTombstoneAnswersEveryQuestionTheViewAsks() {
		Figure figure = figure(OptionalInt.of(1140));
		Tombstone stripped = Tombstone.of(figure, Optional.empty());

		// Same answers from both shapes: a holder cannot tell that its target was stripped (§S2.1).
		assertEquals(epitaph(figure), epitaph(stripped));
		assertEquals(figure.id(), stripped.id());
		assertFalse(figure.isStripped());
		assertTrue(stripped.isStripped());
	}

	@Test
	void bothShapesRoundTripThroughTheOneDispatchCodec() {
		assertRoundTrips(figure(OptionalInt.empty()));
		assertRoundTrips(figure(OptionalInt.of(1140)));
		assertRoundTrips(new Tombstone(ID, NAME, 1102, OptionalInt.of(1140),
				Optional.of(new Tombstone.DeathPlace(Identifier.withDefaultNamespace("overworld"), new BlockPos(12, 64, -30)))));
		assertRoundTrips(new Tombstone(ID, NAME, 1102, OptionalInt.empty(), Optional.empty()));
	}

	@Test
	void decodingKeepsTheShapeThatWasWritten() {
		Tag encoded = FigureCodecs.VIEW.encodeStart(NbtOps.INSTANCE, figure(OptionalInt.empty()))
				.getOrThrow();
		FigureView decoded = FigureCodecs.VIEW.parse(NbtOps.INSTANCE, encoded).getOrThrow();

		// Exhaustive without a default: adding a third permitted shape must not compile silently.
		String kind = switch (decoded) {
			case Figure ignored -> "figure";
			case Tombstone ignored -> "tombstone";
		};

		assertEquals("figure", kind);
	}

	@Test
	void anAbsentYearIsAnAbsentFieldRatherThanASentinel() {
		Tag encoded = FigureCodecs.VIEW.encodeStart(NbtOps.INSTANCE, figure(OptionalInt.empty()))
				.getOrThrow();

		assertTrue(new Dynamic<>(NbtOps.INSTANCE, encoded).get("deathYear").result().isEmpty());
	}

	@Test
	void impossibleRecordsAreRefusedRatherThanStored() {
		assertThrows(IllegalArgumentException.class,
				() -> new Tombstone(ID, NAME, 1102, OptionalInt.of(1090), Optional.empty()));
		assertThrows(IllegalArgumentException.class,
				() -> new Tombstone(ID, NAME, 1102, OptionalInt.empty(),
						Optional.of(new Tombstone.DeathPlace(Identifier.withDefaultNamespace("overworld"), BlockPos.ZERO))));
		assertThrows(IllegalArgumentException.class,
				() -> new Relationship(ID, ID, LinkKind.MOTHER, 1102),
				"a figure cannot be their own parent, and descent is a link now (§5.2)");
		assertThrows(IllegalArgumentException.class, () -> new Name(LANGUAGE, NAME_TYPE, List.of()));
	}

	private static Figure figure(OptionalInt deathYear) {
		return Figure.restore(ID, NAME, id("dwarf"), 1102, deathYear,
				deathYear.isPresent() ? Optional.of(DeathCauses.OLD_AGE) : Optional.empty(),
				Identifier.withDefaultNamespace("weaponsmith"),
				Optional.of(SiteId.of(REGION, 3)), Optional.empty(),
				DeedCounts.of(id("kill"), 11).plus(id("work_authored"), 2), Genome.EMPTY);
	}

	private static void assertRoundTrips(FigureView view) {
		DataResult<Tag> encoded = FigureCodecs.VIEW.encodeStart(NbtOps.INSTANCE, view);
		FigureView decoded = FigureCodecs.VIEW.parse(NbtOps.INSTANCE, encoded.getOrThrow()).getOrThrow();

		assertEquals(view, decoded);
	}

	private static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath("dwarfcraft", path);
	}
}
