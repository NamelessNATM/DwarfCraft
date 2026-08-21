package com.dwarfcraft.sim.site;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.harness.SourceScan;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.lang.reflect.RecordComponent;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.regex.Pattern;

/**
 * F2.1's guard: <b>the allocator writes no entity-site link and no territory</b> (§59.9, §59.11).
 *
 * <p>DF's four founding functions contain zero stores to a site's link vector, and the allocator's
 * twelve-call census contains neither the influence disc nor the territory tile. Both stampings live
 * in the caller, immediately adjacent, on every founding path — so a freshly minted site has no
 * affiliation whatsoever and claims no ground.
 *
 * <p><b>This is a guard rather than a comment because the natural implementation does the opposite.</b>
 * The allocator holds the founder and the position at exactly the moment it should use neither, and
 * an implementation that stamps the founder's link while it has the founder in hand is one line, is
 * obviously correct-looking, and is invisible from either side of the link afterwards.
 *
 * <p>Written as a source scan and a component scan rather than as a behavioural assertion, for the
 * reason the entry gives about absences: "nothing here writes a link" is trivially green on a tree
 * where nothing writes links at all. So both halves assert the <em>presence</em> of what the
 * allocator does write alongside the absence of what it must not — the failing case is a field or a
 * call appearing, and a rename cannot quietly satisfy either.
 */
class AFreshSiteHasNoAffiliationTest {
	private static final Path ALLOCATOR =
			Path.of("src/main/java/com/dwarfcraft/sim/site/SiteAllocator.java");

	/** What the allocator does write. Asserted so the absences below cannot pass on an empty file. */
	private static final List<String> WRITES =
			List.of("defaultSiteType", "NameComposer", "tile.position()", "tile.mountain()");

	/**
	 * The stampings the caller owns. {@code TerritoryStamp} is the influence disc and the territory
	 * tile in one class; a link writer does not exist yet, and this names the shapes one would take
	 * so it cannot be reached from here on the day it does.
	 */
	private static final List<String> CALLER_STAMPS =
			List.of("TerritoryStamp", "Link", "link(", "claim", "Territory");

	@Test
	void theAllocatorWritesWhatItOwnsAndNothingTheCallerOwns() {
		String code = SourceScan.code(read(ALLOCATOR));

		for (String written : WRITES) {
			assertTrue(code.contains(written),
					() -> "the allocator no longer writes " + written + "; this guard now asserts "
							+ "the absence of stamping in a function that does nothing");
		}

		for (String stamp : CALLER_STAMPS) {
			assertFalse(code.contains(stamp),
					() -> "the site allocator names " + stamp + ". A site's links and its territory "
							+ "are stamped by the caller on every founding path, because what they "
							+ "mean depends on which door founded the site and the allocator is "
							+ "reason-agnostic (§59.9, §59.11)");
		}
	}

	/**
	 * The record's own side of it. A site carries who <em>built</em> it and nothing about who holds
	 * it, claims it, or has a link to it: ownership is a predicate over the link list, and DF's
	 * current-owner field — wired to nothing, persisted every save — is the one that eventually gets
	 * read as truth (D12).
	 */
	@Test
	void theRecordCarriesProvenanceAndNoOwnershipOrTerritory() {
		List<String> components = Arrays.stream(Site.class.getRecordComponents())
				.map(RecordComponent::getName)
				.toList();

		assertTrue(components.contains("maker"),
				"a site no longer records who built it, so the absences below assert nothing");

		for (String forbidden : List.of("owner", "holder", "links", "territory", "claim", "seat",
				"capital", "seed", "firstSeed")) {
			assertFalse(components.contains(forbidden),
					() -> "a site carries a " + forbidden + " field. Who holds a site now is derived "
							+ "from its links every time it is asked, its territory is recomputable "
							+ "from the site list (D13), and its seeds come off its key on demand "
							+ "(D17)");
		}
	}

	/**
	 * And no second door. The allocator is the only thing in the tree that <em>founds</em> a
	 * {@code Site}, which is what makes "the caller's single act is the registry write" true rather
	 * than conventional — a second founding site would be one that skipped the terrain arm.
	 *
	 * <p>{@code Site.java} is the record's own {@link Site#stampedDepth} wither and is not a second
	 * door: it copies a site that already exists, taking every component off {@code this} but the one
	 * the founding door is entitled to stamp (§59.9). It cannot make a site out of nothing, so it
	 * cannot be the thing that skipped the terrain arm.
	 */
	@Test
	void thereIsOneDoor() {
		assertEquals(List.of("Site.java", "SiteAllocator.java"),
				List.copyOf(SourceScan.filesMatching(Pattern.compile("new\\s+Site\\s*\\("))),
				"something other than the allocator constructs a site");
	}

	private static String read(Path path) {
		try {
			return Files.readString(path);
		} catch (IOException failure) {
			throw new UncheckedIOException("cannot read " + path.toAbsolutePath(), failure);
		}
	}
}
