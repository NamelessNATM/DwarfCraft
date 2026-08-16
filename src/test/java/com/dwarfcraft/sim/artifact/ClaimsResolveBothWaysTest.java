package com.dwarfcraft.sim.artifact;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.history.Span;
import com.dwarfcraft.sim.id.ArtifactId;
import com.dwarfcraft.sim.id.CivId;
import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.RegionId;
import com.dwarfcraft.sim.id.SiteId;
import com.dwarfcraft.sim.id.WorkId;
import com.dwarfcraft.sim.region.RegionPos;
import com.dwarfcraft.sim.save.SaveFormat;
import com.dwarfcraft.sim.title.TitleTuple;
import com.dwarfcraft.sim.work.WorkCarrier;

import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.Identifier;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;

/**
 * AR5: <b>a claim is held on the claimant and mirrored back onto the record as a bare id</b>
 * (Artifacts §3.2, §4), and it resolves from either end.
 *
 * <p>What that buys is the property the whole system rests on: a region can drop and rebuild its
 * claimant side without a record meaning anything different, because the record never held anything
 * but ids. So the two directions are asserted separately and against each other — the outward walk
 * goes through the mirror and nothing else, and the claimant's own side is what keeps the type and
 * the dates.
 */
class ClaimsResolveBothWaysTest {
	private static final long WORLD_SEED = 0x0FED_CBA9_8765_4321L;
	private static final RegionId REGION = new RegionPos(1, -2).id(WORLD_SEED);

	private static final ArtifactId CROWN = ArtifactId.of(REGION, 0);
	private static final ArtifactId AXE = ArtifactId.of(REGION, 1);
	private static final SiteId HOLD = SiteId.of(REGION, 0);
	private static final CivId MOUNTAINHOMES = CivId.of(WORLD_SEED, 0);
	private static final FigureId SMITH = FigureId.of(REGION, 11);
	private static final FigureId THIEF = FigureId.of(REGION, 12);

	private static final Identifier THRONE = Identifier.fromNamespaceAndPath("dwarfcraft", "monarch");

	/**
	 * <b>The walk in both directions.</b> Two claimants of different kinds want the same crown; the
	 * record names both as bare ids in the list their kind belongs in, and each id resolves back to a
	 * claim that says why.
	 */
	@Test
	void aClaimResolvesFromEitherEnd() {
		ArtifactLedgerData data = ledgerHolding(CROWN);
		ArtifactLedger ledger = new ArtifactLedger(data);

		ledger.claim(MOUNTAINHOMES, CROWN, ClaimKind.symbol(THRONE), 100);
		ledger.claim(THIEF, CROWN, ClaimKind.treasure(), 112);

		// Outward: the record holds ids, and the type is read off the claimant they resolve to.
		Claimants mirror = ledger.resolve(CROWN).orElseThrow().claims();

		assertEquals(List.of(MOUNTAINHOMES), mirror.civilizations());
		assertEquals(List.of(THIEF), mirror.figures());
		assertEquals(List.of(), mirror.families(), "a family claim was filed; none has a writer (§4.4)");

		assertEquals(List.of(ClaimKind.symbol(THRONE), ClaimKind.treasure()),
				ledger.claimsOn(CROWN).stream().map(ArtifactClaim::kind).toList());

		// Inward: the claimant's own side, which is where the type and the dates live.
		assertEquals(List.of(new ArtifactClaim(ClaimantId.of(MOUNTAINHOMES), CROWN,
						ClaimKind.symbol(THRONE), Span.opened(100))),
				ledger.claimsBy(MOUNTAINHOMES));
		assertEquals(List.of(new ArtifactClaim(ClaimantId.of(THIEF), CROWN,
						ClaimKind.treasure(), Span.opened(112))),
				ledger.claimsBy(THIEF));
	}

	/**
	 * <b>The outward walk goes through the mirror, and only through it.</b> A claim whose id is not on
	 * the record is invisible from the object's side — which is what makes the mirror load-bearing
	 * rather than a convenience, and what a second object-to-claimant index here would quietly break.
	 *
	 * <p>The state is built by hand because no writer produces it: {@link ArtifactLedger#claim} writes
	 * both halves. It is the shape a crash between the two would leave, and the point is that it reads
	 * as an object nobody wants rather than as a claimant who cannot be resolved (Artifacts §3.2).
	 */
	@Test
	void anUnmirroredClaimIsInvisibleFromTheObject() {
		ArtifactLedgerData data = ledgerHolding(CROWN);
		ArtifactLedger ledger = new ArtifactLedger(data);

		data.put(ArtifactClaim.filed(ClaimantId.of(THIEF), CROWN, ClaimKind.treasure(), 112));

		assertEquals(List.of(), ledger.claimsOn(CROWN));
		assertEquals(1, ledger.claimsBy(THIEF).size(), "the claimant's own side lost the claim");
	}

	/**
	 * <b>Re-claiming un-renounces</b> (AR5). Giving a thing up dates the claim and drops the id from
	 * the mirror; wanting it again reopens the same claim, from the year it was first filed, and puts
	 * the id back.
	 *
	 * <p>One claim throughout, never two. A second row would make "how long has the mountainhomes
	 * wanted this" a fold over a log whose length grows with how often anybody changed their mind.
	 */
	@Test
	void reClaimingUnRenounces() {
		ArtifactLedgerData data = ledgerHolding(CROWN);
		ArtifactLedger ledger = new ArtifactLedger(data);

		ledger.claim(MOUNTAINHOMES, CROWN, ClaimKind.symbol(THRONE), 100);

		assertTrue(ledger.renounce(MOUNTAINHOMES, CROWN, 140));
		assertEquals(List.of(), ledger.resolve(CROWN).orElseThrow().claims().civilizations(),
				"a renounced claim is still mirrored; the mirror is who wants the thing now");
		assertEquals(List.of(), ledger.claimsOn(CROWN));

		// And the claimant keeps the whole of it: the years it was held are still readable.
		ArtifactClaim given = ledger.claimsBy(MOUNTAINHOMES).getFirst();

		assertFalse(given.isHeld());
		assertEquals(new Span(100, OptionalInt.of(140)), given.span());
		assertTrue(given.heldIn(139));
		assertFalse(given.heldIn(140), "the year of the renunciation is a year the claim was held");

		ArtifactClaim again = ledger.claim(MOUNTAINHOMES, CROWN, ClaimKind.symbol(THRONE), 180);

		assertTrue(again.isHeld());
		assertEquals(Span.opened(100), again.span(),
				"re-claiming restamped the year; the earlier fact is the true one");
		assertEquals(List.of(MOUNTAINHOMES), ledger.resolve(CROWN).orElseThrow().claims().civilizations());
		assertEquals(List.of(again), ledger.claimsBy(MOUNTAINHOMES), "re-claiming filed a second claim");
	}

	/** Renouncing what was never claimed, or what is already given up, is no write and says so. */
	@Test
	void thereIsNothingToRenounceTwice() {
		ArtifactLedgerData data = ledgerHolding(CROWN);
		ArtifactLedger ledger = new ArtifactLedger(data);

		assertFalse(ledger.renounce(THIEF, CROWN, 140), "renouncing an unclaimed object reported a change");

		ledger.claim(THIEF, CROWN, ClaimKind.treasure(), 112);

		assertTrue(ledger.renounce(THIEF, CROWN, 140));
		assertFalse(ledger.renounce(THIEF, CROWN, 150), "a claim was given up twice");
		assertEquals(new Span(112, OptionalInt.of(140)), ledger.claimsBy(THIEF).getFirst().span(),
				"the second renunciation moved the date");
	}

	/** Filing the identical claim twice is one claim, so a founding pass run twice installs one. */
	@Test
	void claimingTwiceIsClaimingOnce() {
		ArtifactLedgerData data = ledgerHolding(CROWN);
		ArtifactLedger ledger = new ArtifactLedger(data);

		ledger.claim(THIEF, CROWN, ClaimKind.treasure(), 112);
		ledger.claim(THIEF, CROWN, ClaimKind.treasure(), 130);

		assertEquals(List.of(ArtifactClaim.filed(ClaimantId.of(THIEF), CROWN, ClaimKind.treasure(), 112)),
				ledger.claimsBy(THIEF));
		assertEquals(1, ledger.resolve(CROWN).orElseThrow().claims().size());
	}

	/** A claim names an object the world has minted. Wanting something unrecorded is not a state. */
	@Test
	void aClaimNamesAnObjectThatExists() {
		ArtifactLedger ledger = new ArtifactLedger(ledgerHolding(CROWN));

		assertThrows(IllegalArgumentException.class,
				() -> ledger.claim(MOUNTAINHOMES, AXE, ClaimKind.symbol(THRONE), 100));
	}

	/**
	 * <b>Both halves survive the save, and they still agree on the far side.</b> A claimant side that
	 * came back without its record's mirror — or the reverse — is the drift the two-sided write exists
	 * to prevent, and it would only ever show up on a reload.
	 */
	@Test
	void bothSidesOfAClaimSurviveTheSave() {
		ArtifactLedgerData data = ledgerHolding(CROWN);
		ArtifactLedger ledger = new ArtifactLedger(data);

		ledger.claim(MOUNTAINHOMES, CROWN, ClaimKind.symbol(THRONE), 100);
		ledger.claim(THIEF, CROWN, ClaimKind.treasure(), 112);
		ledger.renounce(THIEF, CROWN, 140);

		ArtifactLedger reloaded = new ArtifactLedger(
				ArtifactLedgerData.CODEC.parse(NbtOps.INSTANCE, encode(data)).getOrThrow());

		assertEquals(List.of(MOUNTAINHOMES), reloaded.resolve(CROWN).orElseThrow().claims().civilizations());
		assertEquals(ledger.claimsOn(CROWN), reloaded.claimsOn(CROWN));
		assertEquals(ledger.claimsBy(MOUNTAINHOMES), reloaded.claimsBy(MOUNTAINHOMES));

		// The renounced one too: it is a dated fact about a civilization's past, not a dropped row.
		assertEquals(ledger.claimsBy(THIEF), reloaded.claimsBy(THIEF));
		assertEquals(new Span(112, OptionalInt.of(140)), reloaded.claimsBy(THIEF).getFirst().span());
	}

	/**
	 * A save written before the claimant side existed still reads, and comes back with no claims. That
	 * is the honest reading rather than a gap: a v6 world had no writer to file one with, and its
	 * records' mirrors are empty for the same reason.
	 */
	@Test
	void aVersionSixSaveLoadsWithNoClaims() {
		ArtifactLedgerData data = ledgerHolding(CROWN);
		Tag entry = ArtifactRecord.CODEC
				.encodeStart(NbtOps.INSTANCE, data.entries().getFirst()).getOrThrow();

		Tag file = NbtOps.INSTANCE.mapBuilder()
				.add(SaveFormat.VERSION_KEY, NbtOps.INSTANCE.createInt(6))
				.add("artifacts", NbtOps.INSTANCE.createList(List.of(entry).stream()))
				.build(NbtOps.INSTANCE.empty())
				.getOrThrow();

		ArtifactLedgerData loaded = ArtifactLedgerData.CODEC.parse(NbtOps.INSTANCE, file).getOrThrow();

		assertEquals(0, loaded.claimCount());
		assertEquals(List.of(), new ArtifactLedger(loaded).claimsOn(CROWN));
		assertEquals(1, loaded.size(), "the records a v6 file did carry were not read");
	}

	/** And a world where nobody wants anything writes no claims block at all. */
	@Test
	void aWorldWithNoClaimsWritesNoBlock() {
		String written = encode(ledgerHolding(CROWN)).toString();

		assertFalse(written.contains("claims"), "an unclaimed world wrote a claims block: " + written);
	}

	/** A ledger holding one minted object and nothing else. */
	private static ArtifactLedgerData ledgerHolding(ArtifactId id) {
		ArtifactLedgerData data = new ArtifactLedgerData();

		data.put(ArtifactRecord.unclaimed(id,
				WorkCarrier.of(WorkId.of(REGION, 0), WorkCarrier.Excerpt.FIRST_VOLUME),
				Optional.<TitleTuple>empty(), Creation.byFigure(SMITH, HOLD, 100), Whereabouts.kept(HOLD)));
		return data;
	}

	private static Tag encode(ArtifactLedgerData data) {
		return ArtifactLedgerData.CODEC.encodeStart(NbtOps.INSTANCE, data).getOrThrow();
	}
}
