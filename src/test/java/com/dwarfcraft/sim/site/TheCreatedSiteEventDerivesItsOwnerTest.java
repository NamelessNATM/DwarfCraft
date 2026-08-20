package com.dwarfcraft.sim.site;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.event.Event;
import com.dwarfcraft.sim.event.EventTypes;
import com.dwarfcraft.sim.harness.SourceScan;
import com.dwarfcraft.sim.id.CivId;
import com.dwarfcraft.sim.id.EntityId;
import com.dwarfcraft.sim.id.EventId;
import com.dwarfcraft.sim.id.GovernmentId;
import com.dwarfcraft.sim.id.SimId;
import com.dwarfcraft.sim.name.Name;
import com.dwarfcraft.sim.name.NameTypes;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.lang.reflect.Method;
import java.lang.reflect.Parameter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * F2.8: <b>the created-site event's owner is the ownership predicate, evaluated when the event is
 * minted</b> (§59.10, §59.11, D12).
 *
 * <p>DF's year-1 placement mints the event four instructions above the territory stamps and two
 * below the links, and the payload it fills in is entity, site and <em>the answer the link list
 * gives</em> — not the site's own {@code cur_owner_id}, which is allocated, serialized every save,
 * and written by nothing anywhere in the binary. Ours has no such field to be tempted by, so what
 * this guards is the other end: that the mint neither accepts an owner nor reads one off the site.
 *
 * <p><b>The failure is silent in both directions and permanent in one.</b> An owner passed in by a
 * caller reads correctly at the call site and is a scalar the moment anything caches it; an event
 * minted above the links names a builder and no owner, and nothing re-derives a logged event. So the
 * assertions are a derivation (the same site, two link lists, two owners), a refusal (the mint above
 * the links), and a signature scan — the third because the first two stay green on a mint that takes
 * an owner and happens to be handed the right one.
 */
class TheCreatedSiteEventDerivesItsOwnerTest {
	/** Year 1, and the event takes its date from the site rather than from a parameter. */
	private static final int FOUNDED_IN = 1;

	private static final Path MINT = Path.of("src/main/java/com/dwarfcraft/sim/site/CreatedSite.java");

	private static final CivId BUILDER = CivId.of(Fixtures.SEED, 0);

	/** The site's government: what the founding's first link makes the owner (§59.9). */
	private static final GovernmentId GOVERNMENT = GovernmentId.of(Fixtures.SITE, 0);

	/** Whoever takes the site later. A second government, because conquest mints a fresh one. */
	private static final GovernmentId CONQUEROR = GovernmentId.of(Fixtures.SITE, 1);

	private static final EventId RECORDED = EventId.of(Fixtures.WHERE.id(Fixtures.SEED), 0);

	/**
	 * The year-1 transaction, in order: the site, the three link calls, then the event. The payload
	 * is DF's field order, and the middle entry is the one under test — the civilization built the
	 * site and does not own it.
	 */
	@Test
	void theOwnerIsWhatTheLinksSayAndTheBuilderIsWhatTheSiteSays() {
		SiteLinks links = founded();
		Event created = CreatedSite.of(RECORDED, hall(Optional.of(BUILDER)), links);

		assertEquals(EventTypes.CREATED_SITE, created.type());
		assertEquals(List.of(BUILDER, GOVERNMENT, Fixtures.SITE), created.related(),
				"the created-site event does not record builder, holder and site");
		assertEquals(links.holders(Fixtures.SITE), holders(created),
				"the event's owner is not the one the link list answers");
	}

	/**
	 * The derivation itself: one site record, two link lists, two owners. The {@link Site} is the
	 * same object on both sides, so nothing the event says about who holds it can have come from it.
	 *
	 * <p>The second list is a conquest — the first government's residence cleared, a fresh one's
	 * stamped — which is the case DF's dead scalar would have had to be rewritten for and ours has
	 * nothing to rewrite for.
	 */
	@Test
	void theSameSiteUnderTwoLinkListsRecordsTwoOwners() {
		Site hall = hall(Optional.of(BUILDER));

		SiteLinks atFounding = founded();

		SiteLinks afterConquest = founded();
		afterConquest.clear(GOVERNMENT, Fixtures.SITE, SiteLinkFlag.RESIDENCE);
		afterConquest.stamp(CONQUEROR, Fixtures.SITE, SiteLinkType.ALL, SiteLinkFlag.RESIDENCE);

		assertEquals(List.of((EntityId) GOVERNMENT), holders(CreatedSite.of(RECORDED, hall, atFounding)));
		assertEquals(List.of((EntityId) CONQUEROR), holders(CreatedSite.of(RECORDED, hall, afterConquest)),
				"the owner did not move when the links did, so it is being read off the site");

		assertNotEquals(CreatedSite.of(RECORDED, hall, atFounding),
				CreatedSite.of(RECORDED, hall, afterConquest));
	}

	/**
	 * And the record the two were minted from is untouched by either. The event stores the answer;
	 * the site stores provenance, and a conquest is not a correction of who built the place.
	 */
	@Test
	void nothingTheMintDoesRewritesTheSitesProvenance() {
		Site hall = hall(Optional.of(BUILDER));

		SiteLinks afterConquest = founded();
		afterConquest.clear(GOVERNMENT, Fixtures.SITE, SiteLinkFlag.RESIDENCE);
		afterConquest.stamp(CONQUEROR, Fixtures.SITE, SiteLinkType.ALL, SiteLinkFlag.RESIDENCE);

		CreatedSite.of(RECORDED, hall, afterConquest);

		assertEquals(Optional.of(BUILDER), hall.maker(),
				"the site's maker moved with its owner, which is the one thing provenance is not");
	}

	/**
	 * The ordering refusal. A site with a maker and no holder is the transaction run backwards — the
	 * event minted above the links — and it is refused rather than logged, because a logged event is
	 * never re-derived.
	 */
	@Test
	void theEventCannotBeMintedAboveTheLinks() {
		Site hall = hall(Optional.of(BUILDER));

		assertThrows(IllegalArgumentException.class,
				() -> CreatedSite.of(RECORDED, hall, new SiteLinks()),
				"a founding recorded before its links produced an event with a builder and no owner");

		// And the same call, one step later in the block, is the ordinary case.
		assertEquals(List.of((EntityId) GOVERNMENT), holders(CreatedSite.of(RECORDED, hall, founded())));
	}

	/**
	 * A site with no maker records no builder and needs no holder: prehistoric caves and monuments
	 * are seven of DF's creators, and both absences are states rather than errors. The refusal above
	 * is about a builder without an owner, not about an owner being absent.
	 */
	@Test
	void aSiteNobodyBuiltIsRecordedWithNeither() {
		Event created = CreatedSite.of(RECORDED, hall(Optional.empty()), new SiteLinks());

		assertEquals(List.of(Fixtures.SITE), created.related(),
				"an unmade site's creation named somebody");
	}

	/** A civilization that holds what it built is one entity in the payload, not two. */
	@Test
	void aBuilderThatHoldsItsOwnSiteIsListedOnce() {
		SiteLinks links = new SiteLinks();
		links.stamp(BUILDER, Fixtures.SITE, SiteLinkType.ALL, SiteLinkFlag.RESIDENCE);

		assertEquals(List.of(BUILDER, Fixtures.SITE),
				CreatedSite.of(RECORDED, hall(Optional.of(BUILDER)), links).related());
	}

	/** The event dates itself from the site it is about, so the two cannot disagree about the year. */
	@Test
	void theYearIsTheSitesOwn() {
		assertEquals(FOUNDED_IN, CreatedSite.of(RECORDED, hall(Optional.of(BUILDER)), founded()).year());
	}

	/**
	 * The signature scan, and it is the assertion the behavioural ones cannot make: <b>no door here
	 * accepts an entity</b>, so an owner cannot be handed in even correctly. Written as presence and
	 * absence together — the mint must be seen to ask the link list — because "takes no owner" is
	 * green on a class that answers nothing.
	 */
	@Test
	void theMintTakesNoOwnerAndAsksTheLinkList() {
		for (Method door : CreatedSite.class.getDeclaredMethods()) {
			for (Parameter parameter : door.getParameters()) {
				assertFalse(EntityId.class.isAssignableFrom(parameter.getType()),
						"CreatedSite." + door.getName() + " takes a " + parameter.getType()
								+ ". Who holds a site is derived from its links at the mint; a "
								+ "parameter for it is a caller holding the scalar DF declared, "
								+ "wired to nothing, and persists in every save (D12)");
			}
		}

		String code = SourceScan.code(read(MINT));

		assertTrue(code.contains("links.holders("),
				"the mint does not evaluate the ownership predicate, so there is nothing for the "
						+ "absence above to be the alternative to");
		assertTrue(code.contains("site.maker()"), "the mint does not record who built the site");
	}

	/** The year-1 link sequence, ending where the event is minted: government, land, seat. */
	private static SiteLinks founded() {
		SiteLinks links = new SiteLinks();

		links.stamp(GOVERNMENT, Fixtures.SITE, SiteLinkType.ALL, SiteLinkFlag.RESIDENCE);
		links.stamp(BUILDER, Fixtures.SITE, SiteLinkType.ALL, SiteLinkFlag.LAND_FOR_HOLDING,
				SiteLinkFlag.CENTRAL_HOLDING_LAND);
		links.stamp(BUILDER, Fixtures.SITE, SiteLinkType.ALL, SiteLinkFlag.CAPITAL);

		return links;
	}

	/**
	 * A hall built directly rather than through the allocator: what is under test is the payload, and
	 * routing through the mint would drag a lexicon and a grammar into a test about three fields.
	 */
	private static Site hall(Optional<CivId> maker) {
		return new Site(Fixtures.SITE, SiteTypes.MOUNTAIN_HALL,
				new Name(Fixtures.id("dwarf"), NameTypes.SITE,
						List.of(new Name.Part(Fixtures.id("iron"), Fixtures.id("noun")))),
				Fixtures.WHERE, maker, FOUNDED_IN, new Site.Depth(1, 1), Site.Farming.NONE);
	}

	/** The entities in the payload that are not the site or its builder: what the links answered. */
	private static List<EntityId> holders(Event created) {
		List<EntityId> named = new ArrayList<>();

		for (SimId related : created.related()) {
			if (related instanceof EntityId entity && !entity.equals(BUILDER)) {
				named.add(entity);
			}
		}

		return List.copyOf(named);
	}

	private static String read(Path source) {
		try {
			return Files.readString(source);
		} catch (IOException failure) {
			throw new UncheckedIOException("cannot read " + source.toAbsolutePath(), failure);
		}
	}
}
