package com.dwarfcraft.sim.claim;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.RegionId;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.Identifier;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

/**
 * D3 — location claims as a global prior with per-knower deltas.
 *
 * <p>The three done criteria, one test each at least: the composed answer is never persisted, an
 * unresolved query says nothing at all, and no knower can be staler than the prior. The rest are the
 * mechanics those depend on — withdrawal, and acquisition as a gate that is not stored.
 */
class ClaimCompositionTest {
	private static final long SEED = 0x0FED_CBA9_8765_4321L;
	private static final RegionId REGION = RegionId.of(SEED, -1, 4);

	private static final Identifier OVERWORLD = Identifier.fromNamespaceAndPath("minecraft", "overworld");

	/** Who everyone is talking about: where they are, and who they are. */
	private static final FigureId WANDERER = FigureId.of(REGION, 0);
	private static final FigureId SCHOLAR = FigureId.of(REGION, 1);
	private static final FigureId REALLY = FigureId.of(REGION, 2);

	private static final ClaimSubject<Place> WHERE = ClaimTypes.LOCATION.about(WANDERER);
	private static final ClaimSubject<FigureId> WHO = ClaimTypes.IDENTITY.about(WANDERER);

	private static final Place THE_CAPITAL = new Place(OVERWORLD, new BlockPos(64, 70, 64));
	private static final Place THE_MOUNTAIN = new Place(OVERWORLD, new BlockPos(-2100, 12, 940));
	private static final Place THE_COAST = new Place(OVERWORLD, new BlockPos(3300, 63, -70));

	/**
	 * The shape itself. Everyone has heard one thing; the scholar heard something later and answers
	 * with it; a knower with no delta of their own answers with the prior — and neither answer was
	 * written anywhere, because composition happens at ask time.
	 */
	@Test
	void aKnowerAnswersWithTheirOwnClaimOverThePrior() {
		ClaimLedgerData data = new ClaimLedgerData();
		ClaimLedger ledger = new ClaimLedger(data);

		ledger.hear(new Claim<>(WHERE, THE_CAPITAL, 300, HolderId.common()));
		ledger.hear(new Claim<>(WHERE, THE_MOUNTAIN, 340, HolderId.of(SCHOLAR)));

		assertEquals(THE_MOUNTAIN, answer(ledger, HolderId.of(SCHOLAR)));
		assertEquals(THE_CAPITAL, answer(ledger, HolderId.of(REALLY)), "a knower with no delta of "
				+ "their own answers with what everyone has heard");
		assertEquals(2, ledger.size(), "two statements, and the composed answers are not among them");
	}

	/** <b>Done criterion.</b> Asking is not writing, however many times it is asked. */
	@Test
	void theComposedAnswerIsNeverPersisted() {
		ClaimLedgerData data = new ClaimLedgerData();
		ClaimLedger ledger = new ClaimLedger(data);

		ledger.hear(new Claim<>(WHERE, THE_CAPITAL, 300, HolderId.common()));
		ledger.hear(new Claim<>(WHO, REALLY, 344, HolderId.of(SCHOLAR)));

		Tag before = encode(data);

		for (int i = 0; i < 50; i++) {
			ledger.belief(HolderId.of(SCHOLAR), WHERE);
			ledger.belief(HolderId.of(REALLY), WHERE);
			ledger.view(HolderId.of(SCHOLAR), WANDERER);
		}

		assertEquals(before, encode(data), "a query left something behind in the ledger");
		assertEquals(2, ledger.size());

		// And the composed view is the prior's field plus the knower's own, assembled per call.
		List<Claim<?>> view = ledger.view(HolderId.of(SCHOLAR), WANDERER);
		assertEquals(2, view.size());
		assertTrue(view.stream().anyMatch(claim -> THE_CAPITAL.equals(claim.asserted())));
		assertTrue(view.stream().anyMatch(claim -> REALLY.equals(claim.asserted())));
	}

	/**
	 * <b>Done criterion.</b> Nobody has said anything, so there is no answer — not a default, not the
	 * subject's real position, not an empty {@link Place}.
	 */
	@Test
	void anUnresolvedQuerySaysNothingAtAll() {
		ClaimLedger ledger = new ClaimLedger(new ClaimLedgerData());

		assertEquals(Optional.empty(), ledger.belief(HolderId.of(SCHOLAR), WHERE));
		assertEquals(Optional.empty(), ledger.prior(WHERE));
		assertEquals(List.of(), ledger.view(HolderId.of(SCHOLAR), WANDERER));

		// An aspect nobody has spoken to stays unresolved even when another aspect is answered.
		ledger.hear(new Claim<>(WHO, REALLY, 344, HolderId.common()));
		assertEquals(Optional.empty(), ledger.belief(HolderId.of(SCHOLAR), WHERE));
		assertEquals(1, ledger.view(HolderId.of(SCHOLAR), WANDERER).size());
	}

	/**
	 * <b>Done criterion.</b> A delta older than the prior never surfaces: the prior is a floor, so
	 * common knowledge moving forward drags every knower with it, and none of them has to be visited
	 * to make that true.
	 */
	@Test
	void noKnowerCanBeStalerThanThePrior() {
		ClaimLedger ledger = new ClaimLedger(new ClaimLedgerData());

		ledger.hear(new Claim<>(WHERE, THE_MOUNTAIN, 300, HolderId.of(SCHOLAR)));
		assertEquals(THE_MOUNTAIN, answer(ledger, HolderId.of(SCHOLAR)));

		ledger.hear(new Claim<>(WHERE, THE_CAPITAL, 344, HolderId.common()));
		assertEquals(THE_CAPITAL, answer(ledger, HolderId.of(SCHOLAR)),
				"a knower held an answer staler than the prior");

		// Their own delta is still on the record — shadowed, not deleted — and stands again the
		// moment they hear something the prior has not caught up with.
		assertEquals(THE_MOUNTAIN, ledger.claimsBy(HolderId.of(SCHOLAR)).getFirst().asserted());
		ledger.hear(new Claim<>(WHERE, THE_COAST, 350, HolderId.of(SCHOLAR)));
		assertEquals(THE_COAST, answer(ledger, HolderId.of(SCHOLAR)));

		// A tie goes to the knower: learning it the year the world did is not being overruled.
		ledger.hear(new Claim<>(WHERE, THE_CAPITAL, 350, HolderId.common()));
		assertEquals(THE_COAST, answer(ledger, HolderId.of(SCHOLAR)));
	}

	/** A withdrawal blanks one field, and only that one. The knower then says nothing about it. */
	@Test
	void aRetractionBlanksOneFieldAndLeavesTheRestStanding() {
		ClaimLedger ledger = new ClaimLedger(new ClaimLedgerData());

		ledger.hear(new Claim<>(WHERE, THE_CAPITAL, 300, HolderId.common()));
		ledger.hear(new Claim<>(WHO, REALLY, 300, HolderId.common()));
		ledger.hear(new Claim<>(WHERE, THE_MOUNTAIN, 340, HolderId.of(SCHOLAR)));

		assertTrue(ledger.retract(HolderId.of(SCHOLAR), WHERE, 344));

		assertEquals(Optional.empty(), ledger.belief(HolderId.of(SCHOLAR), WHERE),
				"a withdrawal newer than the prior fell back to the prior");
		assertEquals(REALLY, ledger.belief(HolderId.of(SCHOLAR), WHO).orElseThrow().asserted());
		assertEquals(List.of(REALLY),
				ledger.view(HolderId.of(SCHOLAR), WANDERER).stream().map(Claim::asserted).toList());

		// Everyone else is untouched: withdrawing is personal, not a correction of the record.
		assertEquals(THE_CAPITAL, answer(ledger, HolderId.of(REALLY)));

		// And the prior moving past the withdrawal answers for them again — the floor still holds.
		ledger.hear(new Claim<>(WHERE, THE_COAST, 350, HolderId.common()));
		assertEquals(THE_COAST, answer(ledger, HolderId.of(SCHOLAR)));
	}

	/** The other withdrawal: one statement, every aspect, including aspects heard about later. */
	@Test
	void aSubjectWideRetractionWipesEveryField() {
		ClaimLedger ledger = new ClaimLedger(new ClaimLedgerData());

		ledger.hear(new Claim<>(WHERE, THE_CAPITAL, 300, HolderId.common()));
		ledger.hear(new Claim<>(WHO, REALLY, 300, HolderId.common()));
		ledger.hear(new Claim<>(WHERE, THE_MOUNTAIN, 340, HolderId.of(SCHOLAR)));

		assertTrue(ledger.retractEverything(HolderId.of(SCHOLAR), WANDERER, 344));

		assertEquals(List.of(), ledger.view(HolderId.of(SCHOLAR), WANDERER));
		assertEquals(Optional.empty(), ledger.belief(HolderId.of(SCHOLAR), WHERE));
		assertEquals(Optional.empty(), ledger.belief(HolderId.of(SCHOLAR), WHO));
		assertEquals(1, ledger.retractionsBy(HolderId.of(SCHOLAR)).size(),
				"a subject-wide withdrawal was stored per aspect");

		// One statement rather than a sweep: news of this subject the world only starts carrying
		// afterwards is covered too, as long as it is older than the withdrawal.
		ledger.hear(new Claim<>(WHO, SCHOLAR, 341, HolderId.common()));
		assertEquals(Optional.empty(), ledger.belief(HolderId.of(SCHOLAR), WHO));

		// A different subject is not touched. Withdrawing is about a record, not about everything.
		ledger.hear(new Claim<>(ClaimTypes.LOCATION.about(SCHOLAR), THE_COAST, 341, HolderId.common()));
		assertEquals(THE_COAST, ledger.belief(HolderId.of(SCHOLAR), ClaimTypes.LOCATION.about(SCHOLAR))
				.orElseThrow().asserted(), "the withdrawal reached a different subject");
	}

	/**
	 * Acquisition decides whether a claim is usable yet and is then thrown away. What is stored is
	 * the year of the believed event, so the scholar who hears in 400 about a year 340 sighting holds
	 * the same belief as the traveller who was there.
	 */
	@Test
	void acquisitionGatesTheClaimAndIsNotStored() {
		ClaimLedgerData data = new ClaimLedgerData();
		ClaimLedger ledger = new ClaimLedger(data);

		ledger.hear(new Claim<>(WHERE, THE_MOUNTAIN, 340, HolderId.of(SCHOLAR)), 400);

		Claim<Place> held = ledger.belief(HolderId.of(SCHOLAR), WHERE).orElseThrow();
		assertEquals(340, held.asOf(), "the belief was dated by when it arrived");
		assertFalse(encode(data).toString().contains("400"), "the acquisition year was persisted");

		// News cannot arrive before the thing it is about happens.
		assertThrows(IllegalArgumentException.class,
				() -> ledger.hear(new Claim<>(WHERE, THE_COAST, 350, HolderId.of(SCHOLAR)), 344));
	}

	/** Withdrawals survive a save, and a holder cannot come back holding both. */
	@Test
	void withdrawalsRoundTrip() {
		ClaimLedgerData data = new ClaimLedgerData();
		ClaimLedger ledger = new ClaimLedger(data);

		ledger.hear(new Claim<>(WHERE, THE_CAPITAL, 300, HolderId.common()));
		ledger.retract(HolderId.of(SCHOLAR), WHERE, 344);
		ledger.retractEverything(HolderId.of(REALLY), WANDERER, 350);

		ClaimLedgerData reloaded = ClaimLedgerData.CODEC.parse(NbtOps.INSTANCE, encode(data)).getOrThrow();

		assertEquals(data.entries(), reloaded.entries());
		assertEquals(encode(data), encode(reloaded), "an unchanged ledger re-encoded differently");

		ClaimLedger after = new ClaimLedger(reloaded);
		assertEquals(Optional.empty(), after.belief(HolderId.of(SCHOLAR), WHERE));
		assertEquals(List.of(), after.view(HolderId.of(REALLY), WANDERER));
		assertEquals(THE_CAPITAL, after.prior(WHERE).orElseThrow().asserted());
	}

	/**
	 * A version 1 world loads. Its {@code yearFormed} becomes the event year — the only reading that
	 * was ever written, since v1's only writer dated its claim by the shift inside it — and the next
	 * save is version 2 with the field named for what it holds.
	 */
	@Test
	void aVersionOneFileLoads() {
		Claim<Place> claim = new Claim<>(WHERE, THE_CAPITAL, 302, HolderId.of(SCHOLAR));
		Tag entry = ClaimCodecs.CLAIM_V1.encodeStart(NbtOps.INSTANCE, claim).getOrThrow();
		Tag file = NbtOps.INSTANCE.mapBuilder()
				.add("dataVersion", NbtOps.INSTANCE.createInt(1))
				.add("claims", NbtOps.INSTANCE.createList(List.of(entry).stream()))
				.build(NbtOps.INSTANCE.empty())
				.getOrThrow();

		assertTrue(entry.toString().contains("yearFormed"), "v1 wrote a field it did not write");

		ClaimLedgerData loaded = ClaimLedgerData.CODEC.parse(NbtOps.INSTANCE, file).getOrThrow();
		assertEquals(302, new ClaimLedger(loaded).belief(HolderId.of(SCHOLAR), WHERE)
				.orElseThrow().asOf());

		String rewritten = encode(loaded).toString();
		assertTrue(rewritten.contains("asOf"), "the upgraded save kept the old field name");
		assertFalse(rewritten.contains("yearFormed"), "the upgraded save still writes v1's field");
		assertTrue(rewritten.contains("dataVersion:2"), "the upgraded save was stamped v1: " + rewritten);
	}

	/** The reserved aspect is not claimable, so no aspect shares a key with a subject-wide wipe. */
	@Test
	void theSubjectWideAspectIsNotAClaimableAspect() {
		assertFalse(ClaimTypes.all().containsKey(Retraction.EVERYTHING));
	}

	private static Place answer(ClaimLedger ledger, HolderId holder) {
		return ledger.belief(holder, WHERE).map(Claim::asserted).orElseThrow(
				() -> new AssertionError(holder + " says nothing about " + WHERE));
	}

	private static Tag encode(ClaimLedgerData data) {
		return ClaimLedgerData.CODEC.encodeStart(NbtOps.INSTANCE, data).getOrThrow();
	}
}
