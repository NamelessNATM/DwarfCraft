package com.dwarfcraft.sim.history;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.harness.SourceScan;
import com.dwarfcraft.sim.save.SaveFormat;
import com.dwarfcraft.sim.time.WorldAge;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtOps;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * T2.6g: a husk is unplayable rather than merely empty.
 *
 * <p>T2.6e closed our writes into an abandoned world and found the limit of that: vanilla saves the
 * level on the way down regardless, so a directory that survives a failed delete still holds a
 * {@code level.dat} and a captured age, and appears in the saves list looking exactly like a founded
 * world. What is asserted here is the property that makes that safe — the world says on its own disk
 * that its founding never completed, and it says so from before the founding rather than from the
 * abort, which is the only ordering that can cover a process nothing of ours got to run in.
 */
class UnfoundedWorldIsRefusedTest {
	private static final WorldAge AGE = WorldAge.clamping(500);

	// --- what the marker is ---------------------------------------------------------------------

	@Test
	void aWorldWithNoMarkerIsNotRefused(@TempDir Path level) {
		assertFalse(FoundingMarker.raised(level));
		assertEquals(Optional.empty(), FoundingMarker.read(level));
	}

	@Test
	void aFoundingUnderWayIsRefusedAndSaysHowManyYearsItWasAskedFor(@TempDir Path level) {
		FoundingMarker.raise(level, AGE);

		assertTrue(FoundingMarker.raised(level));
		assertEquals(Optional.of(new FoundingMarker(AGE, FoundingMarker.Outcome.INTERRUPTED)),
				FoundingMarker.read(level));
	}

	@Test
	void aFoundingThatCompletedIsNotRefused(@TempDir Path level) {
		FoundingMarker.raise(level, AGE);
		FoundingMarker.clear(level);

		assertFalse(FoundingMarker.raised(level));
		assertFalse(Files.exists(FoundingMarker.file(level)));
	}

	/** Dropping a marker that is not there is what every later start of a founded world does. */
	@Test
	void clearingTwiceIsNotAnError(@TempDir Path level) {
		FoundingMarker.raise(level, AGE);
		FoundingMarker.clear(level);
		FoundingMarker.clear(level);

		assertFalse(FoundingMarker.raised(level));
	}

	/** It is a save file like every other one this mod writes (§S6.5). */
	@Test
	void theMarkerCarriesItsDataVersion(@TempDir Path level) throws IOException {
		FoundingMarker.raise(level, AGE);

		CompoundTag written = NbtIo.read(FoundingMarker.file(level));

		assertEquals(Optional.of(FoundingMarker.DATA_VERSION),
				written.getInt(SaveFormat.VERSION_KEY));
	}

	// --- which way it ended (T2.6i) ---------------------------------------------------------------

	/**
	 * A founding that threw says so, over the marker it raised. The refusal is unchanged — the world
	 * did not finish either way — and what changes is the only thing that can: what the player is
	 * told, which must not be that they interrupted something they did not touch.
	 */
	@Test
	void aFoundingThatFailedIsRefusedAsAFailureRatherThanAnInterruption(@TempDir Path level) {
		FoundingMarker.raise(level, AGE);
		FoundingMarker.failed(level, AGE, new IllegalStateException("a defect in the founding"));

		assertTrue(FoundingMarker.raised(level));
		assertEquals(Optional.of(new FoundingMarker(AGE, FoundingMarker.Outcome.FAILED)),
				FoundingMarker.read(level));
	}

	/**
	 * And a marker nothing came back to update is an interruption, which covers the abort and the
	 * killed process alike: both leave a founding that stopped without anything of ours recording an
	 * ending, and interruption is the honest description of both.
	 */
	@Test
	void aFoundingNothingRecordedTheEndOfIsAnInterruption(@TempDir Path level) {
		FoundingMarker.raise(level, AGE);

		assertEquals(FoundingMarker.Outcome.INTERRUPTED,
				FoundingMarker.read(level).orElseThrow().outcome());
	}

	/**
	 * §S6.5 on a marker written before there was an outcome to write: a build that could only be
	 * interrupted wrote it, so that is what it reads as. The alternative — refusing to parse — would
	 * cost the years the refusal names, on a world that is refused either way.
	 */
	@Test
	void aMarkerFromBeforeTheOutcomeReadsAsAnInterruption(@TempDir Path level) throws IOException {
		CompoundTag v1 = new CompoundTag();
		v1.putInt(SaveFormat.VERSION_KEY, 1);
		v1.put("age", WorldAge.CODEC.encodeStart(NbtOps.INSTANCE, AGE).getOrThrow());
		NbtIo.write(v1, FoundingMarker.file(level));

		assertEquals(Optional.of(new FoundingMarker(AGE, FoundingMarker.Outcome.INTERRUPTED)),
				FoundingMarker.read(level));
	}

	/**
	 * Recording the failure is not what makes the world safe, so failing to record it does not make
	 * the world unsafe: the marker raised before the years is still standing and still refuses. What
	 * is lost is the wording, which falls back to the interruption.
	 */
	@Test
	void aFailureThatCannotBeWrittenDownStillLeavesTheWorldRefused(@TempDir Path level) {
		Path missing = level.resolve("no-such-directory");

		FoundingMarker.failed(missing, AGE, new IllegalStateException("a defect in the founding"));

		assertFalse(FoundingMarker.raised(missing));
	}

	/**
	 * The one thing the abort path must not do is say a bug happened, and the one thing every other
	 * route out must do is say one did. Both live in the founding's own two catch blocks.
	 */
	@Test
	void onlyTheFoundingsFailurePathRecordsAFailure() {
		assertEquals(
				Set.of("WorldFounding.java"),
				SourceScan.filesMatching(Pattern.compile("FoundingMarker\\.failed\\(")),
				"something other than the founding's non-abort exit records a failed founding; the "
						+ "abort is a player's decision and must not read as a defect (T2.6i)");
	}

	// --- and what refuses ------------------------------------------------------------------------

	/**
	 * <b>The asymmetry the refusal rests on.</b> A marker written by a newer build, or half-written by
	 * a process that was killed mid-write, is still a founding that was interrupted. A refusal that
	 * needed the file to parse would open exactly the worlds whose records are least trustworthy.
	 */
	@Test
	void aMarkerThatCannotBeReadStillRefuses(@TempDir Path level) {
		write(FoundingMarker.file(level), "not nbt, and not half of it either");

		assertTrue(FoundingMarker.raised(level), "an unreadable marker let a husk through");
		assertEquals(Optional.empty(), FoundingMarker.read(level));
	}

	/** Including one from a build this one cannot read: §S6.5's dispatch fails, the refusal does not. */
	@Test
	void aMarkerFromANewerBuildStillRefuses(@TempDir Path level) throws IOException {
		CompoundTag fromTheFuture = new CompoundTag();
		fromTheFuture.putInt(SaveFormat.VERSION_KEY, FoundingMarker.DATA_VERSION + 1);
		NbtIo.write(fromTheFuture, FoundingMarker.file(level));

		assertTrue(FoundingMarker.raised(level));
		assertEquals(Optional.empty(), FoundingMarker.read(level));
	}

	/**
	 * A marker that cannot be written does not stop the founding. It runs on the server thread inside
	 * {@code SERVER_STARTED}, and the client that started that server is spinning in a loop with no
	 * exit for a server that dies — so a throw here would replace an unplayable world with an
	 * unkillable game. The world loses its guard, loudly, and that is the whole of the damage.
	 */
	@Test
	void aMarkerThatCannotBeWrittenDoesNotStopTheFounding(@TempDir Path level) {
		Path missing = level.resolve("no-such-directory");

		FoundingMarker.raise(missing, AGE);

		assertFalse(FoundingMarker.raised(missing));
	}

	// --- the ordering, which is the design --------------------------------------------------------

	/**
	 * <b>Raised before the founding and dropped on completion, never written by the abort.</b> A
	 * marker the abort path wrote could only cover a founding that reached its own catch block, and
	 * the case with no other cover is the one where nothing of ours runs at all — the player killing
	 * the game inside the unresponsive window §S3.2.4's abort exists for. So the founding's start is
	 * the only writer, and only its completion drops it.
	 */
	@Test
	void theMarkerIsRaisedBeforeTheFoundingAndDroppedOnlyByItsCompletion() {
		assertEquals(
				Set.of("WorldFounding.java"),
				SourceScan.filesMatching(Pattern.compile("FoundingMarker\\.raise\\(")),
				"something other than the founding's own start raises the marker; one written after "
						+ "the founding began cannot cover a process that was killed (T2.6g)");

		assertEquals(
				Set.of("WorldFounding.java"),
				SourceScan.filesMatching(Pattern.compile("FoundingMarker\\.clear\\(")),
				"something other than the founding's own completion drops the marker (T2.6g)");
	}

	/**
	 * And the operator's founding raises none, which is not an omission. {@code PreGeneration} already
	 * solves this by ordering — it writes the world's age <em>last</em>, so an interrupted one leaves a
	 * world that is simply unfounded and founds again from the beginning. A marker there would refuse a
	 * world that is safe to open.
	 */
	@Test
	void theOperatorsFoundingIsNotMarked() {
		assertFalse(SourceScan.filesMatching(Pattern.compile("FoundingMarker"))
				.contains("PreGeneration.java"),
				"the pre-generated founding marks itself; it writes its age last instead, and a marker "
						+ "would refuse a world that is safe to re-found (T2.6g)");
	}

	/** The refusal reads the marker's existence, and the two readers are the two doors into a world. */
	@Test
	void bothDoorsIntoAWorldAskWhetherItWasFounded() {
		assertEquals(
				Set.of("WorldFounding.java"),
				SourceScan.filesMatching(Pattern.compile("FoundingMarker\\.raised\\(")),
				"the server-side refusal moved or gained a sibling; the client's half lives in "
						+ "UnfoundedWorld, which src/main cannot see (§S3.2.4, T2.6g)");
	}

	private static void write(Path file, String content) {
		try {
			Files.writeString(file, content);
		} catch (IOException failure) {
			throw new UncheckedIOException("cannot write " + file, failure);
		}
	}
}
