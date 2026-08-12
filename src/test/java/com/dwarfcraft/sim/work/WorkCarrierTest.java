package com.dwarfcraft.sim.work;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.RegionId;
import com.dwarfcraft.sim.id.SiteId;
import com.dwarfcraft.sim.id.WorkId;
import com.dwarfcraft.sim.region.CatchUpSpan;
import com.dwarfcraft.sim.region.GeneratedRegion;
import com.dwarfcraft.sim.region.RegionCache;
import com.dwarfcraft.sim.region.RegionGenerator;
import com.dwarfcraft.sim.region.RegionPos;
import com.dwarfcraft.sim.region.RegionState;
import com.dwarfcraft.sim.region.RegionStateData;
import com.dwarfcraft.sim.seed.RegionSeeds;
import com.dwarfcraft.sim.skeleton.Skeleton;
import com.dwarfcraft.sim.skeleton.SkeletonGenerator;
import com.dwarfcraft.sim.id.SimIdCodecs;
import com.dwarfcraft.sim.sizing.WorldShape;
import com.dwarfcraft.sim.text.TextSet;
import com.dwarfcraft.sim.title.Binding;
import com.dwarfcraft.sim.title.TitleTuple;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.Identifier;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

class WorkCarrierTest {
	private static final long WORLD_SEED = 0x1234_5678_9ABC_DEF0L;

	private static final Skeleton SKELETON = SkeletonGenerator.generate(WORLD_SEED, WorldShape.DEFAULT.over(300));

	private static final RegionPos HOME_POS = new RegionPos(0, 0);
	private static final RegionId HOME = RegionId.of(WORLD_SEED, HOME_POS.x(), HOME_POS.z());

	private static final TitleTuple TITLE = new TitleTuple(id("book_art"),
			TextSet.keyOf("[NAME]"), Binding.FALLBACK, 42L);

	/**
	 * <b>The done criterion for the carrier.</b> A book composed by a region's history is still
	 * fully readable after that region has been evicted, dropped and re-derived — because everything
	 * the book says about itself is an id into a ledger that eviction cannot touch (§2.1, §S6.2).
	 *
	 * <p>Note what is <em>not</em> here: no reload of the home region, no repair pass, no check
	 * that the region still exists. The carrier resolves through {@link ContentLedger}, which holds
	 * no region storage at all, so "the book had to load the monastery to know its own title" is not
	 * a bug this code can have.
	 */
	@Test
	void aCarriedBookStillResolvesAfterItsHomeRegionIsEvicted() {
		RegionStateData states = new RegionStateData();
		ContentLedgerData content = new ContentLedgerData();
		ContentLedger ledger = new ContentLedger(content);

		WorkCarrier inInventory;
		WrittenContent before;

		try (RegionCache cache = new RegionCache(states, 4)) {
			cache.install(generate(HOME_POS));

			before = new WrittenContent(WorkId.of(HOME, 0), Optional.of(TITLE),
					Optional.of(FigureId.of(HOME, 0)), id("poem"), List.of(),
					SiteId.of(HOME, 0), 1102, new Judgement(5));
			ledger.register(before);

			inInventory = WorkCarrier.of(before.id(), 1);

			assertTrue(cache.isResident(HOME_POS));

			// Enough unrelated regions to push the home region out of the bounded resident set.
			for (int i = 0; i < 8; i++) {
				cache.install(generate(new RegionPos(100 + i, 100)));
			}

			assertFalse(cache.isResident(HOME_POS), "the home region survived eviction pressure");
		}

		WrittenContent after = ledger.resolve(inInventory.excerpts().getFirst().work()).orElseThrow(
				() -> new AssertionError("a book in an inventory stopped resolving when its region left"));

		assertEquals(before.id(), after.id());
		assertEquals(Optional.of(TITLE), after.title());
		assertEquals(Optional.of(FigureId.of(HOME, 0)), after.author());
		assertEquals(SiteId.of(HOME, 0), after.composedAt());
		assertEquals(1, inInventory.excerpts().getFirst().volume());
	}

	/**
	 * And the other half of the same fact: a book whose work the ledger has never heard of resolves
	 * to an absence rather than to an error path. There is no dangling-reference case to repair.
	 */
	@Test
	void aBookNamingAnUnknownWorkIsStillAReadableItem() {
		ContentLedger ledger = new ContentLedger(new ContentLedgerData());
		WorkCarrier orphan = WorkCarrier.of(WorkId.of(HOME, 404), 1);

		assertEquals(Optional.empty(), ledger.resolve(orphan.excerpts().getFirst().work()));
		assertTrue(orphan.carries(WorkId.of(HOME, 404)));
	}

	/** What the item writes into the save, read back as itself. */
	@Test
	void theComponentRoundTripsThroughItsPersistentCodec() {
		WorkCarrier codex = codex();
		Tag encoded = WorkCarrier.CODEC.encodeStart(NbtOps.INSTANCE, codex).getOrThrow();

		assertEquals(codex, WorkCarrier.CODEC.parse(NbtOps.INSTANCE, encoded).getOrThrow());
	}

	/** And what it sends to the client, which renders the book and decides nothing about it. */
	@Test
	void theComponentRoundTripsThroughItsStreamCodec() {
		WorkCarrier codex = codex();
		ByteBuf buffer = Unpooled.buffer();

		WorkCarrier.STREAM_CODEC.encode(buffer, codex);
		WorkCarrier decoded = WorkCarrier.STREAM_CODEC.decode(buffer);

		assertEquals(codex, decoded);
		assertEquals(0, buffer.readableBytes(), "the stream codec left bytes on the wire");
	}

	/** One codex, several works (§2.1) — a count, not a second item type. */
	@Test
	void aCodexIsSeveralExcerptsOnOneItem() {
		WorkCarrier codex = codex();

		assertTrue(codex.isCodex());
		assertTrue(codex.carries(WorkId.of(HOME, 0)));
		assertTrue(codex.carries(WorkId.of(HOME, 1)));
		assertFalse(codex.carries(WorkId.of(HOME, 2)));
		assertFalse(WorkCarrier.of(WorkId.of(HOME, 0), 1).isCodex());
	}

	/** Two volumes of one work on one item is a real thing; the same volume twice is a bug. */
	@Test
	void theSameExcerptTwiceIsRefusedAndTwoVolumesOfOneWorkAreNot() {
		WorkCarrier.Excerpt volumeOne = WorkCarrier.Excerpt.of(WorkId.of(HOME, 0), 1);
		WorkCarrier.Excerpt volumeTwo = WorkCarrier.Excerpt.of(WorkId.of(HOME, 0), 2);

		assertEquals(2, new WorkCarrier(List.of(volumeOne, volumeTwo)).excerpts().size());
		assertThrows(IllegalArgumentException.class,
				() -> new WorkCarrier(List.of(volumeOne, volumeOne)));
		assertTrue(WorkCarrier.CODEC.encodeStart(NbtOps.INSTANCE, new WorkCarrier(List.of(volumeOne)))
				.result().isPresent());
	}

	/** An item carrying nothing has no component, rather than an empty one. */
	@Test
	void anEmptyCarrierIsRefused() {
		assertThrows(IllegalArgumentException.class, () -> new WorkCarrier(List.of()));

		Tag empty = NbtOps.INSTANCE.createList(java.util.stream.Stream.of());
		assertTrue(WorkCarrier.CODEC.parse(NbtOps.INSTANCE, empty).error().isPresent());
	}

	@Test
	void aPageRangeCoversWhatItSaysItCovers() {
		PageRange volumeTwo = new PageRange(40, 12);

		assertEquals(51, volumeTwo.lastPage());
		assertFalse(volumeTwo.holds(39));
		assertTrue(volumeTwo.holds(40));
		assertTrue(volumeTwo.holds(51));
		assertFalse(volumeTwo.holds(52));
	}

	@Test
	void aPageRangeThatHoldsNoPagesIsRefused() {
		assertThrows(IllegalArgumentException.class, () -> new PageRange(0, 0));
		assertThrows(IllegalArgumentException.class, () -> new PageRange(-1, 4));
		assertThrows(ArithmeticException.class, () -> new PageRange(Integer.MAX_VALUE, 2));
		assertTrue(PageRange.CODEC.parse(NbtOps.INSTANCE,
				PageRange.CODEC.encodeStart(NbtOps.INSTANCE, new PageRange(3, 1)).getOrThrow())
				.result().isPresent());
	}

	/**
	 * <b>The frozen reader, which never expires.</b> Carriers ride on items, in inventories and in
	 * shulkers inside other shulkers — there is no pass that could rewrite them, so a book written
	 * as a page range has to keep reading as the volume it was of, forever.
	 *
	 * <p>An upgraded book must be the <em>same</em> volume it was, which is the whole guarantee the
	 * ordinal exists to give: contents may shift when a bank is deepened, a volume two may not
	 * become a volume three.
	 */
	@Test
	void anOldCarrierWrittenAsAPageRangeReadsAsTheVolumeItWasOf() {
		assertEquals(WorkCarrier.Excerpt.of(WorkId.of(HOME, 0), 1),
				readOldExcerpt(0, 40));
		assertEquals(WorkCarrier.Excerpt.of(WorkId.of(HOME, 0), 2),
				readOldExcerpt(Volumes.PAGES_PER_VOLUME, 40),
				"a book that was volume two before the change stopped being volume two");
		assertEquals(WorkCarrier.Excerpt.of(WorkId.of(HOME, 0), 3),
				readOldExcerpt(Volumes.PAGES_PER_VOLUME * 2, 12));
	}

	/**
	 * A range that began part-way into its volume was a book missing its front, and reads as one —
	 * which is what a torn book always was, said as a property of the object rather than as
	 * coordinates into a text whose length has since moved.
	 */
	@Test
	void anOldRangeThatStartedMidVolumeReadsAsDamage() {
		assertEquals(new WorkCarrier.Excerpt(WorkId.of(HOME, 0), 2, Damage.OPENING),
				readOldExcerpt(Volumes.PAGES_PER_VOLUME + 40, 12));

		// A truncated end is not recoverable from a range without the work's length, and reads as
		// intact rather than as damage nobody can evidence.
		assertEquals(Damage.NONE, readOldExcerpt(0, 3).damage());
	}

	/** One excerpt as the old layout wrote it, through whatever reader the codec picks. */
	private static WorkCarrier.Excerpt readOldExcerpt(int firstPage, int pageCount) {
		CompoundTag old = new CompoundTag();

		old.put("work", SimIdCodecs.WORK.encodeStart(NbtOps.INSTANCE, WorkId.of(HOME, 0))
				.getOrThrow());
		old.put("pages", PageRange.CODEC.encodeStart(NbtOps.INSTANCE,
				new PageRange(firstPage, pageCount)).getOrThrow());

		return WorkCarrier.Excerpt.CODEC.parse(NbtOps.INSTANCE, old).getOrThrow();
	}

	/**
	 * The ordinal is what is stored, and the pages it covers are what is derived. A work that
	 * narrates longer this load moves its volume's contents and not which volume it is (§2.1).
	 */
	@Test
	void aVolumeKeepsItsOrdinalWhileItsContentsMoveWithTheNarration() {
		WorkCarrier.Excerpt second = WorkCarrier.Excerpt.of(WorkId.of(HOME, 0), 2);

		int shorter = Volumes.PAGES_PER_VOLUME + 10;
		int longer = Volumes.PAGES_PER_VOLUME + 60;

		assertEquals(2, second.volume());
		assertEquals(new PageRange(Volumes.PAGES_PER_VOLUME, 10),
				Volumes.rangeOf(second.volume(), shorter).orElseThrow());
		assertEquals(new PageRange(Volumes.PAGES_PER_VOLUME, 60),
				Volumes.rangeOf(second.volume(), longer).orElseThrow());

		// And a work that narrates shorter than it used to leaves this volume holding nothing,
		// rather than silently becoming the last volume of a work it is not the end of.
		assertEquals(Optional.empty(), Volumes.rangeOf(second.volume(), 12));
	}

	private static WorkCarrier codex() {
		return new WorkCarrier(List.of(
				WorkCarrier.Excerpt.of(WorkId.of(HOME, 0), 1),
				WorkCarrier.Excerpt.of(WorkId.of(HOME, 1), 1)));
	}

	private static GeneratedRegion generate(RegionPos pos) {
		return RegionGenerator.generate(pos, RegionSeeds.derive(WORLD_SEED, pos.x(), pos.z()), SKELETON,
				CatchUpSpan.none(RegionState.FIRST_YEAR));
	}

	private static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath("dwarfcraft", path);
	}
}
