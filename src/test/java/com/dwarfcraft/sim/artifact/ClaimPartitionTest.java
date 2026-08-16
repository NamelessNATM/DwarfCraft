package com.dwarfcraft.sim.artifact;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.harness.SourceScan;
import com.dwarfcraft.sim.id.ArtifactId;
import com.dwarfcraft.sim.id.CivId;
import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.RegionId;
import com.dwarfcraft.sim.id.SiteId;
import com.dwarfcraft.sim.id.WorkId;
import com.dwarfcraft.sim.region.RegionPos;
import com.dwarfcraft.sim.title.TitleTuple;
import com.dwarfcraft.sim.work.WorkCarrier;

import net.minecraft.nbt.NbtOps;
import net.minecraft.resources.Identifier;

import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Supplier;
import java.util.regex.Pattern;

/**
 * Artifacts §4.1: <b>a claim is exactly one of four types, and each is held by exactly one kind of
 * claimant.</b>
 *
 * <p>The partition is asked of the producers rather than restated here. A test listing the four
 * names and counting to four would pass unchanged the day a fifth arrived through a factory nobody
 * added to the list, and would say nothing about whether the world could actually file one — so what
 * is checked is what {@link ClaimKind} permits, what its factories build, what its tags write, and
 * what the two doors on {@link ArtifactLedger} will accept. Those four answers have to be the same
 * answer.
 *
 * <p>Two of the four are deliberately unreachable — heirloom until races land (§4.4) and holy relic
 * until §9.2 — and unreachability is asserted rather than assumed, because "no producer yet" and
 * "somebody quietly added one" look identical from a count.
 */
class ClaimPartitionTest {
	private static final long WORLD_SEED = 0x0FED_CBA9_8765_4321L;
	private static final RegionId REGION = new RegionPos(1, -2).id(WORLD_SEED);

	private static final ArtifactId CROWN = ArtifactId.of(REGION, 0);
	private static final SiteId HOLD = SiteId.of(REGION, 0);
	private static final CivId MOUNTAINHOMES = CivId.of(WORLD_SEED, 0);
	private static final FigureId SMITH = FigureId.of(REGION, 11);

	private static final Identifier THRONE = Identifier.fromNamespaceAndPath("dwarfcraft", "monarch");

	/** Every type there is, built the only way anything builds one. */
	private static final List<ClaimKind> PRODUCED = List.of(
			ClaimKind.symbol(THRONE),
			ClaimKind.heirloom(),
			ClaimKind.treasure(),
			ClaimKind.holyRelic());

	/**
	 * <b>The four, agreed on by the sealed hierarchy, the factories and the tags.</b> A case with no
	 * factory could never be built; a factory outside the permitted set would not compile; a case
	 * with no tag would encode as whatever its neighbour did, and a spare tag would decode into a
	 * case that already means something else.
	 */
	@Test
	void thereAreFourTypesAndTheProducersAgreeOnThem() {
		Set<Class<?>> permitted = Set.of(ClaimKind.class.getPermittedSubclasses());
		Set<Class<?>> built = new LinkedHashSet<>();
		Set<ClaimKind.Tag> tagged = new LinkedHashSet<>();

		for (ClaimKind kind : PRODUCED) {
			assertTrue(built.add(kind.getClass()), kind + " is a second instance of a type already built");
			assertTrue(tagged.add(kind.tag()), kind + " shares a tag with another type");
		}

		assertEquals(permitted, built, "a permitted claim type has no factory, or the other way round");
		assertEquals(Set.of(ClaimKind.Tag.values()), tagged, "a tag names no type, or a type no tag");
	}

	/**
	 * And each writes and reads back as itself. The payload is the reason this is not free: a symbol
	 * carries an office and the other three carry nothing, so a dispatch that lost the office would
	 * still round-trip three of the four.
	 */
	@Test
	void everyTypeSurvivesTheSave() {
		for (ClaimKind kind : PRODUCED) {
			ClaimKind loaded = ClaimKind.CODEC.parse(NbtOps.INSTANCE,
					ClaimKind.CODEC.encodeStart(NbtOps.INSTANCE, kind).getOrThrow()).getOrThrow();

			assertEquals(kind, loaded);
			assertEquals(kind.getClass(), loaded.getClass(), kind + " decoded as another type");
		}
	}

	/**
	 * <b>Each type is held by one kind of claimant, and the three kinds are all spoken for</b>
	 * (Artifacts §4.1). A civilization holds two of the four, which is why the mapping is per type
	 * rather than per claimant.
	 */
	@Test
	void everyTypeIsHeldByOneKindOfClaimant() {
		Set<ClaimantId.Kind> holders = new TreeSet<>();

		for (ClaimKind kind : PRODUCED) {
			holders.add(kind.heldBy());
		}

		assertEquals(Set.of(ClaimantId.Kind.values()), holders,
				"a kind of claimant holds none of the four types, so it can never claim anything");

		assertEquals(ClaimantId.Kind.CIVILIZATION, ClaimKind.symbol(THRONE).heldBy());
		assertEquals(ClaimantId.Kind.CIVILIZATION, ClaimKind.holyRelic().heldBy());
		assertEquals(ClaimantId.Kind.FAMILY, ClaimKind.heirloom().heldBy());
		assertEquals(ClaimantId.Kind.FIGURE, ClaimKind.treasure().heldBy());
	}

	/**
	 * <b>Every claim the world can file is one of the four, and the crossings are refused</b> — asked
	 * of the doors, by offering each of them all four types and keeping whatever comes back.
	 *
	 * <p>This is the half a source scan cannot do. A door that silently coerced a type it could not
	 * hold, or one that grew a third claimant kind, would still name four types in its source and
	 * would still pass every test above.
	 */
	@Test
	void everyClaimTheWorldCanFileIsOneOfTheFour() {
		Set<Class<?>> permitted = Set.of(ClaimKind.class.getPermittedSubclasses());
		Set<Class<?>> filed = new LinkedHashSet<>();

		for (ClaimKind kind : PRODUCED) {
			ArtifactLedger byCiv = ledger();
			ArtifactLedger byFigure = ledger();

			// Arrays.asList, because a refused door answers null and List.of will not hold one.
			for (ArtifactClaim claim : Arrays.asList(
					attempt(() -> byCiv.claim(MOUNTAINHOMES, CROWN, kind, 100), ClaimantId.Kind.CIVILIZATION, kind),
					attempt(() -> byFigure.claim(SMITH, CROWN, kind, 100), ClaimantId.Kind.FIGURE, kind))) {
				if (claim != null) {
					assertTrue(permitted.contains(claim.kind().getClass()),
							claim + " is of a type outside the four (Artifacts §4.1)");
					filed.add(claim.kind().getClass());
				}
			}
		}

		// The doors between them reach three of the four. The fourth is the heirloom, which has no
		// claimant kind to be filed by until families exist (§4.4) — the case below.
		assertEquals(Set.of(ClaimKind.Symbol.class, ClaimKind.Treasure.class, ClaimKind.HolyRelic.class),
				filed, "the types the two doors file are not the ones §4.1's table gives them");
	}

	/**
	 * <b>Heirloom has no writer at all</b> (Artifacts §4.4). There is no family door, because a family
	 * is what the races rework decides and keying one off a "figures have families" flag is precisely
	 * the answer that rework exists to give. Nothing is lost meanwhile: both it and treasure drive
	 * theft plots, and every claim filed today is a treasure.
	 */
	@Test
	void nothingCanFileAnHeirloom() {
		ArtifactLedger ledger = ledger();

		assertThrows(IllegalArgumentException.class,
				() -> ledger.claim(MOUNTAINHOMES, CROWN, ClaimKind.heirloom(), 100));
		assertThrows(IllegalArgumentException.class,
				() -> ledger.claim(SMITH, CROWN, ClaimKind.heirloom(), 100));

		Set<String> writers = SourceScan.filesMatching(Pattern.compile("heirloom\\(\\)|Kind\\.FAMILY"));

		assertEquals(Set.of("ClaimKind.java", "ClaimantId.java"), writers,
				"something outside the type itself builds a family claim; §4.4 is held on races, and "
						+ "the way it closes is a race and caste test, not a call site");
	}

	/**
	 * <b>And nothing sanctifies anything</b> (Artifacts §9.2). The type is expressible so that a
	 * deliberately-absent producer stays distinguishable from a forgotten one, and the condition that
	 * fills it is physical — religious infrastructure standing at a site, which nothing has built yet.
	 */
	@Test
	void nothingCanFileAHolyRelic() {
		Set<String> writers = SourceScan.filesMatching(Pattern.compile("holyRelic\\("));

		assertEquals(Set.of("ClaimKind.java"), writers,
				"something files a holy relic; §9.2's condition is a threshold of worship physically "
						+ "accumulated, and no substitute for it is worth having");
	}

	/**
	 * Offers {@code kind} to a door, and asserts that it was taken exactly when §4.1's table says the
	 * door's kind of claimant may hold it. The answer, or {@code null} where the door refused.
	 */
	private static ArtifactClaim attempt(Supplier<ArtifactClaim> door, ClaimantId.Kind claimant,
			ClaimKind kind) {
		try {
			ArtifactClaim filed = door.get();

			assertEquals(claimant, kind.heldBy(),
					"the " + claimant.getSerializedName() + " door filed " + kind
							+ ", which that kind of claimant cannot hold (Artifacts §4.1)");
			assertEquals(claimant, filed.claimant().kind());
			return filed;
		} catch (IllegalArgumentException wrongClaimant) {
			assertTrue(claimant != kind.heldBy(),
					"the " + claimant.getSerializedName() + " door refused " + kind
							+ ", which is exactly what that kind of claimant holds (Artifacts §4.1)");
			return null;
		}
	}

	/** A ledger holding one minted object for the doors to be offered. */
	private static ArtifactLedger ledger() {
		ArtifactLedgerData data = new ArtifactLedgerData();

		data.put(ArtifactRecord.unclaimed(CROWN,
				WorkCarrier.of(WorkId.of(REGION, 0), WorkCarrier.Excerpt.FIRST_VOLUME),
				Optional.<TitleTuple>empty(), Creation.byFigure(SMITH, HOLD, 100), Whereabouts.kept(HOLD)));
		return new ArtifactLedger(data);
	}
}
