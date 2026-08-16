package com.dwarfcraft.sim.artifact;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.harness.SourceScan;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Artifacts §1 as a build failure: <b>one function mints an artifact, and nothing else anywhere
 * writes the flag.</b>
 *
 * <p>§1 says three things exist together — a flag on the item, a reference from the item to its
 * record, and the record — and that there is no state where an item is flagged with no record or a
 * record points at nothing. Here the first two are one component: the flag <em>is</em> the presence
 * of {@code ModRegistries.ARTIFACT} and its value is the reference, so a flagged stack with no id
 * is not a state the type can express and only the third pairing has to be guarded at all.
 *
 * <p><b>The failure this exists to catch has no symptom.</b> A second writer of the flag produces
 * no error and no wrong answer anybody would notice: the stack says it is something, the ledger has
 * never heard of it, and every read resolves to a well-formed absence because that is the resolve
 * contract (§S2.3). Nothing counts named objects, so nobody would be short of anything they knew to
 * expect — the world would simply accumulate items claiming a name no record backs, and the first
 * report of it would be a player asking why a tooltip says nothing. A behavioural test could only
 * catch that by knowing in advance which stack was wrongly flagged. Reading the source catches it
 * on the commit that introduces the second writer, which is the trade {@code ProxyMintCallSiteTest}
 * and {@code MintCallSiteTest} already make for proxies and for figures.
 *
 * <p><b>The clearing half is asserted as an absence, not as a chokepoint.</b> §11.2 makes the flag
 * a latch: set once, never cleared while the item lives. A private clear path with one caller would
 * satisfy a one-door scan and still be the thing §11.2 forbids, so the scan below expects the
 * matched set to be <em>empty</em> rather than to be a single trusted file.
 */
class OneMintingDoorTest {
	private static final Path MAIN = Path.of("src/main/java");
	private static final Path ARTIFACT = MAIN.resolve("com/dwarfcraft/sim/artifact");

	/** The component, wherever it is named. Comments and string literals are already stripped. */
	private static final Pattern FLAG = Pattern.compile("ModRegistries\\.ARTIFACT\\b");

	/** Writing it, in both idioms: onto a live stack, and into a template's component patch. */
	private static final Pattern WRITE = Pattern.compile("\\.set\\(\\s*ModRegistries\\.ARTIFACT\\b");

	/** Clearing it, in every shape the API offers. Expected to match nothing at all. */
	private static final Pattern CLEAR = Pattern.compile(
			"remove\\(\\s*ModRegistries\\.ARTIFACT\\b|ModRegistries\\.ARTIFACT\\s*,\\s*null");

	/**
	 * <b>The flag is declared in one place</b>, which is the precondition for the scans below meaning
	 * anything: a second component of the same type would be a second flag, and every guard here
	 * would go on passing while items carried whichever one the writer nearest to hand used.
	 */
	@Test
	void theFlagIsDeclaredInExactlyOnePlace() {
		assertEquals(Set.of("ModRegistries.java"),
			SourceScan.filesMatching(Pattern.compile("DataComponentType<ArtifactId>")),
			"the artifact flag is declared outside the one registration site; identifiers are "
					+ "registered in one place, and two of these is two flags");
	}

	/**
	 * <b>Nothing outside the mint writes the flag.</b> This is Artifacts §1's sentence, and the whole
	 * reason the file it names is a file rather than a few lines at each place a name is deserved.
	 */
	@Test
	void theFlagIsWrittenOnlyByTheMint() {
		assertEquals(Set.of("ArtifactMint.java"), SourceScan.filesMatching(WRITE),
			"something other than the mint writes the artifact flag; the flag, the reference and the "
					+ "record are minted in one operation and there is no second door (§1)");
	}

	/**
	 * And it is not <em>named</em> anywhere else either, which is what closes the gap the write scan
	 * leaves: a local holding the component type would be written through a name this scan does not
	 * know, and the assertion above would pass.
	 *
	 * <p>Readers are legitimate and none exist yet — a tooltip, a screen and a command all have to
	 * ask whether the thing in a hand is something. When the first lands, the file it lands in is
	 * added here, and that is the point: this list is the review a new reader of the flag deserves,
	 * and the diff that adds a file to it is the diff a person looks at.
	 */
	@Test
	void theFlagIsNamedOnlyByTheMint() {
		assertEquals(Set.of("ArtifactMint.java"), SourceScan.filesMatching(FLAG),
			"the artifact flag is named outside the mint; a reader is welcome here and joins this "
					+ "list, but it arrives as a decision rather than as a diff nobody read closely");
	}

	/**
	 * <b>There is no clear path at all</b> (§11.2). Not a private one, not a guarded one, not one
	 * with a single caller.
	 *
	 * <p>The empty set is the assertion. A latch with a clear path is not a latch, and the scan that
	 * would accept a single trusted clearer is the scan that lets the first bug about a name that
	 * vanished be fixed by adding a second.
	 */
	@Test
	void nothingClearsTheFlag() {
		assertEquals(Set.of(), SourceScan.filesMatching(CLEAR),
			"something clears the artifact flag; status is a latch that exits only when the object "
					+ "does, so there is no clear path — not a private one (§11.2)");
	}

	/**
	 * <b>The record exists before the item claims one.</b> Both writes are in the mint, and the
	 * ledger goes first: the install refuses a duplicate id by throwing, so a failure there leaves an
	 * unflagged stack, while flagging first would leave an item pointing at a record that was never
	 * entered — which is precisely the state §1 says never exists.
	 *
	 * <p>Order asserted by position because that is what the rule is. Nothing here can check that the
	 * two lines stay together; what it can check is that if they run, they run this way round.
	 */
	@Test
	void theRecordIsEnteredBeforeTheItemIsFlagged() {
		String mint = SourceScan.code(read(ARTIFACT.resolve("ArtifactMint.java")));

		int installed = mint.indexOf(".installRecord(");
		int flagged = mint.indexOf(".set(");

		assertTrue(installed >= 0, "the mint no longer enters the record into the ledger; this scan "
				+ "is looking at the wrong code and would pass however the two halves were ordered");
		assertTrue(flagged >= 0, "the mint no longer writes the flag");
		assertTrue(installed < flagged,
			"the mint flags the item before the record is entered; an install that throws would then "
					+ "leave a stack pointing at a record nothing holds (§1)");
	}

	/**
	 * <b>And the ledger is written through those two doors only.</b> {@code installRecord} is the one thing
	 * that puts a record in the table: {@link ArtifactLedger#register} calls it for the worldgen
	 * proxy, {@code ArtifactMint} calls it for everything else, and a third caller is a third way for
	 * a named object to come into existence.
	 */
	@Test
	void theLedgerIsInstalledIntoByTheMintAndTheProxyDoorAlone() {
		assertEquals(Set.of("ArtifactLedger.java", "ArtifactMint.java"),
			SourceScan.filesMatching(Pattern.compile("\\binstallRecord\\(")),
			"something outside the two mints enters a record into the artifact ledger (§1)");
	}

	/**
	 * <b>Entering a record is package-private, so the scans above are backed by the compiler rather
	 * than only by a grep.</b> This is {@link Proxied}'s rule one level down: outside this package
	 * the ledger has no way in that does not go through a token only a mint can build.
	 *
	 * <p>The record's own constructor is public and has to be — a public record's canonical
	 * constructor cannot be narrowed, and this one is public because {@link ArtifactLedger#resolve}
	 * hands records out. That is why the chokepoint is the install and not the construction:
	 * building a record is free and means nothing, and it is entering one that makes an object exist.
	 * {@link ArtifactRecord#unclaimed} is narrowed anyway, so the ordinary way to build one is inside
	 * the package too.
	 */
	@Test
	void enteringARecordIsPackagePrivate() throws NoSuchMethodException {
		Method install = ArtifactLedger.class.getDeclaredMethod("installRecord", ArtifactRecord.class);

		assertFalse(Modifier.isPublic(install.getModifiers()),
			"the ledger's installRecord is public; minting rights are membership of the artifact package, "
					+ "and a public install hands them to the whole mod (§1)");

		Method unclaimed = ArtifactRecord.class.getDeclaredMethod("unclaimed",
				com.dwarfcraft.sim.id.ArtifactId.class, Named.class, java.util.Optional.class,
				Creation.class, Whereabouts.class);

		assertFalse(Modifier.isPublic(unclaimed.getModifiers()),
			"the record's factory is public; nothing outside the package has any use for a record it "
					+ "cannot enter");
	}

	/**
	 * And nothing outside the package builds one by either route. The compiler already says so; this
	 * says which files inside the package do it, because that is the list a reviewer wants when the
	 * next mint is proposed.
	 */
	@Test
	void theRecordIsBuiltOnlyByTheMints() {
		assertEquals(Set.of("ArtifactMint.java", "ArtifactRecord.java", "WorldgenProxyMint.java",
					"CopyMint.java"),
			SourceScan.filesMatching(Pattern.compile("ArtifactRecord\\.unclaimed\\(|new ArtifactRecord\\(")),
			"a locatable record is built somewhere other than the two minting doors and its own "
					+ "transitions (§1)");
	}

	/**
	 * <b>The mint reaches the world and the record does not.</b> The mint holds a stack and an item
	 * registry because naming a crown means reading what the crown is; the record keeps a bare
	 * identifier, so the ledger stays loadable without a world and a save carries no item registry
	 * lookup (§S2.4).
	 */
	@Test
	void onlyTheMintTouchesTheItemRegistry() {
		Set<String> reaching = SourceScan.filesMatching(Pattern.compile("BuiltInRegistries\\.ITEM\\b"));

		for (String inside : List.of("ArtifactRecord.java", "Named.java", "ArtifactLedger.java",
				"ArtifactLedgerData.java")) {
			assertFalse(reaching.contains(inside), inside + " resolves an item against the registry; "
					+ "what a named thing is travels as a bare identifier, and a store that has to be "
					+ "readable without a world must not need one to parse");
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
