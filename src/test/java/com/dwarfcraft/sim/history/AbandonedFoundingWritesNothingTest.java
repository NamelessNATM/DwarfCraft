package com.dwarfcraft.sim.history;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.harness.SourceScan;
import com.dwarfcraft.sim.language.gen.LanguageGenerators;
import com.dwarfcraft.sim.language.gen.Phonology;
import com.dwarfcraft.sim.language.gen.LanguageMint;
import com.dwarfcraft.sim.language.gen.WorldLanguages;

import net.minecraft.resources.Identifier;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * T2.6e: the claim T2.6c rests on, as a test — an abandoned founding writes nothing into the world
 * it abandoned.
 *
 * <p>T2.6c reasoned that a discarded world needs no undo because nothing has been written for it
 * yet, and that was documented rather than enforced. It was also, by one line, false: the generated-
 * languages datapack was minted from a {@code SERVER_STARTED} listener registered after the
 * founding's, so an aborted attempt minted a pack into the level directory it had just logged as
 * abandoned. It survived only because the delete that follows happens to remove the pack too — and
 * the delete is precisely the step {@code AbandonedCreation} is built to survive failing. A failed
 * one leaves a husk directory holding a datapack for a world that was never founded, and minting is
 * one of the things that can <em>cause</em> the failure: the reload it asks for opens the pack
 * repository on files inside the directory being deleted.
 *
 * <p><b>What is asserted, exactly.</b> That the writes DwarfCraft makes after the verdict make no
 * difference to the bytes on disk when the verdict was "abandoned", checked over a real directory
 * rather than reasoned about. What is <em>not</em> in this mod's gift is vanilla's own shutdown save:
 * {@code MinecraftServer} saves the level on its way down whatever happened during its start, so the
 * directory the client then deletes is never literally untouched. The guarantee this pins is the one
 * that is ours to keep — an abandoned founding adds nothing of DwarfCraft's — and the structural
 * half below is what keeps it true for writes that do not exist yet.
 */
class AbandonedFoundingWritesNothingTest {
	private static final long SEED = 0xAB0DEDL;

	private static final LanguageGenerators GENERATORS = oneGenerator();

	private static final List<Identifier> CONCEPTS = List.of(
			Identifier.parse("dwarfcraft:fire"), Identifier.parse("dwarfcraft:stone"),
			Identifier.parse("dwarfcraft:water"));

	@AfterEach
	void closeTheBoard() {
		FoundingInProgress.clear();
		FoundingInProgress.clearVerdict();
	}

	// --- the disk ------------------------------------------------------------------------------

	/** The guard T2.6c's design assumed existed. */
	@Test
	void anAbandonedFoundingLeavesTheLevelDirectoryByteIdentical(@TempDir Path level) {
		freshlyCreatedLevel(level);

		Map<String, String> before = snapshot(level);

		abandonAFounding();

		assertEquals(List.of(), mintInto(level),
				"an abandoned world minted languages into the directory being deleted");
		assertEquals(before, snapshot(level),
				"an aborted founding changed the level directory it was abandoning");
	}

	/**
	 * The same call on a founding nobody abandoned, which is what stops the test above from passing
	 * because the mint is broken rather than because it is guarded.
	 */
	@Test
	void aFoundingNobodyAbandonedStillMintsItsLanguages(@TempDir Path level) {
		freshlyCreatedLevel(level);

		Map<String, String> before = snapshot(level);

		assertFalse(mintInto(level).isEmpty(), "the mint wrote nothing with no abort in sight");
		assertNotEquals(before, snapshot(level));
		assertTrue(Files.isRegularFile(packRoot(level).resolve("pack.mcmeta")));
	}

	/**
	 * An abort that was requested and then outrun is not an abandonment. The founding that finished
	 * founded a world, and a world that exists gets its languages.
	 */
	@Test
	void anAbortRequestedButNeverReachedDoesNotWithholdTheWrite(@TempDir Path level) {
		freshlyCreatedLevel(level);

		FoundingInProgress.begin();
		FoundingInProgress.requestAbort();

		assertFalse(mintInto(level).isEmpty(),
				"a world that founded anyway was treated as abandoned");
	}

	// --- the verdict ---------------------------------------------------------------------------

	/**
	 * The verdict has to outlive the board, because everything that asks it runs after the board has
	 * closed: {@code foundOnce} clears the founding in its {@code finally} and returns, and the
	 * listeners behind it are the ones that would write.
	 */
	@Test
	void theVerdictOutlivesTheBoardThatCarriedIt() {
		abandonAFounding();

		assertFalse(FoundingInProgress.founding(), "the board is still open");
		assertTrue(FoundingInProgress.abandoned(), "the verdict died with the board it was raised on");
	}

	/** And belongs to the founding that raised it. The next world is not abandoned by the last one. */
	@Test
	void theNextWorldDoesNotInheritTheVerdict() {
		abandonAFounding();
		FoundingInProgress.begin();

		assertFalse(FoundingInProgress.abandoned(), "the next world inherited an abandonment");
	}

	/**
	 * Including the world that runs no founding at all: opening an existing save after abandoning a
	 * creation must not leave that save's writes refused. {@code foundOnce} drops the verdict before
	 * it decides anything, which is the path a founded world takes — it never reaches {@code begin}.
	 */
	@Test
	void aStartThatFoundsNothingAlsoDropsThePreviousVerdict() {
		abandonAFounding();
		FoundingInProgress.clearVerdict();

		assertFalse(FoundingInProgress.abandoned());
	}

	// --- and the writes that do not exist yet ---------------------------------------------------

	/**
	 * <b>The half that survives this commit.</b> Guarding the one write there is fixes today; what
	 * broke T2.6c's claim was that a write could be added after the founding without anyone noticing
	 * it was after the founding. So the code that can reach into a world's own directory is
	 * enumerated by name here, and a new one fails this test on the commit that adds it.
	 *
	 * <p>Two nets, because either alone has a hole. The first is every call that puts bytes on a disk
	 * at all — today the mod has exactly one file writer, and a second one is a decision rather than a
	 * refactor. The second is every resolution of a path inside a world, which is how such a write
	 * would find a level to land in; the two commands named there only read from theirs, measuring
	 * free space. {@code WorldLanguages} is where the two meet, and it is the one that asks the verdict
	 * first.
	 *
	 * <p>The scan reads {@code src/main/java} only. The client's half of the abort deletes a level and
	 * writes nothing into one, and is covered by {@code AbandonedCreation} rather than here.
	 */
	@Test
	void everythingThatCanReachIntoALevelDirectoryIsAccountedFor() {
		assertEquals(
				Set.of("FoundingMarker.java", "LanguageMint.java"),
				SourceScan.filesMatching(Pattern.compile(
						"Files\\.(write|writeString|newBufferedWriter|newOutputStream|move|copy"
								+ "|createDirectory|createDirectories|createFile|delete"
								+ "|deleteIfExists)\\(|NbtIo\\.write\\(")),
				"a third place in the mod writes to the filesystem; a write that can land inside a "
						+ "world has to be behind the founding's verdict (§S3.2.4, T2.6e), unless it "
						+ "is the founding's own marker, which precedes the verdict on purpose (T2.6g)");

		assertEquals(
				Set.of("PreGenCommand.java", "SizingCommand.java", "WorldFounding.java",
						"WorldLanguages.java"),
				SourceScan.filesMatching(Pattern.compile("getWorldPath\\(")),
				"something new resolves a path inside a world; if it writes after the founding, it has "
						+ "to ask FoundingInProgress.abandoned() first, and be listed here either way "
						+ "(§S3.2.4). WorldFounding is the one that writes before it — the marker is "
						+ "raised ahead of the years so that it survives them (T2.6g)");

		assertEquals(
				Set.of("WorldLanguages.java"),
				SourceScan.filesMatching(Pattern.compile("FoundingInProgress\\.abandoned\\(\\)")),
				"the set of writes behind the founding's verdict changed");

		assertEquals(
				Set.of("WorldLanguages.java"),
				SourceScan.filesMatching(Pattern.compile("LanguageMint\\.mint\\(")),
				"a second caller mints a datapack into a world, past the guarded one");
	}

	/** And the verdict is raised in one place: where the abort actually lands. */
	@Test
	void theVerdictIsRaisedOnlyWhereTheFoundingStops() {
		assertEquals(
				Set.of("WorldFounding.java"),
				SourceScan.filesMatching(Pattern.compile("FoundingInProgress\\.abandon\\(\\)")),
				"something other than the founding's own abort handler declares a world abandoned");
	}

	// --- helpers -------------------------------------------------------------------------------

	/** A founding that ran and was abandoned, left in the state {@code foundOnce} leaves behind. */
	private static void abandonAFounding() {
		FoundingInProgress.begin();
		FoundingInProgress.requestAbort();
		FoundingInProgress.abandon();
		FoundingInProgress.clear();
	}

	private static List<Identifier> mintInto(Path level) {
		return WorldLanguages.mintInto(packRoot(level), SEED, GENERATORS, CONCEPTS);
	}

	private static Path packRoot(Path level) {
		return level.resolve("datapacks").resolve(LanguageMint.PACK_DIRECTORY);
	}

	/**
	 * A level directory as the create-world screen leaves it: a {@code level.dat} of the settings the
	 * player is on their way back to change, a session lock, and the empty datapack folder the pack
	 * repository scanned on the way in.
	 */
	private static void freshlyCreatedLevel(Path level) {
		try {
			Files.createDirectories(level.resolve("datapacks"));
			Files.write(level.resolve("level.dat"), new byte[] {0x0A, 0x00, 0x00});
			Files.writeString(level.resolve("session.lock"), "☃");
		} catch (IOException failure) {
			throw new UncheckedIOException("cannot lay out " + level, failure);
		}
	}

	/** Relative path to content, for every file under {@code root}. Directories count as entries. */
	private static Map<String, String> snapshot(Path root) {
		Map<String, String> digests = new TreeMap<>();

		try (Stream<Path> paths = Files.walk(root)) {
			for (Path path : paths.toList()) {
				digests.put(root.relativize(path).toString(),
						Files.isDirectory(path) ? "<directory>" : sha256(path));
			}
		} catch (IOException failure) {
			throw new UncheckedIOException("cannot walk " + root, failure);
		}

		return digests;
	}

	private static String sha256(Path file) throws IOException {
		try {
			return HexFormat.of().formatHex(
					MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(file)));
		} catch (NoSuchAlgorithmException impossible) {
			throw new IllegalStateException("no SHA-256 in this JVM", impossible);
		}
	}

	/**
	 * One generator key, built here rather than loaded: what this test is about is whether a file
	 * appears, so the smallest phonology that can mint a word is the honest fixture. The shipped
	 * tongues are {@code LanguageMintTest}'s subject.
	 */
	private static LanguageGenerators oneGenerator() {
		Phonology.Pool onsets = new Phonology.Pool(List.of("k", "m", "th", "r"),
				new Phonology.SampleRange(3, 4));
		Phonology.Pool nuclei = new Phonology.Pool(List.of("a", "i", "u", "o"),
				new Phonology.SampleRange(3, 4));
		Phonology.Pool codas = new Phonology.Pool(List.of("n", "s", "l"),
				new Phonology.SampleRange(2, 3));
		Phonology.Pool patterns = new Phonology.Pool(List.of("CV", "CVC"),
				new Phonology.SampleRange(2, 2));

		return LanguageGenerators.of(Map.of(Identifier.parse("dwarfcraft:divine"),
				new Phonology(onsets, nuclei, codas, patterns, new Phonology.SampleRange(2, 3))));
	}
}
