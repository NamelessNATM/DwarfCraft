package com.dwarfcraft.sim.site;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.harness.SourceScan;
import com.dwarfcraft.sim.id.CivId;
import com.dwarfcraft.sim.id.RegionId;
import com.dwarfcraft.sim.id.SiteId;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * F2.5's writer guard: <b>one link object, filed in both indexes, minted through one door</b>
 * (§59.9).
 *
 * <p>DF's single link creator has 123 callers. It binary-searches the pair, mints only if there is
 * no link, and files what it made into the entity's vector <em>and</em> the site's. "Which side
 * does a link live on" is not a per-call-site choice, and the failure mode of getting it wrong is
 * the reason this is a guard: a link filed on one side only is invisible from either side alone —
 * the entity lists a site that lists no entity, and both reads look correct.
 *
 * <p>The stale-copy half is ours rather than DF's. Its link is a struct that callers mutate in
 * place, so one object in two vectors is free; ours is a record, so a stamp makes a new value and
 * an index holding link objects would hold copies that stopped moving. The indexes hold bonds.
 */
class ALinkIsOneObjectInTwoIndexesTest {
	private static final Path WRITER = Path.of("src/main/java/com/dwarfcraft/sim/site/SiteLinks.java");

	private static final RegionId REGION = RegionId.of(0x5175_E11FL, 1, -1);

	private static final SiteId HOLD = SiteId.of(REGION, 0);

	private static final CivId FOUNDER = CivId.of(0x5175_E11FL, 0);

	/** The mint stamps nothing meaningful: type, flags and archive are all the caller's (§59.9). */
	@Test
	void aFreshLinkMeansNothingYet() {
		EntitySiteLink minted = EntitySiteLink.fresh(FOUNDER, HOLD);

		assertEquals(SiteLinkType.NONE, minted.type(),
				"a link is born with a type, so nothing distinguishes filed-but-unstamped from meant");
		assertEquals(Set.of(), minted.flags(), "the mint stamps a meaning the caller did not ask for");
		assertEquals(Set.of(), minted.archived(), "a link is born with a history it never had");
		assertFalse(minted.holding(),
				"a freshly minted link makes its entity the site's owner, so filing a link and "
						+ "meaning one are the same act");
	}

	@Test
	void oneStampFilesOneObjectInBothIndexes() {
		SiteLinks links = new SiteLinks();
		EntitySiteLink stamped = links.stamp(FOUNDER, HOLD, SiteLinkType.ALL, SiteLinkFlag.RESIDENCE);

		assertEquals(1, links.size());
		assertEquals(List.of(stamped), links.of(FOUNDER), "the entity's index does not hold the link");
		assertEquals(List.of(stamped), links.at(HOLD), "the site's index does not hold the link");
		assertEquals(stamped, links.between(FOUNDER, HOLD).orElseThrow());
	}

	/**
	 * The get-or-create half, which is what keeps a year-1 founding at two links: a second call for
	 * a pair that already has one finds it and stamps on top, rather than appending a second tie.
	 */
	@Test
	void aSecondCallForThePairIsAGet() {
		SiteLinks links = new SiteLinks();
		links.stamp(FOUNDER, HOLD, SiteLinkType.ALL, SiteLinkFlag.LAND_FOR_HOLDING);
		links.stamp(FOUNDER, HOLD, SiteLinkType.ALL, SiteLinkFlag.CAPITAL);

		assertEquals(1, links.size(), "the second stamp created a link instead of getting one");
		assertEquals(1, links.of(FOUNDER).size(), "the entity's index grew a duplicate");
		assertEquals(1, links.at(HOLD).size(), "the site's index grew a duplicate");

		EntitySiteLink held = links.between(FOUNDER, HOLD).orElseThrow();
		assertTrue(held.carries(SiteLinkFlag.LAND_FOR_HOLDING) && held.carries(SiteLinkFlag.CAPITAL),
				"stamping is additive: a later meaning replaced an earlier one instead of joining it");
	}

	/**
	 * The stale-copy guard, and the reason the indexes hold bonds. An implementation that stores
	 * link objects per index and updates the one it was asked through leaves the other side reading
	 * a link whose flags stopped moving — which reads correctly from whichever index was updated.
	 */
	@Test
	void bothIndexesSeeAReStamp() {
		SiteLinks links = new SiteLinks();
		links.stamp(FOUNDER, HOLD, SiteLinkType.ALL, SiteLinkFlag.RESIDENCE);
		links.stamp(FOUNDER, HOLD, SiteLinkType.ALL, SiteLinkFlag.CAPITAL);

		EntitySiteLink fromEntity = links.of(FOUNDER).getFirst();
		EntitySiteLink fromSite = links.at(HOLD).getFirst();

		assertEquals(fromEntity, fromSite, "the two indexes disagree about one link");
		assertTrue(fromSite.carries(SiteLinkFlag.CAPITAL),
				"the site's index is reading a link that was re-stamped through the entity's");
	}

	/** Two entities may hold links to one site at once, and neither is wrong (D12). */
	@Test
	void aSiteCarriesLinksFromMoreThanOneEntity() {
		CivId rival = CivId.of(0x5175_E11FL, 1);
		SiteLinks links = new SiteLinks();
		links.stamp(FOUNDER, HOLD, SiteLinkType.ALL, SiteLinkFlag.RESIDENCE);
		links.stamp(rival, HOLD, SiteLinkType.ALL, SiteLinkFlag.RESIDENCE);

		assertEquals(2, links.at(HOLD).size());
		assertEquals(List.of(FOUNDER, rival), links.holders(HOLD),
				"ownership is a predicate over the link list and answers with everyone it finds");
	}

	/**
	 * Ownership is the predicate and not a field. A site nobody holds answers empty — a ruin's
	 * normal state — and the link that is filed but unstamped is not an owner.
	 */
	@Test
	void ownershipIsDerivedFromTheList() {
		SiteLinks links = new SiteLinks();

		assertEquals(List.of(), links.holders(HOLD), "a site with no links has an owner");

		links.stamp(FOUNDER, HOLD, SiteLinkType.ALL, SiteLinkFlag.LAND_FOR_HOLDING);
		assertEquals(List.of(), links.holders(HOLD),
				"holding land at a site made its holder the site's owner; residence is the predicate");

		links.stamp(FOUNDER, HOLD, SiteLinkType.ALL, SiteLinkFlag.RESIDENCE);
		assertEquals(List.of(FOUNDER), links.holders(HOLD));
	}

	/**
	 * A link's type is what the tie <em>is</em>, stamped once. Nothing in the founding path retypes
	 * one, and a door that quietly did would turn a lapsed tie into a different kind of tie with no
	 * trace — the opposite of what the archive word exists for.
	 */
	@Test
	void aLinkIsNotRetyped() {
		SiteLinks links = new SiteLinks();
		links.stamp(FOUNDER, HOLD, SiteLinkType.ALL, SiteLinkFlag.RESIDENCE);

		assertThrows(IllegalArgumentException.class,
				() -> links.stamp(FOUNDER, HOLD, SiteLinkType.NONE));
	}

	/**
	 * And no second minting door. Both halves are asserted the way §59's absences are: the
	 * <em>presence</em> of the one door alongside the absence of any other, so a rename cannot
	 * quietly satisfy it and an empty file cannot pass it.
	 */
	@Test
	void thereIsOneMintingDoor() {
		assertEquals(Set.of("EntitySiteLink.java"),
				SourceScan.filesMatching(Pattern.compile("new\\s+EntitySiteLink\\s*\\(")),
				"something outside the record constructs a link. A link built directly is filed in "
						+ "neither index, and the failure is invisible from either side alone");

		assertEquals(Set.of("SiteLinks.java"),
				SourceScan.filesMatching(Pattern.compile("EntitySiteLink\\.fresh\\s*\\(")),
				"something other than the writer mints a link, so a link exists that no index holds");

		assertEquals(Set.of("SiteLinks.java"),
				SourceScan.filesMatching(Pattern.compile("\\.(stamped|cleared)\\s*\\(")),
				"something stamps a link outside the writer. The link lives in the writer's map, so a "
						+ "stamp applied to a value a caller is holding is a lost write that reads "
						+ "correctly at the call site");
	}

	/**
	 * Nothing removes a link, which is what makes <em>has this entity ever held a site</em> and
	 * <em>does it hold one now</em> different questions over the same list (§59.13, §59.14).
	 */
	@Test
	void thereIsNoRemovalDoor() {
		String writer = SourceScan.code(read(WRITER));

		assertTrue(writer.contains("links.put("),
				"the writer no longer writes links, so the absences below assert nothing");

		for (String removal : List.of("links.remove(", "byEntity.remove(", "bySite.remove(",
				"links.clear(", "unlink")) {
			assertFalse(writer.contains(removal),
					() -> "the link writer names " + removal + ". A lapsed claim is a link with archived "
							+ "flags, never an absent link (§59.13)");
		}
	}

	/** The bond is the identity, and it is what the map is keyed by rather than the object. */
	@Test
	void theBondIsTheIdentity() {
		SiteLinks links = new SiteLinks();
		EntitySiteLink first = links.stamp(FOUNDER, HOLD, SiteLinkType.ALL, SiteLinkFlag.RESIDENCE);

		assertEquals(new EntitySiteLink.Bond(FOUNDER, HOLD), first.bond());
		assertEquals(first, links.between(FOUNDER, HOLD).orElseThrow(),
				"a link is not findable by the pair that identifies it");
	}

	private static String read(Path path) {
		try {
			return Files.readString(path);
		} catch (IOException failure) {
			throw new UncheckedIOException("cannot read " + path.toAbsolutePath(), failure);
		}
	}
}
