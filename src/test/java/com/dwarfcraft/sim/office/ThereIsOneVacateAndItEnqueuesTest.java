package com.dwarfcraft.sim.office;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.figure.FigureView;
import com.dwarfcraft.sim.harness.SourceScan;
import com.dwarfcraft.sim.id.CivId;
import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.RegionId;
import com.dwarfcraft.sim.id.SeatId;

import net.minecraft.resources.Identifier;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * V2.1's done-criteria (§5): there is one vacate, it writes the seat empty and leaves the departing
 * figure on it, and it pushes the seat onto the entity's queue in the same call.
 *
 * <h2>Why the count is asserted and not just the behaviour</h2>
 *
 * <p>Vacating and enqueuing are one event, and the failure a second call site produces is that
 * somebody gets half of it. A seat written empty and never queued is a vacancy the drain never
 * hears about — it waits for the residue to reach it, silently, a year late or a tier down. A seat
 * queued and never emptied is a drain entry offering an occupied seat, which §3 already made
 * unwritable, so the entry is consumed doing nothing. Neither throws, neither logs, and both look
 * exactly like a year in which nobody qualified — the failure this project keeps having to tell
 * apart from "the pass did not run" (§7.5).
 *
 * <p>Three routes end a tenure here (§5) and five more are held with a trigger, so the call sites
 * are going to arrive over several versions and from several packages. A behavioural test binds the
 * route it was written against; the scan binds the ones nobody has written yet.
 */
class ThereIsOneVacateAndItEnqueuesTest {
	private static final long SEED = 0x5EA7_0021L;

	private static final RegionId REGION = RegionId.of(SEED, 1, 1);

	private static final CivId MOUNTAINHOME = CivId.of(SEED, 0);
	private static final CivId NEIGHBOUR = CivId.of(SEED, 1);

	private static final FigureId KING = FigureId.of(REGION, 0);

	private static final Identifier THRONE = dwarfcraft("throne");
	private static final Identifier CAPTAIN = dwarfcraft("captain");

	private static final List<Identifier> ROSTER = List.of(CAPTAIN, THRONE);

	private static final SeatId THE_THRONE = SeatId.of(MOUNTAINHOME, THRONE, 0);

	private static final int A_FULL_TOWN = 20;
	private static final int YEAR = 40;

	/** Where the one instruction lives. Named, because the scan below is only as good as this. */
	private static final Path POLITY = Path.of("src/main/java/com/dwarfcraft/sim/office/Polity.java");

	/**
	 * The <em>seat's</em> vacate, which takes nothing. {@link Polity#vacate} takes a seat id and its
	 * callers are the routes of §5 — that they exist is the point of the instruction, and V2.2 ships
	 * the first of them. What may have exactly one call site is the half that writes the seat empty
	 * without pushing it.
	 */
	private static final Pattern SEAT_VACATE_CALL = Pattern.compile("\\.\\s*vacate\\s*\\(\\s*\\)");

	/**
	 * <b>The first criterion.</b> The seat is written empty and the figure who left it stays on the
	 * record — which is the whole reason the empty seat is a record (§2.1) and the input the heir arm
	 * switches on (§6).
	 */
	@Test
	void vacatingWritesTheSeatEmptyAndLeavesTheDepartingFigureOnIt() {
		Polity vacated = seated().vacate(THE_THRONE);

		Seat throne = seat(vacated, THE_THRONE);

		assertTrue(throne.isVacant());
		assertEquals(Optional.empty(), throne.current());
		assertEquals(Optional.of(KING), throne.lastHolder());
		assertTrue(throne.wasEverHeld());
		assertTrue(throne.active(), "nothing un-qualifies a seat, and a holder leaving is not a "
				+ "settlement shrinking (§8.1)");
	}

	/** <b>The second criterion.</b> The push is not a second call — it is the same one. */
	@Test
	void theSeatIsEnqueuedAtTheSameMoment() {
		Polity vacated = seated().vacate(THE_THRONE);

		assertEquals(List.of(new Departure(THE_THRONE, KING)), vacated.queue(),
				"the entry names the seat and the figure who left it: the drain's departing holder "
						+ "is the entry's, and Seat#lastHolder is carried for parity (§6)");
		assertTrue(seat(vacated, THE_THRONE).isVacant(),
				"the queue entry and the empty seat are written by one call or the pair can disagree");
	}

	/** And the entry the vacate pushed is the entry the drain walks, through the shipped pass. */
	@Test
	void theEntryTheVacatePushedIsTheOneTheDrainWalks() {
		Offices table = Offices.of(Map.of(THRONE, new Office(THRONE, Office.MOST_SENIOR, 0),
				CAPTAIN, new Office(CAPTAIN, 40, 0)));
		List<SeatId> asked = new ArrayList<>();

		SuccessionPass.of(seated().vacate(THE_THRONE), table, id -> Optional.empty(), new SeatFill() {
			@Override
			public Optional<FigureId> byDeclaredRule(Opening opening,
					Optional<FigureView> departed) {
				asked.add(opening.seat().id());
				return Optional.empty();
			}

			@Override
			public Optional<FigureId> byCascade(Opening opening) {
				return Optional.empty();
			}
		});

		assertEquals(List.of(THE_THRONE), asked, "the drain asks about exactly what the vacate pushed");
	}

	/** Nothing else about the entity moves: one event, one seat, one entry. */
	@Test
	void nothingElseAboutTheEntityChanges() {
		Polity seated = seated();
		Polity vacated = seated.vacate(THE_THRONE);

		assertEquals(seated.id(), vacated.id());
		assertEquals(seated.year(), vacated.year());
		assertEquals(seated.positions(), vacated.positions());
		assertEquals(seated.population(), vacated.population());
		assertEquals(seated.supersededOffices(), vacated.supersededOffices());
		assertEquals(seated.seats().size(), vacated.seats().size(), "nothing deletes a seat");
		assertSame(seat(seated, SeatId.of(MOUNTAINHOME, CAPTAIN, 0)),
				seat(vacated, SeatId.of(MOUNTAINHOME, CAPTAIN, 0)),
				"the other seats are the records they were, not copies");
		assertTrue(seated.queue().isEmpty(), "and the polity it was handed is unchanged");
	}

	/**
	 * A seat this entity has no record of is refused. Nothing deletes a seat, so the id belongs to
	 * another entity — and vacating it here would leave that entity's tenure open with nothing
	 * anywhere saying so.
	 */
	@Test
	void vacatingASeatTheEntityDoesNotHaveIsRefused() {
		assertThrows(IllegalArgumentException.class,
				() -> seated().vacate(SeatId.of(NEIGHBOUR, THRONE, 0)));
	}

	/**
	 * Ending a tenure nobody is serving is refused rather than pushed. The empty seat is retried by
	 * existing (§4.3), so a second push for it is an entry that resolves nothing — and the state it
	 * would be papering over is a route that has lost track of who it was ending.
	 */
	@Test
	void vacatingASeatNobodyIsSittingInIsRefused() {
		Polity vacated = seated().vacate(THE_THRONE);

		assertThrows(IllegalArgumentException.class, () -> vacated.vacate(THE_THRONE));
	}

	/**
	 * <b>The done-criterion, as a scan.</b> One call site in the whole build, and it is the one
	 * inside {@link Polity#vacate}.
	 */
	@Test
	void thereIsExactlyOneVacateCallSiteInTheBuild() {
		assertEquals(Set.of("Polity.java"), SourceScan.filesMatching(SEAT_VACATE_CALL),
				"a second file ends a tenure of its own. Every route goes through Polity.vacate "
						+ "(§5), which writes the seat empty and pushes it in one call; a route that "
						+ "does one of those is a vacancy nothing reports");
		assertEquals(1, calls(SEAT_VACATE_CALL, SourceScan.code(read(POLITY))),
				"the one instruction is written twice in the file that owns it");
	}

	/**
	 * And the reason no other file can have one: the seat's own vacate is not visible outside this
	 * package. The scan says nobody does it; this says nobody could.
	 */
	@Test
	void aSeatCannotBeVacatedFromOutsideThisPackage() throws NoSuchMethodException {
		Method vacate = Seat.Held.class.getDeclaredMethod("vacate");

		assertFalse(Modifier.isPublic(vacate.getModifiers()),
				"Seat.Held.vacate is reachable from any package, so a route can write the seat empty "
						+ "without ever pushing it onto the queue");
	}

	/** The other half: the push is not offered on its own either. */
	@Test
	void aSeatCannotBeEnqueuedWithoutBeingVacated() {
		assertTrue(Arrays.stream(Polity.class.getMethods())
				.noneMatch(method -> method.getName().equals("enqueue")),
				"a bare enqueue is the second half of the pair on its own: an entry naming a seat "
						+ "somebody is still sitting in, consumed by the drain doing nothing (§4.3)");
	}

	/**
	 * The bypass that would not be a call at all — building the vacant state by hand. Only the seat
	 * record itself constructs one, so the two states stay reachable through the two instructions.
	 */
	@Test
	void nothingBuildsAVacantSeatByHand() {
		assertEquals(Set.of("Seat.java"),
				SourceScan.filesMatching(Pattern.compile("new\\s+(Seat\\.)?Vacant\\s*\\(")),
				"a route that constructs the vacant state directly has vacated a seat without "
						+ "calling the vacate, and without pushing it");
	}

	/** An entity with both offices held and nothing queued. */
	private static Polity seated() {
		Seat throne = Seat.materialised(MOUNTAINHOME, THRONE, 0).activated().install(KING);
		Seat captain = Seat.materialised(MOUNTAINHOME, CAPTAIN, 0).activated();

		return new Polity(MOUNTAINHOME, YEAR, ROSTER, List.of(throne, captain), A_FULL_TOWN, Set.of(),
				List.of());
	}

	private static Seat seat(Polity polity, SeatId id) {
		return polity.seats().stream().filter(seat -> seat.id().equals(id)).findFirst().orElseThrow();
	}

	private static int calls(Pattern pattern, String code) {
		Matcher matcher = pattern.matcher(code);
		int found = 0;

		while (matcher.find()) {
			found++;
		}

		return found;
	}

	private static String read(Path file) {
		try {
			return Files.readString(file);
		} catch (IOException failure) {
			throw new UncheckedIOException("cannot read " + file.toAbsolutePath(), failure);
		}
	}

	private static Identifier dwarfcraft(String path) {
		return Identifier.fromNamespaceAndPath("dwarfcraft", path);
	}
}
