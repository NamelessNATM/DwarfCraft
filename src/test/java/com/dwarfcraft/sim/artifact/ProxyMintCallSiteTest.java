package com.dwarfcraft.sim.artifact;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * §2.4's asymmetry as a build failure: <b>worldgen composition mints a locatable proxy, live
 * composition does not</b>, and the call sites that could change that are pinned by name.
 *
 * <p>The compiler already makes minting impossible outside {@code com.dwarfcraft.sim.artifact} —
 * {@link Proxied} cannot be built anywhere else, and {@link ArtifactLedger#register} accepts
 * nothing else. What the compiler cannot say is what that package contains, or who calls into it.
 * This reads the source and says both.
 *
 * <p><b>The failure this exists to catch has no symptom.</b> A proxy minted on every composition
 * produces no error, no warning and no wrong answer that anyone would notice: every book simply
 * becomes findable, the belief layer stops being attached to a bounded set, and §2.7's promise that
 * a player-written work is unfindable quietly stops holding. Nothing counts proxies, so nobody
 * would be short of anything they knew to expect. A test that read behaviour could only catch it by
 * knowing in advance which books ought not to be there; reading the call sites catches it on the
 * commit that introduces one, which is the same trade {@code MintCallSiteTest} makes for figures.
 *
 * <p>Reading source text is crude, and that is the point: it sees the call site the way a person
 * reading the diff would, and cannot be satisfied by an indirection.
 */
class ProxyMintCallSiteTest {
	private static final Path MAIN = Path.of("src/main/java");
	private static final Path ARTIFACT = MAIN.resolve("com/dwarfcraft/sim/artifact");

	/**
	 * <b>One door.</b> The ledger takes a token, the token is built in exactly one place, and that
	 * place is the whole set of code that can enter a proxy into the world — everything else in the
	 * mod is in this test's position, able to name the types and unable to make one.
	 */
	@Test
	void theLedgersArgumentIsBuiltOnlyByTheWorldgenMint() {
		assertEquals(
				Set.of("WorldgenProxyMint.java"),
				filesMatching(Pattern.compile("Proxied\\.of\\(")),
				"something other than the worldgen mint can enter a locatable proxy (§2.4)");
	}

	/**
	 * And the ledger accepts that token and nothing else. A second overload taking a bare record
	 * would leave the door standing with the wall removed from beside it.
	 */
	@Test
	void theLedgerAcceptsTheTokenAndNothingElse() {
		String ledger = read(ARTIFACT.resolve("ArtifactLedger.java"));
		List<String> accepted = Pattern.compile("public void register\\((\\w+) ").matcher(ledger)
				.results()
				.map(match -> match.group(1))
				.sorted()
				.toList();

		assertEquals(List.of("Proxied"), accepted,
				"the artifact ledger accepts a proxy that did not come through the worldgen mint");
	}

	/**
	 * <b>The asymmetry itself.</b> The mint is called from the region scratch buffer and from
	 * nowhere else — and a scratch buffer exists only while a region is being generated, so a proxy
	 * minted through it is a proxy minted by worldgen by construction.
	 *
	 * <p>This is the assertion that fails on the obvious implementation. {@code CompositionStage}
	 * and {@code Library} are the halves both clocks run through: a mint in either would proxy every
	 * book anyone ever wrote, and the name of the file appearing here is what makes that a decision
	 * rather than a diff nobody read closely.
	 */
	@Test
	void theMintIsCalledOnlyFromTheGenerationPath() {
		assertEquals(
				Set.of("RegionScratch.java"),
				filesMatching(Pattern.compile("WorldgenProxyMint\\.forWorldgen\\(")),
				"something outside region generation mints a locatable proxy (§2.4)");
	}

	/**
	 * And the shared composition path names none of this — including the live clock's own door, which
	 * is no longer hypothetical. {@code LiveComposition} is the file §2.7's "no locatable proxy, no
	 * belief layer, nobody rumouring about it" is a statement about: it cannot see the artifact
	 * package at all, so a work composed during play is unfindable by construction rather than by
	 * having been left out.
	 */
	@Test
	void theSharedCompositionPathCannotReachTheArtifactPackage() {
		Set<String> reaching = filesMatching(Pattern.compile("com\\.dwarfcraft\\.sim\\.artifact"));

		for (String shared : List.of("CompositionStage.java", "Library.java", "RegionLibrary.java",
				"LiveComposition.java", "PerSiteStage.java", "BookProjection.java",
				"WrittenContent.java")) {
			assertTrue(!reaching.contains(shared), shared + " imports the artifact package; the path "
					+ "a live composition takes must not be able to mint a proxy (§2.4, §2.7)");
		}
	}

	/**
	 * Membership of this package is minting rights, because anything inside it can build the token
	 * the ledger demands. This list is the review that adding a file here deserves — a new one is
	 * not a refactor, it is a new way for the world to decide a thing can be found.
	 */
	@Test
	void onlyTheMintAndTheLedgerLiveInTheArtifactPackage() {
		assertEquals(
				Set.of("ArtifactLedger.java", "ArtifactLedgerData.java", "ArtifactLedgerStorage.java",
						"ArtifactRecord.java", "Proxied.java", "WorldgenProxyMint.java"),
				names(ARTIFACT));
	}

	/** Every {@code .java} under {@code src/main/java} whose text matches, by file name. */
	private static Set<String> filesMatching(Pattern pattern) {
		Set<String> matched = new TreeSet<>();

		try (Stream<Path> sources = Files.walk(MAIN)) {
			sources.filter(path -> path.toString().endsWith(".java"))
					.filter(path -> pattern.matcher(read(path)).find())
					.forEach(path -> matched.add(path.getFileName().toString()));
		} catch (IOException failure) {
			throw new UncheckedIOException("cannot read " + MAIN.toAbsolutePath(), failure);
		}

		assertTrue(!matched.isEmpty(), "nothing matched " + pattern + "; the scan is looking in the "
				+ "wrong place and would pass however many call sites existed");
		return matched;
	}

	private static Set<String> names(Path directory) {
		try (Stream<Path> files = Files.list(directory)) {
			Set<String> found = new TreeSet<>();
			files.forEach(path -> found.add(path.getFileName().toString()));
			return found;
		} catch (IOException failure) {
			throw new UncheckedIOException("cannot list " + directory.toAbsolutePath(), failure);
		}
	}

	private static String read(Path path) {
		try {
			return Files.readString(path);
		} catch (IOException failure) {
			throw new UncheckedIOException("cannot read " + path.toAbsolutePath(), failure);
		}
	}
}
