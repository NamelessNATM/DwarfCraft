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
	void theLedgersArgumentIsBuiltOnlyByTheWorldgenMints() {
		assertEquals(
				Set.of("WorldgenProxyMint.java", "CopyMint.java"),
				filesMatching(Pattern.compile("Proxied\\.of\\(")),
				"something other than the worldgen mints can enter a locatable proxy (§2.4)");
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
				// Whereabouts is a value type on the record and names nothing in this package. It
				// lives here because it is meaningless outside a locatable object, and it is on the
				// list because membership is minting rights whatever the file turns out to hold.
				// Displacement is here for the same reason and passes the same review: it is a value
				// type on the log, it builds no token, and it is meaningless outside a locatable
				// object. What it does add is a second writer of the slot — the ledger's displace —
				// which is a way for the world to move a thing, never a way to decide one exists.
				// Claimants and Census join on the same terms: value types the record owns, built by
				// nobody in particular, meaningless outside a named object. Neither can name a
				// claimant or a place except by id, so neither adds a way to decide a thing exists.
				// ArtifactMint is the second door and is meant to be one: it is the live half of
				// Artifacts §1, the only writer of the flag on an item, and it holds no privilege
				// this package does not already grant every file in it. Named joins on the terms
				// Whereabouts and Claimants did — a value type the record owns, meaningless outside a
				// named object, building no token and naming nothing but an id and a carrier.
				// ArtifactNames is the newest and takes the same review. It names an object and
				// nothing else: it builds no token, reaches no ledger, and holds datapack text
				// rather than world state — what it decides is which register a name is drawn
				// from, never that a thing exists. It is here rather than in sim.title because
				// choosing the register is the artifact layer's business, the way choosing a
				// work's is the book layer's (GeneratedTitles), and the generator below both must
				// not learn which one asked.
				// Creation joins on the same terms as Displacement, and is the narrower of the two:
				// a value type the record owns, naming a figure and a site by id and nothing else,
				// meaningless outside a named object. It adds no writer at all — it is stamped by
				// the two mints that already decide a thing exists and is never rewritten after —
				// so it is an account of a decision rather than a way to make one.
				// ClaimKind, ClaimantId and ArtifactClaim are the claimant side of a claim, and they
				// take the review together. None of them builds a token or reaches a ledger: the
				// first is a sealed set of four reasons, the second is a key, and the third is the
				// pair plus the years it held. What they add is a second two-sided writer — the
				// ledger's claim and renounce — which is a way for somebody to want a thing that
				// already exists, never a way to decide one does. They are here rather than in
				// sim.claim because that package is what somebody believes about the world and this
				// is a fact of it: the two share a word and nothing else (Artifacts §4).
				// CensusPass is the first file here that is a pass rather than a value type, and it
				// takes the review on those terms. It builds no token and reaches no mint: it walks
				// records that already exist and writes one field on each of them, once, at the end
				// of the founding. What it adds is a writer — the ledger's stamp — which is a way
				// for the world to write down what it believes about a thing that exists, never a
				// way to decide one does. It is here rather than in sim.history because it is a
				// query over the provenance log and the location slot, and both of those are this
				// package's (Artifacts §6.1).
				// LastSeen is the second file here that is not a value type of the record, and it is
				// the first that stores nothing at all: it is the composition §6.2 describes, and it
				// has no codec precisely so that an answer assembled per ask cannot be persisted. It
				// builds no token, reaches no mint and writes nothing — it reads the census off a
				// record and a knower's statement off the claim ledger, and it is here because both
				// the snapshot and the object are this package's, the way CensusPass is.
				// Destruction takes Creation's review and reaches the same answer from the far end of
				// an object's life: a value type the record owns, naming a figure and a site by id
				// and nothing else, meaningless outside a named object. What it adds is a writer —
				// the ledger's destroy — and that writer is the one this whole list is about, so it
				// is worth saying plainly: it ends an object and it never removes one. A record is
				// what an artifact has instead of immunity (§7.2), so a file here that could delete
				// an entry would be a way for the world to decide a thing never existed, which is
				// strictly worse than a way to decide one does.
				// CopyMint is the newest name here and takes the same review as the rest. It builds no
				// token the package does not already build and reaches no ledger: it is a pure
				// function from an act of copying to the record of the book that act made, which is
				// WorldgenProxyMint's shape applied to the other thing a pass does with literature
				// (Artifacts §8.1). What it adds is objects — many of them, one per copy — and that
				// is a cost to the resident set rather than a new way for one to come into existence.
				// Transformation takes Displacement's review and reaches the same answer: a value
				// type on a log, building no token, meaningless outside a named object. What it adds
				// is a writer of the record's other rewritable slot — the ledger's transform — which
				// is a way for a thing that exists to become another form of itself, never a way to
				// decide one exists. §8.2 is the whole of it: the id, the name and the record are
				// the ones that were already there.
				// SmithingHook is the first file here driven by a player rather than by a pass, and
				// it takes the review on that basis. It is a caller and not a member in everything
				// but the package statement: it builds no token, enters no record, and its body is a
				// server-side check and one call to the transform door. It is here rather than
				// beside the mixin because a mixin cannot be tested without a game and this can —
				// the split sim.profession made for WorkstationHook — and it holds no privilege it
				// uses, which is what the scans in OneMintingDoorTest go on proving.
				Set.of("ArtifactClaim.java", "ArtifactLedger.java", "ArtifactLedgerData.java",
						"ArtifactLedgerStorage.java", "ArtifactMint.java", "ArtifactNames.java",
						"ArtifactRecord.java", "Census.java", "CensusPass.java", "ClaimKind.java",
						"CopyMint.java", "SmithingHook.java", "Transformation.java",
						"ClaimantId.java", "Claimants.java", "Creation.java", "Destruction.java",
						"Displacement.java", "LastSeen.java", "Named.java", "Proxied.java",
						"Whereabouts.java", "WorldgenProxyMint.java"),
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
