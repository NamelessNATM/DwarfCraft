package com.dwarfcraft.command;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.RegionId;
import com.dwarfcraft.sim.region.RegionPos;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * The two halves of turning typed text back into a figure: reading the id, and finding where it
 * came from.
 *
 * <p>The second half is a search over a hash, so what these pin is that a hit is exact and a miss is
 * a miss — never a nearest match. A reverse lookup that answered approximately would be worse than
 * one that answered nothing, because the wrong region reads as a fact.
 */
class FigureIdsTest {
	private static final long WORLD_SEED = 0x5EEDL;

	@Test
	void aRawUuidParses() {
		UUID uuid = UUID.randomUUID();
		assertEquals(Optional.of(FigureId.fromUuid(uuid)), FigureIds.parse(uuid.toString()));
	}

	/** The form logs and tooltips print, which is the form an admin has to hand. */
	@Test
	void theDisplayFormParses() {
		FigureId id = FigureId.of(RegionId.of(WORLD_SEED, 1, 2), 7);
		assertEquals(Optional.of(id), FigureIds.parse(id.display()));
		assertEquals(Optional.of(id), FigureIds.parse("  " + id.display().toLowerCase() + "  "));
	}

	@Test
	void textThatIsNotAnIdIsAnAbsenceRatherThanAThrow() {
		assertTrue(FigureIds.parse("Urist").isEmpty());
		assertTrue(FigureIds.parse("").isEmpty());
		assertTrue(FigureIds.parse("FIG:").isEmpty());
		assertTrue(FigureIds.parse("SIT:" + UUID.randomUUID()).isEmpty(),
				"a site id parsed as a figure id would resolve against the wrong ledger");
	}

	@Test
	void anIdIsFoundAtTheRegionAndOrdinalItWasDerivedFrom() {
		RegionPos pos = new RegionPos(-3, 5);
		FigureId id = FigureId.of(RegionId.of(WORLD_SEED, pos.x(), pos.z()), 41);

		assertEquals(
				Optional.of(new FigureIds.Origin(pos, 41)),
				FigureIds.locate(id, WORLD_SEED, List.of(new RegionPos(0, 0), pos)));
	}

	/** The whole point of the bound: outside it the answer is "not found", never a nearby ordinal. */
	@Test
	void anIdBeyondTheSearchedOrdinalsIsAMissRatherThanAWrongAnswer() {
		RegionPos pos = new RegionPos(0, 0);
		FigureId id = FigureId.of(RegionId.of(WORLD_SEED, 0, 0), FigureIds.ORDINALS_SEARCHED);

		assertTrue(FigureIds.locate(id, WORLD_SEED, List.of(pos)).isEmpty());
	}

	@Test
	void anIdFromAnUnsearchedRegionIsAMiss() {
		FigureId id = FigureId.of(RegionId.of(WORLD_SEED, 9, 9), 0);
		assertTrue(FigureIds.locate(id, WORLD_SEED, List.of(new RegionPos(0, 0))).isEmpty());
	}

	/** An id nobody derived — the case §S2.3 exists for — searches out cleanly rather than throwing. */
	@Test
	void anIdNoWorldEverMintedIsAMiss() {
		assertTrue(FigureIds.locate(FigureId.fromUuid(UUID.randomUUID()), WORLD_SEED,
				List.of(new RegionPos(0, 0), new RegionPos(1, 1))).isEmpty());
	}

	/** Seeds separate id spaces, so the same coordinates in another world must not answer. */
	@Test
	void theSearchIsSeedSpecific() {
		FigureId id = FigureId.of(RegionId.of(WORLD_SEED, 2, 2), 3);
		assertFalse(FigureIds.locate(id, WORLD_SEED + 1, List.of(new RegionPos(2, 2))).isPresent());
	}

	@Test
	void anEmptyCandidateSetIsAnswerable() {
		assertTrue(FigureIds.locate(FigureId.of(RegionId.of(WORLD_SEED, 0, 0), 0), WORLD_SEED,
				List.of()).isEmpty());
	}
}
