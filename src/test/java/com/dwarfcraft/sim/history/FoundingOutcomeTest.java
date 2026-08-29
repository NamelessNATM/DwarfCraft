package com.dwarfcraft.sim.history;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.serialization.DataResult;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;

import org.junit.jupiter.api.Test;

/**
 * F4.2, D11: a world that seated fewer civilizations than it was asked for says so, and says why, to
 * whoever opens it afterwards.
 *
 * <p><b>What this is really guarding is that the answer survives the founding.</b> Every input to
 * the sentence is gone by the time a player asks it — the dial is a game rule anybody can turn, and
 * the cause was a reading of a pool and a terrain that existed for the length of one placement. DF's
 * version of this record is a counter that never went up, which is the defect this entry named twice
 * and is the reason none of it is recomputed.
 */
class FoundingOutcomeTest {
	/** A world that got what it asked for, and a world that did not, both readable as sentences. */
	@Test
	void aFoundingSaysWhatItWasAskedForAndWhatItSeated() {
		FoundingOutcome full = new FoundingOutcome(9, 9, ShortfallCause.SEATED_IN_FULL);

		assertFalse(full.fellShort());
		assertEquals(0, full.shortfall());
		assertEquals("9 of the 9 civilizations this world asked for", full.describe());

		FoundingOutcome short_ = new FoundingOutcome(12, 9, ShortfallCause.NOWHERE_TO_STAND);

		assertTrue(short_.fellShort());
		assertEquals(3, short_.shortfall());
		assertTrue(short_.describe().startsWith("9 of the 12 civilizations this world asked for"));
		assertTrue(short_.describe().contains("3 short"), short_.describe());
		assertTrue(short_.describe().contains(ShortfallCause.NOWHERE_TO_STAND.description()),
				"the sentence says how many were missing and not why: " + short_.describe());
	}

	/**
	 * The count and the reason are one statement, refused where the record is built. Two answers able
	 * to disagree is what §S3.6.4 keeps striking out, and a shortfall record is the worst place for
	 * it — the whole value of the thing is that it is the only surviving answer.
	 */
	@Test
	void aRecordMayNotDisagreeWithItself() {
		assertThrows(IllegalArgumentException.class,
				() -> new FoundingOutcome(12, 9, ShortfallCause.SEATED_IN_FULL),
				"three civilizations missing and nothing to explain them");

		assertThrows(IllegalArgumentException.class,
				() -> new FoundingOutcome(9, 9, ShortfallCause.NOWHERE_TO_STAND),
				"a reason for falling short of nothing");

		assertThrows(IllegalArgumentException.class,
				() -> new FoundingOutcome(9, 12, ShortfallCause.SEATED_IN_FULL),
				"a founding that seated more than it was asked for");
	}

	/** A dial of zero succeeded at having no civilizations, and the record says exactly that. */
	@Test
	void aWorldThatAskedForNoneIsNotShort() {
		FoundingOutcome none = new FoundingOutcome(0, 0, ShortfallCause.SEATED_IN_FULL);

		assertFalse(none.fellShort());
		assertEquals("0 of the 0 civilizations this world asked for", none.describe());
	}

	/** The loop's own reading, carried across rather than taken a second way. */
	@Test
	void theRecordIsTheLoopsReportAndNotASecondReadingOfIt() {
		CivPlacement.Report report = new CivPlacement.Report(java.util.List.of(), 5, 1, 3,
				ShortfallCause.NOWHERE_TO_STAND);
		FoundingOutcome outcome = FoundingOutcome.of(report);

		assertEquals(5, outcome.asked());
		assertEquals(0, outcome.placed());
		assertEquals(report.cause(), outcome.cause());
		assertEquals(report.shortfall(), outcome.shortfall());
	}

	/** Persisted, versioned, and readable back as the same founding (§S6.5). */
	@Test
	void theOutcomeRoundTripsThroughItsFormat() {
		FoundingOutcome outcome = new FoundingOutcome(12, 9, ShortfallCause.NO_CANDIDATE_PEOPLES);
		Tag encoded = FoundingOutcome.CODEC.encodeStart(NbtOps.INSTANCE, outcome).getOrThrow();

		assertEquals(FoundingOutcome.DATA_VERSION,
				((CompoundTag) encoded).getIntOr("dataVersion", -1),
				"the stored founding carries no data version");

		assertEquals(outcome, FoundingOutcome.CODEC.parse(NbtOps.INSTANCE, encoded).getOrThrow());
	}

	/**
	 * The cause is stored by name rather than by ordinal, so a later reason inserted into the middle
	 * of the enum does not silently re-label every world already on disk.
	 */
	@Test
	void theCauseIsStoredByName() {
		Tag encoded = FoundingOutcome.CODEC.encodeStart(NbtOps.INSTANCE,
				new FoundingOutcome(12, 9, ShortfallCause.NOWHERE_TO_STAND)).getOrThrow();

		assertEquals("nowhere_to_stand", ((CompoundTag) encoded).getStringOr("cause", ""));
	}

	/** A file from a build that stored it differently is refused, not guessed at (§S6.5). */
	@Test
	void anOutcomeFromANewerBuildIsRefused() {
		CompoundTag future = new CompoundTag();
		future.putInt("dataVersion", FoundingOutcome.DATA_VERSION + 1);
		future.putInt("asked", 9);
		future.putInt("placed", 9);
		future.putString("cause", "seated_in_full");

		DataResult<FoundingOutcome> read = FoundingOutcome.CODEC.parse(NbtOps.INSTANCE, future);

		assertTrue(read.isError(), "a founding record from a newer build parsed as though understood");
	}
}
