package com.dwarfcraft.sim.birth;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.RegionId;
import com.dwarfcraft.sim.region.RegionPos;

import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

/** The store a booked conception waits in (§4.3), at both tiers. */
class ConceptionQueueTest {
	private static final long SEED = 0x0BE7_0BAD_5EEDL;
	private static final RegionId REGION = new RegionPos(3, -2).id(SEED);

	private static final FigureId MOTHER = FigureId.of(REGION, 0);
	private static final FigureId FATHER = FigureId.of(REGION, 1);
	private static final FigureId OTHER_MOTHER = FigureId.of(REGION, 2);

	/**
	 * <b>One pregnancy at a time, and the first record is the one that survives.</b> A pass run twice
	 * over one year books one conception; a second write claiming a later due year would push a birth
	 * back by being retried.
	 */
	@Test
	void aSecondBookingForOneMotherKeepsTheFirst() {
		ConceptionQueue queue = new ConceptionQueue(new ConceptionQueueData());
		Conception first = Conception.inTheComingYear(MOTHER, FATHER, 40);

		assertTrue(queue.install(first));
		assertFalse(queue.install(Conception.inTheComingYear(MOTHER, OTHER_MOTHER, 41)),
			"a re-commit of a region's pass queued a second pregnancy for one woman");

		assertEquals(List.of(first), queue.all());
	}

	/** The scratch tier answers the same, which is what makes a region's pass and the world's agree. */
	@Test
	void theScratchTierBehavesLikeTheWorldTier() {
		ConceptionBook book = new ConceptionBook();
		Conception first = Conception.inTheComingYear(MOTHER, FATHER, 40);

		book.book(first);
		book.book(Conception.inTheComingYear(MOTHER, OTHER_MOTHER, 41));

		assertEquals(List.of(first), book.all());
		assertTrue(book.drop(MOTHER));
		assertFalse(book.drop(MOTHER), "a booking was spent twice");
	}

	/**
	 * <b>Due means due by the asking scope's year, never the world's</b> (§A2). A region catching up
	 * at year 40 drains what it booked in 39 while global history sits at 300.
	 */
	@Test
	void whatIsOwedIsWhatTheAskingYearHasReached() {
		ConceptionQueue queue = new ConceptionQueue(new ConceptionQueueData());
		Conception due = Conception.inTheComingYear(MOTHER, FATHER, 39);
		Conception later = Conception.inTheComingYear(OTHER_MOTHER, FATHER, 40);

		queue.install(due);
		queue.install(later);

		assertEquals(List.of(due), queue.dueBy(40));

		// A set: the world tier orders its rows by mother so an unchanged queue always encodes to
		// identical bytes, which is not the order they were booked in and is not a fact to assert.
		assertEquals(Set.of(due, later), Set.copyOf(queue.dueBy(41)));
		assertTrue(queue.dueBy(39).isEmpty());
	}

	/** A booking is spent by the pass it was owed to, conceived or not (§4.3). */
	@Test
	void droppingABookingRemovesIt() {
		ConceptionQueue queue = new ConceptionQueue(new ConceptionQueueData());
		queue.install(Conception.inTheComingYear(MOTHER, FATHER, 40));

		assertTrue(queue.drop(MOTHER));
		assertEquals(0, queue.size());
		assertFalse(queue.drop(MOTHER));
	}

	/** The store survives a save: what is booked in one session is owed in the next. */
	@Test
	void theQueueRoundTrips() {
		ConceptionQueueData data = new ConceptionQueueData();
		ConceptionQueue queue = new ConceptionQueue(data);
		queue.install(Conception.inTheComingYear(MOTHER, FATHER, 40));
		queue.install(Conception.inTheComingYear(OTHER_MOTHER, FATHER, 40));

		Tag encoded = ConceptionQueueData.CODEC.encodeStart(NbtOps.INSTANCE, data).getOrThrow();
		ConceptionQueueData loaded =
				ConceptionQueueData.CODEC.parse(NbtOps.INSTANCE, encoded).getOrThrow();

		assertEquals(data.entries(), loaded.entries());
	}

	/**
	 * A booking due in the year it was made is one the gap cannot happen in, and the gap is what the
	 * re-validation exists to let things go wrong in (§4.3).
	 */
	@Test
	void aBookingDueInTheYearItWasMadeIsRefused() {
		assertThrows(IllegalArgumentException.class, () -> new Conception(MOTHER, FATHER, 40, 40));
		assertThrows(IllegalArgumentException.class, () -> new Conception(MOTHER, FATHER, 40, 39));
	}

	/** A woman booked to conceive by herself is an enrolment reading a link that names one person. */
	@Test
	void aFigureBookedWithThemselvesIsACallerBug() {
		assertThrows(IllegalArgumentException.class,
			() -> Conception.inTheComingYear(MOTHER, MOTHER, 40));
	}
}
