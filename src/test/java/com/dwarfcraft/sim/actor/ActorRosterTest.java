package com.dwarfcraft.sim.actor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.RegionId;
import com.google.gson.JsonParser;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.JsonOps;

import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;

import org.junit.jupiter.api.Test;

import java.util.Optional;

/**
 * §A3: actor membership is backed by durable per-figure state. This is the durable half — what is
 * stored, what a promotion does to it, and what survives a save.
 */
class ActorRosterTest {
	private static final RegionId REGION = RegionId.of(0x1234_5678_9ABC_DEF0L, 3, -2);

	private static final FigureId ANSWERER = FigureId.of(REGION, 0);
	private static final FigureId BYSTANDER = FigureId.of(REGION, 1);

	/** A category is not recomputed from a figure's other fields; it is read back as written. */
	@Test
	void aStandingIsStoredAndReadBack() {
		ActorRoster roster = ActorRoster.EMPTY.with(ANSWERER, ActorCategories.PLOTTER, 300);

		assertEquals(Optional.of(new ActorStanding(ActorCategories.PLOTTER, 300)),
			roster.standing(ANSWERER));
		assertEquals(Optional.of(ActorCategories.PLOTTER), roster.categoryIn(ANSWERER, 300));
	}

	/** Sparse: nobody has a default standing, so the table is sized by actors and not by people. */
	@Test
	void afigureNothingPromotedHasNoStanding() {
		ActorRoster roster = ActorRoster.EMPTY.with(ANSWERER, ActorCategories.BEAST, 10);

		assertEquals(Optional.empty(), roster.standing(BYSTANDER));
		assertEquals(1, roster.size());
	}

	/** The promotion is one write, and it replaces — there is nothing to remove them from. */
	@Test
	void promotingReplacesWhatTheyWere() {
		ActorRoster promoted = ActorRoster.EMPTY
				.with(ANSWERER, ActorCategories.CIV_ACTOR, 40)
				.with(ANSWERER, ActorCategories.BEAST, 41);

		assertEquals(Optional.of(ActorCategories.BEAST), promoted.categoryIn(ANSWERER, 41));
		assertFalse(promoted.isIn(ANSWERER, ActorCategories.CIV_ACTOR, 41));
		assertEquals(1, promoted.size());
	}

	/** Immutable: the roster a worker is reading cannot be changed by a write elsewhere. */
	@Test
	void writingReturnsANewRosterAndLeavesTheOldOne() {
		ActorRoster before = ActorRoster.EMPTY.with(ANSWERER, ActorCategories.CIV_ACTOR, 40);
		ActorRoster after = before.with(ANSWERER, ActorCategories.BEAST, 41);

		assertEquals(Optional.of(ActorCategories.CIV_ACTOR), before.categoryIn(ANSWERER, 40));
		assertEquals(Optional.of(ActorCategories.BEAST), after.categoryIn(ANSWERER, 41));
		assertSame(before, before.with(ANSWERER, ActorCategories.CIV_ACTOR, 40),
			"rewriting an unchanged standing allocated a new roster");
	}

	/** §A2 again, at the storage layer: a standing is dated and answers about the year asked for. */
	@Test
	void aStandingIsNotHeldBeforeItBegan() {
		ActorRoster roster = ActorRoster.EMPTY.with(ANSWERER, ActorCategories.BEAST, 300);

		assertEquals(Optional.empty(), roster.categoryIn(ANSWERER, 299));
		assertTrue(roster.isIn(ANSWERER, ActorCategories.BEAST, 300));
	}

	@Test
	void aRosterSurvivesASave() {
		ActorRoster roster = ActorRoster.EMPTY
				.with(ANSWERER, ActorCategories.BEAST, 41)
				.with(BYSTANDER, ActorCategories.PLOTTER, 12);

		Tag encoded = ActorRoster.CODEC.encodeStart(NbtOps.INSTANCE, roster).getOrThrow();

		assertEquals(roster, ActorRoster.CODEC.parse(NbtOps.INSTANCE, encoded).getOrThrow());
	}

	/** An unchanged roster must encode to identical bytes, or every autosave rewrites the file. */
	@Test
	void anUnchangedRosterEncodesIdentically() {
		ActorRoster one = ActorRoster.EMPTY
				.with(ANSWERER, ActorCategories.BEAST, 41)
				.with(BYSTANDER, ActorCategories.PLOTTER, 12);

		ActorRoster other = ActorRoster.EMPTY
				.with(BYSTANDER, ActorCategories.PLOTTER, 12)
				.with(ANSWERER, ActorCategories.BEAST, 41);

		assertEquals(ActorRoster.CODEC.encodeStart(NbtOps.INSTANCE, one).getOrThrow(),
			ActorRoster.CODEC.encodeStart(NbtOps.INSTANCE, other).getOrThrow());
	}

	/**
	 * A category this build cannot name fails the decode rather than dropping the figure: a world
	 * that quietly loses its monsters looks exactly like a world that never had any.
	 */
	@Test
	void aStandingInAnUnknownCategoryIsRefused() {
		String written = ActorRoster.CODEC
				.encodeStart(JsonOps.INSTANCE, ActorRoster.EMPTY.with(ANSWERER, ActorCategories.BEAST, 1))
				.getOrThrow()
				.toString()
				.replace("dwarfcraft:beast", "dwarfcraft:kobold");

		DataResult<ActorRoster> parsed =
				ActorRoster.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(written));

		assertTrue(parsed.error().orElseThrow().message().contains("kobold"),
			"the refusal does not name the category it could not read");
	}
}
