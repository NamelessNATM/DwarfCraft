package com.dwarfcraft.sim.work;

import com.dwarfcraft.sim.id.WorkId;

import net.minecraft.world.item.component.WritableBookContent;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * How much of a work fits on one physical object, and what happens to the rest (§2.1).
 *
 * <p>Vanilla's book holds a hundred pages, which at the width the reading screen actually shows is
 * on the order of twenty-five thousand characters. <b>That limit is kept and turned into
 * fiction.</b> A work longer than one book becomes several numbered volumes, which is better than
 * an infinitely capacious item in two ways: it is what a long work physically <em>is</em>, and it
 * yields incomplete sets in ruins for free — volume two of three, and nobody alive knows where the
 * others went.
 *
 * <p>The cap is read from {@link WritableBookContent#MAX_PAGES} rather than restated, because the
 * object a scribe copies onto is a vanilla writable book: if vanilla ever moves the number, a work
 * bound here must move with it or the last volume stops fitting on the item that has to carry it.
 *
 * <p><b>This is a carrier question, not a content one.</b> Splitting a work changes nothing about
 * the work — one {@link WrittenContent} record still backs every volume, one author fact, one
 * title. What differs between the volumes is which ordinal each object is, which is exactly the
 * field the carrier exists to have.
 *
 * <p><b>The split is derived, and only the ordinal is kept.</b> A work's length is its narration's
 * length (§2.3), so how many volumes it takes is answered again on every ask and a deepened bank
 * re-splits every book in every existing save. The ordinal is stored because it must not move: a
 * carrier holding volume two holds volume two whatever the narration now runs to, and deriving the
 * ordinal from a length would let a book quietly become volume three.
 */
public final class Volumes {
	/**
	 * What one page holds. The reading screen's own limit is far larger
	 * ({@code WrittenBookContent.PAGE_LENGTH}); this is the number of characters that actually fit
	 * in front of a reader, and it is the one a work's length is measured against.
	 */
	public static final int CHARACTERS_PER_PAGE = 256;

	/** Pages per physical object, and therefore per volume. */
	public static final int PAGES_PER_VOLUME = WritableBookContent.MAX_PAGES;

	/** The length at which a work stops being one book. Roughly twenty-five thousand characters. */
	public static final int CHARACTERS_PER_VOLUME = CHARACTERS_PER_PAGE * PAGES_PER_VOLUME;

	private Volumes() {
	}

	/**
	 * How many pages {@code characters} of prose occupies.
	 *
	 * <p>Always at least one: a work of no pages is refused by {@link WrittenContent}, so a
	 * composition that produced almost nothing produces a page rather than an unconstructible
	 * record.
	 */
	public static int pagesFor(int characters) {
		if (characters < 0) {
			throw new IllegalArgumentException("a work of " + characters + " characters is not a work");
		}

		return Math.max(1, Math.ceilDiv(characters, CHARACTERS_PER_PAGE));
	}

	/** How many volumes a work of {@code pages} is bound as. */
	public static int volumeCount(int pages) {
		requirePages(pages);
		return Math.ceilDiv(pages, PAGES_PER_VOLUME);
	}

	/**
	 * The page ranges of a whole work bound into volumes, in reading order.
	 *
	 * <p>A work that fits in one book is a one-element list holding all of it — the same code path,
	 * not a special case, which is why binding a short work needs no branch at any call site.
	 */
	public static List<PageRange> split(int pages) {
		requirePages(pages);

		List<PageRange> volumes = new ArrayList<>(volumeCount(pages));

		for (int firstPage = 0; firstPage < pages; firstPage += PAGES_PER_VOLUME) {
			volumes.add(new PageRange(firstPage, Math.min(PAGES_PER_VOLUME, pages - firstPage)));
		}

		return List.copyOf(volumes);
	}

	/**
	 * A whole work as the carriers that hold it: one book, or several numbered volumes.
	 *
	 * <p>Every volume names the same {@link WrittenContent} record, so there is one author fact and
	 * one title across the set however many objects it took. What differs is the ordinal, which is
	 * the only thing about a book that binding decides.
	 *
	 * <p>{@code pages} is the narrated length — what the author had to say, measured by
	 * {@link Pages}. Binding therefore has to be told it rather than reading it off the record,
	 * which is the point: a caller that cannot get at a narrator cannot invent a length either.
	 */
	public static List<WorkCarrier> bind(WorkId work, int pages) {
		int count = volumeCount(pages);
		List<WorkCarrier> volumes = new ArrayList<>(count);

		for (int volume = WorkCarrier.Excerpt.FIRST_VOLUME; volume <= count; volume++) {
			volumes.add(WorkCarrier.of(work, volume));
		}

		return List.copyOf(volumes);
	}

	/**
	 * Which pages of a work of {@code pages} its {@code volume} holds, numbered from zero.
	 *
	 * <p>Derived on every ask, and the reason no carrier stores one: a longer narration moves these
	 * numbers, and a volume that had written them down would then hold pages its work no longer has.
	 *
	 * <p>A volume past the end of a work is not an error — a bank that lost depth narrates a work
	 * short, and the volume three that used to exist is then a book with nothing in it rather than a
	 * crash. It answers empty, and {@link Pages} renders that as a book whose text is lost.
	 */
	public static Optional<PageRange> rangeOf(int volume, int pages) {
		requirePages(pages);

		if (volume < WorkCarrier.Excerpt.FIRST_VOLUME || volume > volumeCount(pages)) {
			return Optional.empty();
		}

		int firstPage = (volume - 1) * PAGES_PER_VOLUME;
		return Optional.of(new PageRange(firstPage, Math.min(PAGES_PER_VOLUME, pages - firstPage)));
	}

	/**
	 * Which volume an old stored range was of, numbered from one. Only the frozen carrier reader
	 * calls this; nothing derives a live ordinal from a length (§2.1).
	 */
	public static int volumeOfLegacyRange(PageRange pages) {
		return pages.firstPage() / PAGES_PER_VOLUME + 1;
	}

	/**
	 * Whether an old stored range began part-way into its volume, which is what a book missing its
	 * front was written as before {@link Damage} existed.
	 */
	public static boolean startsMidVolume(PageRange pages) {
		return pages.firstPage() % PAGES_PER_VOLUME != 0;
	}

	private static void requirePages(int pages) {
		if (pages < 1) {
			throw new IllegalArgumentException("a work of " + pages + " pages binds into nothing");
		}
	}
}
