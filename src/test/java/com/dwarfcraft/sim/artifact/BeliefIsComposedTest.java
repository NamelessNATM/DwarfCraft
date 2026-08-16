package com.dwarfcraft.sim.artifact;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.claim.Claim;
import com.dwarfcraft.sim.claim.ClaimLedger;
import com.dwarfcraft.sim.claim.ClaimLedgerData;
import com.dwarfcraft.sim.claim.HolderId;
import com.dwarfcraft.sim.id.ArtifactId;
import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.RegionId;
import com.dwarfcraft.sim.id.SiteId;
import com.dwarfcraft.sim.id.WorkId;
import com.dwarfcraft.sim.title.TitleTuple;
import com.dwarfcraft.sim.work.WorkCarrier;

import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;

import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.util.Optional;

/**
 * Artifacts §6.2: <b>where does this knower think it is</b> — the census seeded, a knower's pool
 * laid over it, and the answer assembled at the moment somebody asks.
 *
 * <p>The system is the distance between where a thing is and where it is thought to be, so the
 * things worth asserting here are the ones that would close that distance without anybody noticing.
 * Two knowers over one snapshot must be able to disagree, or the pools do nothing. A retraction must
 * be able to land on <em>unknown</em> rather than on the snapshot, or the world can never learn an
 * object is gone (§7.3). And nobody may end up staler than the snapshot (§6.3), which is the one
 * that has no symptom when it breaks: a knower quietly answering with a rumour the world has already
 * moved past reads exactly like a knower who is simply behind.
 *
 * <p><b>Every pool here is filled by this test.</b> Nothing in the build produces a rumour yet
 * (§6.6), so a floor guard over empty pools would assert that the fixture happens to be empty and
 * would go on passing when the floor was gone.
 */
class BeliefIsComposedTest {
	private static final long SEED = 0x0BE1_1EF0_0000_0009L;
	private static final RegionId REGION = RegionId.of(SEED, 2, -3);

	private static final SiteId HAMLET = SiteId.of(REGION, 0);
	private static final SiteId ABBEY = SiteId.of(REGION, 1);
	private static final SiteId RUIN = SiteId.of(REGION, 2);

	private static final ArtifactId CROWN = ArtifactId.of(REGION, 0);
	private static final ArtifactId UNCENSUSED = ArtifactId.of(REGION, 1);
	private static final FigureId SMITH = FigureId.of(REGION, 100);

	/** Two people who will end up believing different things about one object. */
	private static final HolderId SCHOLAR = HolderId.of(FigureId.of(REGION, 200));
	private static final HolderId HERMIT = HolderId.of(FigureId.of(REGION, 201));

	/** The year the world wrote down where the crown was. Every date below is read against it. */
	private static final int CENSUS_YEAR = 100;

	private final ArtifactLedgerData records = new ArtifactLedgerData();
	private final ClaimLedgerData pools = new ClaimLedgerData();
	private final ArtifactLedger ledger = new ArtifactLedger(records);
	private final ClaimLedger beliefs = new ClaimLedger(pools);

	/**
	 * <b>Done criterion.</b> One snapshot, two pools, two answers. The scholar heard where it went;
	 * the hermit heard nothing and answers with what the world wrote down — and neither answer is a
	 * record anywhere.
	 */
	@Test
	void twoKnowersOverOneCensusGiveDifferentAnswers() {
		censusedCrown();

		beliefs.hear(new Claim<>(LastSeen.of(CROWN), ABBEY, 140, SCHOLAR));

		assertEquals(new LastSeen(ABBEY, 140), answer(SCHOLAR));
		assertEquals(new LastSeen(HAMLET, CENSUS_YEAR), answer(HERMIT));
		assertNotEquals(answer(SCHOLAR), answer(HERMIT));
		assertEquals(1, beliefs.size(), "two answers came back and only one statement was filed");
	}

	/**
	 * <b>Done criterion.</b> Wrong to unknown, which pure overwriting cannot reach (§6.4). The
	 * scholar believed the abbey had it, withdraws that, and now says nothing at all — rather than
	 * falling back to a snapshot he knows is older than what he withdrew.
	 */
	@Test
	void aRetractionMovesAnAnswerFromWrongToUnknown() {
		censusedCrown();

		beliefs.hear(new Claim<>(LastSeen.of(CROWN), ABBEY, 140, SCHOLAR));
		assertEquals(new LastSeen(ABBEY, 140), answer(SCHOLAR));

		assertTrue(beliefs.retract(SCHOLAR, LastSeen.of(CROWN), 150));

		assertEquals(Optional.empty(), ledger.lastSeen(CROWN, SCHOLAR, beliefs),
				"a withdrawal newer than the census composed back down to the census");

		// Withdrawing is personal and is not a correction of the record: nobody else moved, and the
		// object itself never did either.
		assertEquals(new LastSeen(HAMLET, CENSUS_YEAR), answer(HERMIT));
		assertEquals(Whereabouts.kept(HAMLET), records.find(CROWN).orElseThrow().where());

		// And hearing something newer than the withdrawal gives him an answer again.
		beliefs.hear(new Claim<>(LastSeen.of(CROWN), RUIN, 160, SCHOLAR));
		assertEquals(new LastSeen(RUIN, 160), answer(SCHOLAR));
	}

	/**
	 * <b>Done criterion.</b> The census is a floor: a claim older than the snapshot never surfaces,
	 * and neither does a withdrawal of one. The knower is not visited and their statement is not
	 * deleted — it is shadowed, and it stands again the moment they hear something the world has not
	 * caught up with.
	 */
	@Test
	void noKnowerCanBeStalerThanTheCensus() {
		censusedCrown();

		beliefs.hear(new Claim<>(LastSeen.of(CROWN), ABBEY, CENSUS_YEAR - 20, SCHOLAR));
		assertEquals(new LastSeen(HAMLET, CENSUS_YEAR), answer(SCHOLAR),
				"a knower answered with a belief staler than the census");
		assertEquals(ABBEY, beliefs.claimsBy(SCHOLAR).getFirst().asserted(),
				"the stale claim was deleted rather than shadowed");

		// Withdrawing something the world already knew better than does not open a hole in the floor.
		assertTrue(beliefs.retract(HERMIT, LastSeen.of(CROWN), CENSUS_YEAR - 5));
		assertEquals(new LastSeen(HAMLET, CENSUS_YEAR), answer(HERMIT));

		// A tie goes to the knower: hearing it the year the world wrote it down is not being overruled.
		beliefs.hear(new Claim<>(LastSeen.of(CROWN), RUIN, CENSUS_YEAR, SCHOLAR));
		assertEquals(new LastSeen(RUIN, CENSUS_YEAR), answer(SCHOLAR));

		// What everyone has heard composes the same way, over a withdrawal older than it.
		beliefs.hear(new Claim<>(LastSeen.of(CROWN), ABBEY, 140, HolderId.common()));
		assertEquals(new LastSeen(ABBEY, 140), answer(HERMIT), "the prior did not reach a knower "
				+ "whose own statement was older than it");
	}

	/**
	 * Asking is not writing, on either side. Neither the record's snapshot nor the pools move, however
	 * many times the question is put — and the answer has no codec to be written with.
	 */
	@Test
	void theComposedAnswerIsNeverStored() {
		censusedCrown();
		beliefs.hear(new Claim<>(LastSeen.of(CROWN), ABBEY, 140, SCHOLAR));

		Tag records0 = encodeRecords();
		Tag pools0 = encodePools();

		for (int ask = 0; ask < 50; ask++) {
			ledger.lastSeen(CROWN, SCHOLAR, beliefs);
			ledger.lastSeen(CROWN, HERMIT, beliefs);
			ledger.lastSeen(CROWN, HolderId.common(), beliefs);
		}

		assertEquals(records0, encodeRecords(), "an ask wrote to the artifact ledger");
		assertEquals(pools0, encodePools(), "an ask wrote to the belief pools");

		for (Field field : LastSeen.class.getDeclaredFields()) {
			assertFalse(field.getType().getSimpleName().contains("Codec"),
					"a composed answer grew " + field.getName() + ", which is a way to persist one");
		}
	}

	/**
	 * The date is the date of the event believed in, never the date of learning (§6.5). A scholar who
	 * hears in 300 about a year 140 sighting answers with 140, the same as somebody who was there.
	 */
	@Test
	void theDateIsTheDateOfTheEventBelievedIn() {
		censusedCrown();

		beliefs.hear(new Claim<>(LastSeen.of(CROWN), ABBEY, 140, SCHOLAR), 300);

		assertEquals(new LastSeen(ABBEY, 140), answer(SCHOLAR));
		assertFalse(encodePools().toString().contains("300"), "the year of learning was persisted");
	}

	/**
	 * An object the census never entered has no floor, and that is why it is an absent entry rather
	 * than an entry saying nowhere (§6.1): absence composes. A knower with a rumour answers with it,
	 * and one without says nothing — which a stamped nowhere would have turned into an argument.
	 */
	@Test
	void anObjectWithNoCensusComposesFromThePoolAlone() {
		records.put(ArtifactRecord.unclaimed(UNCENSUSED,
				WorkCarrier.of(WorkId.of(REGION, 1), WorkCarrier.Excerpt.FIRST_VOLUME),
				Optional.<TitleTuple>empty(), Creation.byFigure(SMITH, HAMLET, 90),
				Whereabouts.carriedBy(SMITH)));

		assertEquals(Optional.empty(), ledger.lastSeen(UNCENSUSED, SCHOLAR, beliefs));

		beliefs.hear(new Claim<>(LastSeen.of(UNCENSUSED), ABBEY, 140, SCHOLAR));

		assertEquals(Optional.of(new LastSeen(ABBEY, 140)),
				ledger.lastSeen(UNCENSUSED, SCHOLAR, beliefs));
		assertEquals(Optional.empty(), ledger.lastSeen(UNCENSUSED, HERMIT, beliefs));
	}

	/** An object the world has no record of has nothing underneath a belief. Empty, never a throw. */
	@Test
	void anUnrecordedObjectAnswersWithSilence() {
		beliefs.hear(new Claim<>(LastSeen.of(CROWN), ABBEY, 140, SCHOLAR));
		assertEquals(Optional.empty(), ledger.lastSeen(CROWN, SCHOLAR, beliefs));
	}

	/** A crown kept at the hamlet, and the world's one opinion about it, taken the ordinary way. */
	private void censusedCrown() {
		records.put(ArtifactRecord.unclaimed(CROWN,
				WorkCarrier.of(WorkId.of(REGION, 0), WorkCarrier.Excerpt.FIRST_VOLUME),
				Optional.<TitleTuple>empty(), Creation.byFigure(SMITH, HAMLET, CENSUS_YEAR),
				Whereabouts.kept(HAMLET)));

		CensusPass.take(ledger);

		assertEquals(Optional.of(new Census(HAMLET, CENSUS_YEAR)),
				records.find(CROWN).orElseThrow().census(), "the fixture's floor is not where the "
						+ "tests below think it is");
	}

	private LastSeen answer(HolderId knower) {
		return ledger.lastSeen(CROWN, knower, beliefs).orElseThrow(
				() -> new AssertionError(knower + " says nothing about where the crown is"));
	}

	private Tag encodeRecords() {
		return ArtifactLedgerData.CODEC.encodeStart(NbtOps.INSTANCE, records).getOrThrow();
	}

	private Tag encodePools() {
		return ClaimLedgerData.CODEC.encodeStart(NbtOps.INSTANCE, pools).getOrThrow();
	}
}
