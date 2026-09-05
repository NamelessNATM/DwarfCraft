package com.dwarfcraft.sim.artifact;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.harness.SourceScan;
import com.dwarfcraft.sim.id.ArtifactId;
import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.RegionId;
import com.dwarfcraft.sim.id.SiteId;
import com.dwarfcraft.sim.id.WorkId;
import com.dwarfcraft.sim.office.Seat;
import com.dwarfcraft.sim.work.CopyEvent;
import com.dwarfcraft.sim.work.WorkCarrier;
import com.dwarfcraft.sim.work.WrittenContent;

import org.junit.jupiter.api.Test;

import java.lang.reflect.RecordComponent;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * §2.4's location rule as a build failure: <b>an object holds where it is, and nothing holds where it
 * has been.</b>
 *
 * <p>{@link ArtifactRecord#where} is one mutable slot, overwritten whole on every transition, and the
 * trail is {@link Displacement} rows folded at ask time by {@link ArtifactLedger#historyOf}. A
 * previous-holder or origin-site field beside the slot would be the second answer that idiom exists
 * to prevent — and it has no symptom, which is why it is asserted here. It would serialize, round
 * trip and read back perfectly; it would be wrong only in that every later writer of the slot would
 * have to remember to clear it, and the first one that forgot would leave a book claiming to be in
 * two places with nothing to report the disagreement. Same family as {@code CopyIsNotAMintTest}: one
 * log, folded at ask time, with no stored second answer to disagree with it.
 *
 * <p><b>{@code composedAt} is not what this forbids.</b> Where a work was written is authorship
 * metadata — page one displays it and §2.6 weighs proximity by it — and it stays true forever
 * whatever happens to the object. What must not exist is a record of where the <em>object</em> has
 * been, which is recoverable from the events or from nowhere. The vocabulary below is chosen so that
 * a site on the <em>work</em> passes and a site naming a place a <em>copy has been</em> does not, and
 * {@link #theScanFiresOnTheFieldItExistsToCatch} is what keeps that a fact about the rule rather than
 * a claim in this comment.
 */
class ProvenanceIsAQueryTest {
	private static final long SEED = 0x0C0B_1E50_0000_000DL;
	private static final RegionId REGION = RegionId.of(SEED, 5, -1);

	private static final SiteId MONASTERY = SiteId.of(REGION, 0);
	private static final SiteId FAR_HOLD = SiteId.of(REGION, 1);
	private static final WorkId PSALTER = WorkId.of(REGION, 0);
	private static final ArtifactId ORIGINAL = ArtifactId.of(REGION, 0);
	private static final FigureId SCRIBE = FigureId.of(REGION, 700);

	/**
	 * A name for a place a thing has been, in the shapes one would actually be written in.
	 *
	 * <p>Matched by shape rather than by a list of spellings, for the reason {@code
	 * AuthorshipIsNotCappedTest} scans for shapes: {@code priorHolder} and {@code lastKnownSite} are
	 * the same field as {@code originSite} under names a search for that one would miss. A past-tense
	 * qualifier in front of a place noun — with room for a word between them, which is where {@code
	 * known} goes — or a place noun in front of a word for a sequence of them. {@code composedAt} is
	 * neither, and neither is the slot.
	 */
	private static final Pattern PLACE_IT_HAS_BEEN = Pattern.compile(
			"\\b[a-z_]*(previous|prior|former|last|earlier|origin|originally|cameFrom|came_from"
					+ "|departed)_?[a-z]{0,10}_?"
					+ "(site|sites|place|places|location|locations|where|whereabouts|holder|holders"
					+ "|owner|keeper|shelf)\\b"
					+ "|\\b(site|place|location|whereabouts|holder|owner)_?(history|trail|chain)\\b",
			Pattern.CASE_INSENSITIVE);

	/** What a work's record and a copy event may say about places, beyond a name of one. */
	private static final Set<String> AUTHORSHIP_SITES = Set.of("composedat", "site");

	/**
	 * <b>The records that carry an object hold exactly what they hold.</b> Stated as whole component
	 * lists rather than as absences, because the defect arrives as an addition and an addition is what
	 * a list refuses: there is no field left over on any of these for a place the object used to be.
	 *
	 * <p>{@link Whereabouts} is enumerated with them. The slot's own states are where a second site
	 * would be cheapest to add — an {@code AtSite(site, cameFrom)} would look like ordinary bookkeeping
	 * and would ride into every save the slot is written into.
	 */
	@Test
	void theRecordsThatCarryAnObjectHoldWhereItIsAndNothingElse() {
		// claims and census are blocks the record owns, and neither is a place it has been. A claim
		// is who wants the thing; the census is one frozen snapshot of what the world last wrote
		// down, which is a belief about where it is now and not a step in a trail — it is written
		// once and never appended to, so no fold over it could produce a history (Artifacts §6.1).
		assertEquals(
			List.of("id", "item", "title", "creation", "where", "claims", "census", "destroyed"),
			componentNames(ArtifactRecord.class),
			"the locatable record grew or lost a field; where a thing has been is a fold over the "
					+ "displacement log and never a field beside the slot (§2.4)");

		// The creation event is a place the object was, and it is the one exception this guard
		// allows: it is where the thing began rather than a step in a trail, it is written once by
		// the mint and by nothing after, and no fold over one field could produce a history. It is
		// enumerated here so that a second date or a second place added to it fails (AR4).
		assertEquals(List.of("by", "at", "year"), componentNames(Creation.class),
			"the creation event grew a field; one hand, one place, one year — a previous holder or "
					+ "an acquired-at on this record would be the location history the slot gave up "
					+ "storing, arriving through the one field allowed to name where a thing was");

		// The destruction event is the other end of the same allowance, and it is the narrower use of
		// it: one place, where the object was when it ended, written once by the destroy path and by
		// nothing after. Two events each naming a place is not a trail — nothing folds over a pair of
		// fields, and neither of them is rewritten — but a third place on this record would be, which
		// is why it is enumerated here rather than trusted to stay two fields (AR10).
		assertEquals(List.of("by", "at", "year"), componentNames(Destruction.class),
			"the destruction event grew a field; one hand, one place, one year — anywhere the object "
					+ "had been before it ended is the trail the slot gave up storing (§5.3, §7.4)");

		assertEquals(List.of("civilizations", "families", "figures"), componentNames(Claimants.class),
			"the claimant block changed shape; it is three lists of bare ids and nothing else, and a "
					+ "fourth field is either a claim type that belongs on the claimant or a pointer "
					+ "a region can invalidate (Artifacts §3.2)");

		assertEquals(List.of("site", "year"), componentNames(Census.class),
			"the belief snapshot grew a field; it is one place and one date, and a second place on it "
					+ "would be the start of the location history this guard forbids (Artifacts §6.1)");

		assertEquals(List.of("excerpts"), componentNames(WorkCarrier.class));
		assertEquals(List.of("work", "volume", "damage"), componentNames(WorkCarrier.Excerpt.class),
			"the physical object gained a field; an item says which works it holds and nothing about "
					+ "where it has been (§2.1)");

		assertEquals(List.of("site", "placement"), componentNames(Whereabouts.AtSite.class),
			"the site placement grew a field; the site and how the object came to be lying at it are "
					+ "the whole of it, and a previous site or a found-in beside them would be the "
					+ "trail the slot gave up storing (§5.2)");
		assertEquals(List.of("holder"), componentNames(Whereabouts.Carried.class));
		assertEquals(List.of(), componentNames(Whereabouts.Nowhere.class),
			"being lost gained a field; the tag is the whole state, and a place a lost thing was last "
					+ "seen is a claim in the belief ledger (§2.6)");

		assertEquals(3, Whereabouts.Kind.values().length,
			"a fourth location state exists and is not enumerated here; every state of the slot has to "
					+ "arrive at this scan rather than beside it");

		assertEquals(List.of("artifact", "from", "to", "year"), componentNames(Displacement.class),
			"the event row changed shape; both ends and a date are what make the log foldable into a "
					+ "trail, and anything more is a column the object should not be answering from");
	}

	/**
	 * <b>And nothing persisted about a work names a place it has been.</b> The scan runs over the
	 * records a location could plausibly be smuggled onto — the work, the copy event, the object — and
	 * the only place names that survive it are authorship: where a work was composed, and where a copy
	 * was made. Both are facts about an act that happened, not a location index.
	 */
	@Test
	void nothingPersistedNamesAPlaceAWorkHasBeen() {
		for (Class<?> type : List.of(WrittenContent.class, CopyEvent.class, ArtifactRecord.class,
				WorkCarrier.Excerpt.class)) {
			assertEquals(List.of(), placesRemembered(type),
				type.getSimpleName() + " remembers where something has been (§2.4); provenance is a "
						+ "query over the displacement log or it does not exist");
		}

		// The allowance is real and is being exercised: if the composing site were renamed or dropped,
		// this scan would be passing over a record that no longer has the field it is careful about.
		assertTrue(componentNames(WrittenContent.class).contains("composedAt"),
			"a work stopped recording where it was written; that is authorship metadata (§2.6 weighs "
					+ "proximity by it) and is not the location history this guard forbids");
	}

	/**
	 * <b>Nor does anything anywhere else, and exactly one file is allowed to look as though it does.</b>
	 * The records above are where such a field belongs, so a whole-tree scan is what catches it
	 * arriving somewhere it does not: an index of origins in a ledger's data class, or a departure
	 * site cached on a pass, is the same stored second answer one level down.
	 *
	 * <p><b>{@link Seat#lastHolder()} is the allowance, and it is a second sense of the word rather
	 * than a second answer.</b> The pattern reads {@code holder} as "who was carrying the object",
	 * because a previous carrier is where a thing has been under another name. A seat's last holder is
	 * a person who sat in an office (succession.md §60.1) — the field the heir search starts from, on
	 * a record that names no place at all and cannot: nothing in it is a site.
	 *
	 * <p><b>So the allowance is a list of named files, and reading the field puts a file on it.</b>
	 * {@link com.dwarfcraft.sim.office.SuccessionPass} was on it while the drain resolved its
	 * departing holder out of the seat, and V6.1 took it off: the departing holder is the queue
	 * entry's ({@link com.dwarfcraft.sim.office.Departure}), and the field is carried for parity with
	 * no reader (succession.md §1.7, §6). So the list is back to the record that declares it, which is
	 * the narrowest this allowance goes. A new name here is a claim that a file reads <em>who sat in
	 * an office</em> rather than where a thing has been, and the review is the diff that adds it.
	 *
	 * <p>The list is named files rather than a loosened pattern, and what keeps it narrow is
	 * {@link #theOfficeSeatsLastHolderIsAPersonAndNotAPlace}: the exemption is pinned to the field's
	 * shape and type, so it covers what it was granted for however many files read it, and a
	 * {@link com.dwarfcraft.sim.id.SiteId} arriving under the same name fails on every one of them.
	 * Renaming the field past the grep was the available alternative and is the move this project
	 * treats as the opposite of compliance: the guard is guarding a concept, so a design that
	 * legitimately uses the word rewrites the guard and says so.
	 *
	 * <p>Comments and string literals are stripped first ({@link SourceScan}), so the prose in {@link
	 * Whereabouts} and {@link Displacement} explaining that there is no origin field does not read as
	 * one.
	 */
	@Test
	void noFieldAnywhereInTheBuildRemembersWhereAThingWas() {
		assertEquals(Set.of("Seat.java"),
			SourceScan.filesMatching(PLACE_IT_HAS_BEEN),
			"something stores a place an object has been (§2.4); the slot holds the current location "
					+ "and the trail is ArtifactLedger.historyOf folded over the displacement log — a "
					+ "field beside the slot is a second answer every later writer has to remember to "
					+ "clear");
	}

	/**
	 * <b>The allowance above, exercised.</b> A file-level exemption is only as narrow as what it is
	 * checked against: without this, any location field added to the seat record would ride in under a
	 * permission granted for a different one, and dropping {@code lastHolder} entirely would leave the
	 * exemption standing over nothing.
	 */
	@Test
	void theOfficeSeatsLastHolderIsAPersonAndNotAPlace() {
		assertEquals(List.of("entity", "office", "index", "lastHolder", "active"),
				componentNames(Seat.Vacant.class),
			"the vacant seat changed shape; the file is exempted from the scan above by name, so "
					+ "every field on either state has to arrive at these lists rather than beside "
					+ "them");
		assertEquals(List.of("entity", "office", "index", "holder", "active"),
				componentNames(Seat.Held.class),
			"the held seat changed shape; the same exemption covers it, and it is the state a place "
					+ "an office-holder came from would be cheapest to add to");
		assertEquals(List.of(Seat.Vacant.class, Seat.Held.class),
				List.of(Seat.class.getPermittedSubclasses()),
			"a seat state exists that neither list above enumerates");

		assertEquals("java.util.Optional<com.dwarfcraft.sim.id.FigureId>",
				Stream.of(Seat.Vacant.class.getRecordComponents())
						.filter(component -> component.getName().equals("lastHolder"))
						.map(component -> component.getGenericType().getTypeName())
						.findFirst().orElseThrow(),
			"the seat's last holder stopped being a figure; the exemption is for who sat in an office, "
					+ "and a site here would be the location history the scan exists to catch");
	}

	/**
	 * <b>The guard fires on the field it exists to catch.</b> Both halves are checked against a record
	 * that is not shipped and a snippet that is not compiled, because a scan that matched nothing would
	 * pass identically on a tree that had the defect and on one that did not.
	 */
	@Test
	void theScanFiresOnTheFieldItExistsToCatch() {
		assertEquals(List.of("originSite", "previousLocation"), placesRemembered(Tampered.class),
			"the component rule stopped recognising a location history; it is the half that catches a "
					+ "field added to a record this test does not enumerate");

		assertTrue(PLACE_IT_HAS_BEEN.matcher(SourceScan.code("private final SiteId originSite;")).find());
		assertTrue(PLACE_IT_HAS_BEEN.matcher(SourceScan.code("Map<ArtifactId, SiteId> lastKnownSite;")).find());
		assertTrue(PLACE_IT_HAS_BEEN.matcher(SourceScan.code("List<Whereabouts> locationHistory;")).find());

		assertFalse(PLACE_IT_HAS_BEEN.matcher(SourceScan.code("SiteId composedAt;")).find(),
			"the scan reads authorship metadata as a location history; where a work was written stays "
					+ "true forever and is displayed on page one");
		assertFalse(PLACE_IT_HAS_BEEN.matcher(SourceScan.code("// there is no originSite here")).find(),
			"the scan fires on prose arguing against the field, which is how a rationale stops getting "
					+ "written down");
	}

	/**
	 * <b>And the answer it refuses to store is askable.</b> The point of the absence is that the trail
	 * exists elsewhere: an object that has moved twice remembers only where it is, and the ledger
	 * answers where it has been by folding the rows.
	 */
	@Test
	void whereAThingHasBeenIsAnsweredByTheLog() {
		ArtifactLedgerData data = new ArtifactLedgerData();
		ArtifactLedger ledger = new ArtifactLedger(data);

		data.put(ArtifactRecord.unclaimed(ORIGINAL,
				WorkCarrier.of(PSALTER, WorkCarrier.Excerpt.FIRST_VOLUME),
				Optional.empty(), Creation.byFigure(SCRIBE, MONASTERY, 60),
				Whereabouts.kept(MONASTERY)));

		ledger.displace(new Displacement(ORIGINAL, Whereabouts.kept(MONASTERY),
				Whereabouts.carriedBy(SCRIBE), 61));
		ledger.displace(new Displacement(ORIGINAL, Whereabouts.carriedBy(SCRIBE),
				Whereabouts.kept(FAR_HOLD), 64));

		assertEquals(Whereabouts.kept(FAR_HOLD), ledger.resolve(ORIGINAL).orElseThrow().where(),
			"the slot did not follow the moves");

		assertEquals(List.of(Whereabouts.kept(MONASTERY), Whereabouts.carriedBy(SCRIBE),
				Whereabouts.kept(FAR_HOLD)), trail(ledger.historyOf(ORIGINAL)),
			"the log does not reconstruct where the object has been; it is the only thing that can, "
					+ "because the object itself was never allowed to remember (§2.4)");
	}

	/** Every place the object has been, oldest first, out of the rows and out of nothing else. */
	private static List<Whereabouts> trail(List<Displacement> moves) {
		return Stream.concat(Stream.of(moves.getFirst().from()), moves.stream().map(Displacement::to))
				.toList();
	}

	/**
	 * Not shipped, and the reason this file can claim its rule works: the two fields §2.4 forbids, on a
	 * record nothing loads. Deleting it would leave both halves of the guard unfalsifiable.
	 */
	private record Tampered(WorkId work, SiteId originSite, SiteId previousLocation) {
	}

	/** The components of {@code type} that name a place the object has been. */
	private static List<String> placesRemembered(Class<?> type) {
		return Stream.of(type.getRecordComponents())
				.map(RecordComponent::getName)
				.filter(name -> !AUTHORSHIP_SITES.contains(name.toLowerCase(Locale.ROOT)))
				.filter(name -> PLACE_IT_HAS_BEEN.matcher(name).find())
				.toList();
	}

	private static List<String> componentNames(Class<?> type) {
		return Stream.of(type.getRecordComponents()).map(RecordComponent::getName).toList();
	}
}
