package com.dwarfcraft.sim.history;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.harness.TestRaces;
import com.dwarfcraft.sim.id.CivId;
import com.dwarfcraft.sim.name.Name;
import com.dwarfcraft.sim.region.RegionPos;

import net.minecraft.resources.Identifier;

import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * §S3.6.2: dead is a one-way latch, and the latch is on the writer.
 *
 * <h2>Why this class exists at all</h2>
 *
 * <p>Before it, nothing refused a resurrection. {@link Span#ending} refuses a <em>second close</em>
 * and {@code DissolutionStage} skips a civilization that already carries a fall date, but neither is
 * the latch: {@link WorldHistory#with(Civilization)} replaced by id, so a record with an open span
 * written over a closed one put a fallen civilization back on the year's list, and nothing
 * downstream would have said so — {@code ValidateStage} asks whether a civ on the list stood in the
 * year, and a reign or tenure inside a <em>widened</em> span is still contained by it.
 *
 * <p>It was unreachable rather than impossible. The one writer of an open span is
 * {@link CivFounder}, and {@link CivFounding#found} takes its first ordinal from the count of
 * records already held, so a re-run mints fresh ids. <b>That is an argument about today's call
 * graph and not a property of the record</b> — the same shape as §S3.6.1's half-written founding —
 * and it costs one comparison to stop being one. This is that comparison, asserted.
 *
 * <h2>Six set sites, zero clear ones — the parity claim, made assertable</h2>
 *
 * <p>DF sets its dead flag in six places and clears it in none. The counterpart here is one set
 * site ({@code DissolutionStage.dissolve}, through {@link Civilization#fallen}) and zero clear ones,
 * and {@link #theRecordOffersNoWayBack()} is what keeps the second half true as the record grows:
 * a mutator added later that hands back a standing civilization fails here rather than in a world.
 */
class DeadIsAOneWayLatchTest {
	private static final long SEED = 0x1A7C_4EDD_0DEA_D1CEL;

	private static final CivId MOUNTAINHOME = CivId.of(SEED, 0);
	private static final int FOUNDED = 20;
	private static final int FALL = 120;

	private static final Name NAME = new Name(id("dwarvish"), id("person"),
			List.of(new Name.Part(id("iron"), id("noun"))));

	private static final Civilization STANDING = Civilization.founded(MOUNTAINHOME,
			TestRaces.MOUNTAIN, TestRaces.DWARF, NAME, new RegionPos(0, 0), FOUNDED);

	private static final WorldHistory FALLEN = WorldHistory.EMPTY.with(STANDING)
			.with(STANDING.fallen(FALL));

	/** The set site: an open span gains its end, which is the whole of what a fall changes. */
	@Test
	void aStandingCivilizationMayGainTheYearItFell() {
		assertTrue(FALLEN.stoodIn(MOUNTAINHOME, 100));
		assertFalse(FALLEN.stoodIn(MOUNTAINHOME, FALL));
		assertEquals(1, FALLEN.civilizations().size(),
			"the fall replaced the record rather than adding a second one under the same id");
	}

	/**
	 * The clear site that does not exist, and the reason this class was written: a record with an
	 * open span, over a record that has already fallen.
	 */
	@Test
	void aFallenCivilizationCannotBeWrittenBackToStanding() {
		IllegalStateException refused =
				assertThrows(IllegalStateException.class, () -> FALLEN.with(STANDING),
					"a civilization that fell in " + FALL + " was written back to standing; dead is "
							+ "a one-way latch with zero clear sites (§S3.6.2)");

		assertTrue(refused.getMessage().contains("one-way latch"), refused.getMessage());
		assertTrue(FALLEN.civilization(MOUNTAINHOME).orElseThrow().span().endedBy(FALL),
			"the refusal left the history it was refused on changed");
	}

	/**
	 * Not a reopening, but the same defect: two accounts of when the world ended, with nothing later
	 * able to say which is right. This is the arm {@link Span#ending} cannot reach, because a caller
	 * that builds the record directly never calls it.
	 */
	@Test
	void aFallenCivilizationCannotFallAgainInADifferentYear() {
		assertThrows(IllegalStateException.class, () -> FALLEN.with(STANDING.fallen(FALL + 40)),
			"one civilization was given two fall years");

		assertThrows(IllegalStateException.class,
			() -> FALLEN.with(Civilization.founded(MOUNTAINHOME, TestRaces.MOUNTAIN,
					TestRaces.DWARF, NAME, new RegionPos(0, 0), FOUNDED + 1).fallen(FALL)),
			"one civilization was given two founding years");
	}

	/**
	 * And the revision that has to stay legal: {@link CivFounding#commit} is idempotent, so an
	 * interrupted founding restarts by committing the same civilizations over the top of themselves.
	 * A latch that refused that would turn a resumed world creation into a crash.
	 */
	@Test
	void theSameRecordWrittenTwiceIsOneRecord() {
		WorldHistory recommitted = WorldHistory.EMPTY.with(STANDING).with(STANDING);
		assertEquals(List.of(STANDING), recommitted.civilizations());

		assertEquals(FALLEN.civilizations(), FALLEN.with(STANDING.fallen(FALL)).civilizations(),
			"a fall recorded twice with the same year is one fall recorded twice, not two falls");
	}

	/**
	 * The parity claim's second half, kept true by the compiler's own surface rather than by memory:
	 * {@link Civilization#fallen} is the only method on the record that produces another one.
	 *
	 * <p>A {@code standing()} or {@code refounded()} added later would be a clear site, and DF has
	 * none — the flag is set in six places and cleared in zero, which is what lets 62 consumers read
	 * it as a terminal state rather than a current one.
	 */
	@Test
	void theRecordOffersNoWayBack() {
		List<String> producers = new ArrayList<>();

		for (Method method : Civilization.class.getDeclaredMethods()) {
			if (!Modifier.isPublic(method.getModifiers()) || method.isSynthetic()) {
				continue;
			}

			if (Civilization.class.equals(method.getReturnType())) {
				producers.add(method.getName());
			}
		}

		assertEquals(Set.of("founded", "fallen"), Set.copyOf(producers),
			"the ways to produce a civilization record changed; §S3.6.2's parity claim is one set "
					+ "site and zero clear ones, so a new producer is a fact this test states "
					+ "rather than absorbs");
	}

	private static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath("dwarfcraft", path);
	}
}
