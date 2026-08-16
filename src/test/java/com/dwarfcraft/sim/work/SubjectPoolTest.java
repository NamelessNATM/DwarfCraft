package com.dwarfcraft.sim.work;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.event.Event;
import com.dwarfcraft.sim.event.EventLog;
import com.dwarfcraft.sim.id.EventId;
import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.RegionId;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.Identifier;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

/**
 * §2.4's subject pool: a cache over the event log, not a scan of it (D9).
 *
 * <p>The three criteria are {@link #theStoreRoundTripsAndEncodesStably},
 * {@link #theCursorResumesRatherThanRescanning} and the pair
 * {@link #anEventAppendsWhileThereIsRoom} / {@link #onceFullAnEventTakesOnlyTheSlotItLandsOn}.
 *
 * <p>The log here is synthetic, and has to be: nothing in this build produces events, so a test that
 * waited for a generated world to make one would assert over an empty list forever.
 */
class SubjectPoolTest {
	private static final RegionId REGION = RegionId.of(0xD9L, 3, -1);

	private static final FigureId SCHOLAR = FigureId.of(REGION, 1);
	private static final FigureId A_TRAVELLER = FigureId.of(REGION, 2);

	private static final Identifier BATTLE = Identifier.fromNamespaceAndPath("dwarfcraft", "battle");

	/** What the fixtures all score, so a displacement test says what it is testing. */
	private static final int MIDDLING = 50;

	/** Everything qualifies. What the gate refuses is {@code SubjectChoiceTest}'s subject. */
	private static final Predicate<Event> ANYTHING = event -> true;

	@Test
	void anEventAppendsWhileThereIsRoom() {
		SubjectPool pool = SubjectPool.EMPTY.advance(log(events(0, 5)), ANYTHING);

		assertEquals(5, pool.size());
		assertFalse(pool.isFull());
		assertEquals(List.of(event(0), event(1), event(2), event(3), event(4)), pool.subjects(),
				"appended in the log's order, which is the only order that is the same next load");
		assertEquals(5, pool.cursor());
	}

	/**
	 * The pool never grows and never scans itself: a new event is offered to one entry, the one its
	 * id points at, and takes the slot only by outscoring what is sitting in it.
	 */
	@Test
	void onceFullAnEventTakesOnlyTheSlotItLandsOn() {
		List<Event> history = new ArrayList<>(events(0, SubjectPool.CAPACITY));
		SubjectPool full = SubjectPool.EMPTY.advance(log(history), ANYTHING);

		assertTrue(full.isFull());

		Event major = new Event(landingOn(7), BATTLE, 100, MIDDLING + 1, List.of());
		history.add(major);
		SubjectPool after = full.advance(log(history), ANYTHING);

		assertEquals(SubjectPool.CAPACITY, after.size(), "a full pool stays exactly full");
		assertEquals(major.id(), after.subjects().get(7));
		assertEquals(full.subjects().subList(8, SubjectPool.CAPACITY),
				after.subjects().subList(8, SubjectPool.CAPACITY),
				"nothing outside the slot it landed on moved");
		assertEquals(full.subjects().subList(0, 7), after.subjects().subList(0, 7));
	}

	/** Outscoring is the whole condition. A lesser event lands on its slot and bounces off. */
	@Test
	void aLesserEventDisplacesNothing() {
		List<Event> history = new ArrayList<>(events(0, SubjectPool.CAPACITY));
		SubjectPool full = SubjectPool.EMPTY.advance(log(history), ANYTHING);

		history.add(new Event(landingOn(7), BATTLE, 100, MIDDLING - 1, List.of()));
		history.add(new Event(landingOn(11), BATTLE, 100, MIDDLING, List.of()));

		SubjectPool after = full.advance(log(history), ANYTHING);

		assertEquals(full.subjects(), after.subjects(),
				"a tie keeps the sitting entry; otherwise which of two equal events survived would "
						+ "depend on the order they were logged in");
		assertEquals(SubjectPool.CAPACITY + 2, after.cursor(), "both were read, neither was taken");
	}

	/**
	 * <b>Done criterion.</b> The cursor is what makes this a cache: an author who has read the log
	 * reads only what has happened since, and never sees an event twice.
	 */
	@Test
	void theCursorResumesRatherThanRescanning() {
		List<Event> history = new ArrayList<>(events(0, 5));
		List<EventId> offered = new ArrayList<>();
		Predicate<Event> spy = event -> offered.add(event.id());

		SubjectPool read = SubjectPool.EMPTY.advance(log(history), spy);

		assertEquals(5, offered.size());

		offered.clear();
		assertSame(read, read.advance(log(history), spy),
				"nothing has happened since; the same pool comes back and no file is dirtied");
		assertEquals(List.of(), offered, "the log was re-read");

		history.addAll(events(5, 2));
		SubjectPool caught = read.advance(log(history), spy);

		assertEquals(List.of(event(5), event(6)), offered, "only what happened since");
		assertEquals(7, caught.size());
		assertEquals(7, caught.cursor());
	}

	/**
	 * The cursor is what has been <em>read</em>, not what was kept. An author whose century held
	 * nothing of theirs does not re-read that century the next time they sit down to write.
	 */
	@Test
	void theCursorPassesEventsTheGateRefused() {
		List<Event> history = events(0, 5);
		SubjectPool pool = SubjectPool.EMPTY.advance(log(history), event -> false);

		assertTrue(pool.isEmpty());
		assertEquals(5, pool.cursor());
		assertSame(pool, pool.advance(log(history), ANYTHING),
				"read is read; the gate is not asked twice about the same event");
	}

	/**
	 * A rebuilt log is not rewound to. The cursor is monotonic, and a scan back over events already
	 * offered would append them a second time — the pool does not dedupe, deliberately (§2.4).
	 */
	@Test
	void aShorterLogDoesNotRewindTheCursor() {
		SubjectPool pool = SubjectPool.EMPTY.advance(log(events(0, 5)), ANYTHING);

		assertSame(pool, pool.advance(log(events(0, 2)), ANYTHING));
		assertEquals(5, pool.size());
	}

	/** Nothing is retired: reading the pool is not taking from it, so there is no take. */
	@Test
	void aUsedSubjectStays() {
		SubjectPool pool = SubjectPool.EMPTY.advance(log(events(0, 3)), ANYTHING);

		assertEquals(pool.subjects(), pool.subjects());
		assertEquals(3, pool.size(), "a work written about one of these leaves all three in hand");
	}

	/** The slot an event lands on is derived from its id and is the same on the next load. */
	@Test
	void theSlotIsAPropertyOfTheEventAndNothingElse() {
		for (int ordinal = 0; ordinal < 200; ordinal++) {
			int slot = SubjectPool.slotFor(event(ordinal));

			assertTrue(slot >= 0 && slot < SubjectPool.CAPACITY, "slot " + slot + " is off the pool");
			assertEquals(slot, SubjectPool.slotFor(EventId.fromUuid(event(ordinal).uuid())));
		}
	}

	@Test
	void aPoolRoundTrips() {
		SubjectPool pool = SubjectPool.EMPTY.advance(log(events(0, 4)), ANYTHING);

		Tag written = SubjectPool.CODEC.encodeStart(NbtOps.INSTANCE, pool).getOrThrow();
		SubjectPool loaded = SubjectPool.CODEC.parse(NbtOps.INSTANCE, written).getOrThrow();

		assertEquals(pool, loaded);
		assertEquals(pool.cursor(), loaded.cursor(), "the cursor is the half that must survive");
	}

	/**
	 * <b>Done criterion.</b> The store, whose bytes must not depend on the order anybody happened to
	 * compose in — and which has to bring back a cursor, or every load rescans history.
	 */
	@Test
	void theStoreRoundTripsAndEncodesStably() {
		SubjectPoolData pools = new SubjectPoolData();
		List<Event> history = events(0, 6);

		pools.advance(SCHOLAR, log(history.subList(0, 2)), ANYTHING);
		pools.advance(A_TRAVELLER, log(history), ANYTHING);

		Tag written = SubjectPoolData.CODEC.encodeStart(NbtOps.INSTANCE, pools).getOrThrow();
		SubjectPoolData loaded = SubjectPoolData.CODEC.parse(NbtOps.INSTANCE, written).getOrThrow();

		assertEquals(pools.pools(), loaded.pools());
		assertEquals(2, loaded.pool(SCHOLAR).size());
		assertEquals(2, loaded.pool(SCHOLAR).cursor());
		assertEquals(written, SubjectPoolData.CODEC.encodeStart(NbtOps.INSTANCE, loaded).getOrThrow());

		List<EventId> offered = new ArrayList<>();
		loaded.advance(SCHOLAR, log(history), event -> offered.add(event.id()));

		assertEquals(4, offered.size(), "a loaded pool resumes where the saved one stopped");
		assertEquals(6, loaded.pool(SCHOLAR).size());
	}

	/** An author nobody has ever brought up to date has a pool, and it costs no row to have. */
	@Test
	void anAuthorWhoHasReadNothingHasAnEmptyPoolAndNoRow() {
		SubjectPoolData pools = new SubjectPoolData();

		assertEquals(SubjectPool.EMPTY, pools.pool(SCHOLAR));
		assertEquals(0, pools.size());

		pools.advance(SCHOLAR, EventLog.none(), ANYTHING);

		assertEquals(0, pools.size(), "there was nothing to read, so there is nothing to remember");
	}

	/** A pool that took nothing is still a row: the cursor it moved is what the row is for. */
	@Test
	void readingAndKeepingNothingIsStillWorthARow() {
		SubjectPoolData pools = new SubjectPoolData();
		SubjectPool pool = pools.advance(SCHOLAR, log(events(0, 3)), event -> false);

		assertTrue(pool.isEmpty());
		assertEquals(1, pools.size());
		assertEquals(3, pools.pool(SCHOLAR).cursor());
	}

	/** Two rows for one author disagree about what he may write about; picking one is guessing. */
	@Test
	void aFileNamingOneAuthorTwiceIsRefused() {
		SubjectPoolData pools = new SubjectPoolData();
		pools.advance(SCHOLAR, log(events(0, 2)), ANYTHING);

		CompoundTag duplicated =
				(CompoundTag) SubjectPoolData.CODEC.encodeStart(NbtOps.INSTANCE, pools).getOrThrow();
		duplicated.put("authors", SubjectPoolData.Held.CODEC.listOf()
				.encodeStart(NbtOps.INSTANCE, List.of(new SubjectPoolData.Held(SCHOLAR, pools.pool(SCHOLAR)),
						new SubjectPoolData.Held(SCHOLAR, SubjectPool.EMPTY)))
				.getOrThrow());

		assertTrue(SubjectPoolData.CODEC.parse(NbtOps.INSTANCE, duplicated).error().isPresent());
	}

	/** Lowering the cap drops entries, which is a migration and not an edit (§S6.5). */
	@Test
	void aFileOverTheCapIsRefusedRatherThanTruncated() {
		List<SubjectPool.Related> over = new ArrayList<>();

		for (int ordinal = 0; ordinal <= SubjectPool.CAPACITY; ordinal++) {
			over.add(new SubjectPool.Related(event(ordinal), MIDDLING));
		}

		CompoundTag written = new CompoundTag();
		written.put("held", SubjectPool.Related.CODEC.listOf()
				.encodeStart(NbtOps.INSTANCE, over).getOrThrow());

		assertTrue(SubjectPool.CODEC.parse(NbtOps.INSTANCE, written).error().isPresent());
	}

	/** What the pool stores of an event is a score it can compare without going back to the log. */
	@Test
	void theScoreIsCopiedRatherThanResolved() {
		SubjectPool pool = SubjectPool.EMPTY.with(new Event(event(0), BATTLE, 100, 42, List.of()));

		assertEquals(42, pool.held().getFirst().importance());
		assertEquals(0, pool.cursor(), "taking one event by hand is not reading the log");
		assertNotEquals(SubjectPool.EMPTY, pool);
	}

	/** {@code count} events from {@code from}, all equally important, touching nobody. */
	private static List<Event> events(int from, int count) {
		List<Event> events = new ArrayList<>(count);

		for (int ordinal = from; ordinal < from + count; ordinal++) {
			events.add(new Event(event(ordinal), BATTLE, 100 + ordinal, MIDDLING, List.of()));
		}

		return List.copyOf(events);
	}

	/** The first id past the ones the fixtures use that hashes onto {@code slot}. */
	private static EventId landingOn(int slot) {
		for (int ordinal = 1000; ordinal < 100_000; ordinal++) {
			EventId id = event(ordinal);

			if (SubjectPool.slotFor(id) == slot) {
				return id;
			}
		}

		throw new AssertionError("no event id in 99000 hashes onto slot " + slot);
	}

	private static EventId event(int ordinal) {
		return EventId.of(REGION, ordinal);
	}

	private static EventLog log(List<Event> events) {
		return EventLog.of(events);
	}
}
