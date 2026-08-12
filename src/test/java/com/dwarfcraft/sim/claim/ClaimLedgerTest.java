package com.dwarfcraft.sim.claim;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.RegionId;
import com.dwarfcraft.sim.id.WorkId;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.Identifier;

import org.junit.jupiter.api.Test;

import java.lang.reflect.RecordComponent;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

class ClaimLedgerTest {
	private static final long SEED = 0x1234_5678_9ABC_DEF0L;
	private static final RegionId REGION = RegionId.of(SEED, 2, -3);

	private static final Identifier OVERWORLD = Identifier.fromNamespaceAndPath("minecraft", "overworld");

	/** The crown the rumours are about, and where it actually is. */
	private static final WorkId CROWN = WorkId.of(REGION, 0);
	private static final Place ACTUALLY_HERE = new Place(OVERWORLD, new BlockPos(1200, 40, -880));
	private static final Place RUMOURED_HERE = new Place(OVERWORLD, new BlockPos(-64, 12, 300));

	private static final FigureId SCHOLAR = FigureId.of(REGION, 0);
	private static final FigureId INNKEEPER = FigureId.of(REGION, 1);

	/** Who the plot is about, who they really are, and who they are taken for. */
	private static final FigureId STRANGER = FigureId.of(REGION, 2);
	private static final FigureId REALLY = FigureId.of(REGION, 3);
	private static final FigureId MISTAKEN_FOR = FigureId.of(REGION, 4);

	private static final WorkId CHRONICLE = WorkId.of(REGION, 1);

	/**
	 * <b>The done criterion.</b> A rumoured location and a mistaken identity, side by side in one
	 * ledger, through one record type — and neither one introduces a type, a table or a field the
	 * other does not also use (§S12.3).
	 *
	 * <p>The two are the same call with a different aspect. That is the whole claim of §S12: the
	 * only thing "where is the crown" and "who is that stranger" disagree about is the type of the
	 * answer, which the aspect carries.
	 */
	@Test
	void rumouredLocationAndMistakenIdentityAreTheSameRecord() {
		ClaimLedger ledger = new ClaimLedger(new ClaimLedgerData());

		ClaimSubject<Place> whereIsTheCrown = ClaimTypes.LOCATION.about(CROWN);
		ClaimSubject<FigureId> whoIsTheStranger = ClaimTypes.IDENTITY.about(STRANGER);

		// A scholar who read an old book, and an innkeeper who saw it last week.
		ledger.hear(new Claim<>(whereIsTheCrown, RUMOURED_HERE, 302, HolderId.of(SCHOLAR)));
		ledger.hear(new Claim<>(whereIsTheCrown, ACTUALLY_HERE, 344, HolderId.of(INNKEEPER)));

		// A chronicle that names the stranger wrongly, and a figure who knows better.
		ledger.hear(new Claim<>(whoIsTheStranger, MISTAKEN_FOR, 340, HolderId.of(CHRONICLE)));
		ledger.hear(new Claim<>(whoIsTheStranger, REALLY, 344, HolderId.of(INNKEEPER)));

		assertEquals(4, ledger.size(), "four beliefs, one ledger");

		// Each holder keeps their own answer, and the wrong ones stay wrong.
		assertEquals(RUMOURED_HERE, believed(ledger, HolderId.of(SCHOLAR), whereIsTheCrown));
		assertEquals(ACTUALLY_HERE, believed(ledger, HolderId.of(INNKEEPER), whereIsTheCrown));
		assertEquals(MISTAKEN_FOR, believed(ledger, HolderId.of(CHRONICLE), whoIsTheStranger));
		assertEquals(REALLY, believed(ledger, HolderId.of(INNKEEPER), whoIsTheStranger));

		// What a player-facing screen would ask, for either subject: several answers, no verdict.
		assertEquals(2, ledger.claimsAbout(CROWN).size());
		assertEquals(2, ledger.claimsAbout(STRANGER).size());

		// And what an NPC can tell you spans both aspects without either being special.
		List<Claim<?>> fromTheInnkeeper = ledger.claimsBy(HolderId.of(INNKEEPER));
		assertEquals(2, fromTheInnkeeper.size());
		assertEquals(Set.of(ClaimTypes.LOCATION.id(), ClaimTypes.IDENTITY.id()),
				fromTheInnkeeper.stream().map(claim -> claim.aspect().id()).collect(Collectors.toSet()));
	}

	/**
	 * The other half of the criterion, and the part a future change could quietly break: nothing
	 * anywhere records whether a claim is correct (§S12.2). A truth field, a confidence, a verified
	 * flag or a {@code trueLocation()} on the ledger would each turn adjudication from the mechanic
	 * into a UI element, and each would be the first half of the per-system truth/belief pair the
	 * primitive exists to prevent.
	 */
	@Test
	void nothingRecordsWhetherAClaimIsTrue() {
		assertEquals(List.of("subject", "asserted", "asOf", "holder"),
				Arrays.stream(Claim.class.getRecordComponents()).map(RecordComponent::getName).toList(),
				"Claim carries a component §S12.1 does not name");

		for (var method : ClaimLedger.class.getDeclaredMethods()) {
			String name = method.getName().toLowerCase(Locale.ROOT);

			assertFalse(name.contains("truth") || name.contains("true") || name.contains("correct")
							|| name.contains("verify") || name.contains("actual")
							|| name.contains("accurate"),
					"ClaimLedger." + method.getName() + " adjudicates; adjudication is the player's");
		}
	}

	/**
	 * §S12.4. The crown moves, and the scholar goes on believing what they believed: there is no
	 * reconciliation pass, and reading a belief a hundred times does not improve it. Only being told
	 * changes anything.
	 */
	@Test
	void aBeliefNobodyCorrectsStaysWrongForever() {
		ClaimLedger ledger = new ClaimLedger(new ClaimLedgerData());
		ClaimSubject<Place> whereIsTheCrown = ClaimTypes.LOCATION.about(CROWN);

		ledger.hear(new Claim<>(whereIsTheCrown, RUMOURED_HERE, 302, HolderId.of(SCHOLAR)));

		for (int year = 303; year < 400; year++) {
			assertEquals(RUMOURED_HERE, believed(ledger, HolderId.of(SCHOLAR), whereIsTheCrown));
		}

		// Being told, and only being told, updates it.
		ledger.hear(new Claim<>(whereIsTheCrown, ACTUALLY_HERE, 399, HolderId.of(SCHOLAR)));
		assertEquals(ACTUALLY_HERE, believed(ledger, HolderId.of(SCHOLAR), whereIsTheCrown));
	}

	/** Hearing older news does not un-learn newer news. Recency, which is not truth. */
	@Test
	void staleGossipDoesNotOverwriteWhatWasLearnedLater() {
		ClaimLedger ledger = new ClaimLedger(new ClaimLedgerData());
		ClaimSubject<Place> whereIsTheCrown = ClaimTypes.LOCATION.about(CROWN);

		ledger.hear(new Claim<>(whereIsTheCrown, ACTUALLY_HERE, 344, HolderId.of(SCHOLAR)));
		Claim<Place> afterOldNews = ledger
				.hear(new Claim<>(whereIsTheCrown, RUMOURED_HERE, 300, HolderId.of(SCHOLAR)))
				.orElseThrow();

		assertEquals(ACTUALLY_HERE, afterOldNews.asserted());
		assertEquals(344, afterOldNews.asOf());
		assertEquals(1, ledger.size(), "a superseded belief was kept as a second record");
	}

	/** A player is a holder like any other, and is not a simulation record. */
	@Test
	void aPlayerHoldsClaimsThroughTheSameLedger() {
		ClaimLedger ledger = new ClaimLedger(new ClaimLedgerData());
		HolderId player = HolderId.player(UUID.fromString("00000000-0000-4000-8000-00000000abcd"));

		ledger.hear(new Claim<>(ClaimTypes.LOCATION.about(CROWN), RUMOURED_HERE, 344, player));

		assertEquals(1, ledger.claimsBy(player).size());
		assertEquals(HolderId.Kind.PLAYER, ledger.claimsBy(player).getFirst().holder().kind());
	}

	/** Two aspects, two asserted types, one file. */
	@Test
	void aLedgerOfMixedAspectsRoundTrips() {
		ClaimLedgerData data = new ClaimLedgerData();
		ClaimLedger ledger = new ClaimLedger(data);

		ledger.hear(new Claim<>(ClaimTypes.LOCATION.about(CROWN), RUMOURED_HERE, 302, HolderId.of(SCHOLAR)));
		ledger.hear(new Claim<>(ClaimTypes.IDENTITY.about(STRANGER), MISTAKEN_FOR, 340, HolderId.of(CHRONICLE)));

		ClaimLedgerData reloaded = roundTrip(data);

		assertEquals(data.size(), reloaded.size());
		assertEquals(data.entries(), reloaded.entries());
		assertEquals(encode(data), encode(reloaded), "an unchanged ledger re-encoded differently");

		ClaimLedger after = new ClaimLedger(reloaded);
		assertEquals(RUMOURED_HERE, believed(after, HolderId.of(SCHOLAR), ClaimTypes.LOCATION.about(CROWN)));
		assertEquals(MISTAKEN_FOR, believed(after, HolderId.of(CHRONICLE), ClaimTypes.IDENTITY.about(STRANGER)));
	}

	/**
	 * An aspect this build does not know is a value it cannot type. Refusing the decode is the point
	 * — the alternative is reading a location where an identity was written.
	 */
	@Test
	void aClaimOfAnUnknownAspectIsRefused() {
		Tag encoded = encode(withOneClaim());
		String rewritten = encoded.toString().replace(ClaimTypes.LOCATION.id().toString(),
				"dwarfcraft:not_an_aspect");

		assertNotEquals(encoded.toString(), rewritten, "the aspect is not written to the file");
		assertTrue(ClaimTypes.CODEC.parse(NbtOps.INSTANCE,
						NbtOps.INSTANCE.createString("dwarfcraft:not_an_aspect")).error().isPresent(),
				"an unknown aspect decoded to something");
	}

	/** One holder cannot hold two beliefs about one question; a file saying so is refused. */
	@Test
	void twoBeliefsUnderOneKeyAreRefused() {
		Claim<Place> claim = new Claim<>(ClaimTypes.LOCATION.about(CROWN), RUMOURED_HERE, 302,
				HolderId.of(SCHOLAR));
		Tag entry = ClaimCodecs.CLAIM.encodeStart(NbtOps.INSTANCE, claim).getOrThrow();
		Tag file = NbtOps.INSTANCE.mapBuilder()
				.add("dataVersion", NbtOps.INSTANCE.createInt(ClaimLedgerData.DATA_VERSION))
				.add("claims", NbtOps.INSTANCE.createList(List.of(entry, entry).stream()))
				.build(NbtOps.INSTANCE.empty())
				.getOrThrow();

		assertTrue(ClaimLedgerData.CODEC.parse(NbtOps.INSTANCE, file).error().isPresent());
	}

	/** Every declared aspect is storable by the one ledger; none of them needs its own. */
	@Test
	void everyAspectGoesThroughTheOneLedger() {
		assertEquals(5, ClaimTypes.all().size());

		for (Identifier id : ClaimTypes.all().keySet()) {
			assertTrue(ClaimTypes.CODEC.parse(NbtOps.INSTANCE, NbtOps.INSTANCE.createString(id.toString()))
					.result().isPresent(), id + " is declared but not resolvable");
		}
	}

	private static ClaimLedgerData withOneClaim() {
		ClaimLedgerData data = new ClaimLedgerData();
		new ClaimLedger(data).hear(new Claim<>(ClaimTypes.LOCATION.about(CROWN), RUMOURED_HERE, 302,
				HolderId.of(SCHOLAR)));
		return data;
	}

	private static <T> T believed(ClaimLedger ledger, HolderId holder, ClaimSubject<T> subject) {
		Optional<Claim<T>> belief = ledger.belief(holder, subject);
		return belief.map(Claim::asserted).orElseThrow(
				() -> new AssertionError(holder + " believes nothing about " + subject));
	}

	private static ClaimLedgerData roundTrip(ClaimLedgerData data) {
		return ClaimLedgerData.CODEC.parse(NbtOps.INSTANCE, encode(data)).getOrThrow();
	}

	private static Tag encode(ClaimLedgerData data) {
		return ClaimLedgerData.CODEC.encodeStart(NbtOps.INSTANCE, data).getOrThrow();
	}
}
