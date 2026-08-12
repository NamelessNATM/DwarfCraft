package com.dwarfcraft.sim.work;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import io.netty.buffer.ByteBuf;

import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/**
 * Which pages of a work a physical object actually holds.
 *
 * <p>The carrier half of §S9.1 needs this because the two halves are not one-to-one in either
 * direction: a long work is bound as three volumes, an anthology binds the first eight pages of
 * five different works, and a torn book holds pages 40 through 52 of something whose beginning is
 * lost. All three are the same record with different numbers, and none of them is a property of the
 * work itself — the work does not change because someone rebound it.
 *
 * <p>Pages are numbered from zero within the work, not within the object holding them. A volume two
 * that started counting at zero would make "which part of the work is this" unanswerable, which is
 * exactly the question a carrier exists to answer.
 */
public record PageRange(int firstPage, int pageCount) {
	public static final Codec<PageRange> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			Codec.intRange(0, Integer.MAX_VALUE).fieldOf("firstPage").forGetter(PageRange::firstPage),
			Codec.intRange(1, Integer.MAX_VALUE).fieldOf("pageCount").forGetter(PageRange::pageCount))
			.apply(instance, PageRange::new));

	public static final StreamCodec<ByteBuf, PageRange> STREAM_CODEC = StreamCodec.composite(
			ByteBufCodecs.VAR_INT, PageRange::firstPage,
			ByteBufCodecs.VAR_INT, PageRange::pageCount,
			PageRange::new);

	public PageRange {
		if (firstPage < 0) {
			throw new IllegalArgumentException("page range starts at " + firstPage
					+ "; pages are numbered from zero within the work");
		}

		if (pageCount < 1) {
			throw new IllegalArgumentException("page range holds " + pageCount
					+ " pages; an object holding none of a work carries no work at all");
		}

		// The last page is computed on every read, so a range that cannot express its own end is
		// refused where it is built rather than overflowing into a negative page later.
		Math.addExact(firstPage, pageCount - 1);
	}

	/** A carrier holding a whole work of {@code pageCount} pages, from its first page. */
	public static PageRange whole(int pageCount) {
		return new PageRange(0, pageCount);
	}

	/** The last page held, inclusive. */
	public int lastPage() {
		return firstPage + pageCount - 1;
	}

	/** Whether {@code page}, numbered within the work, is one of the pages this object holds. */
	public boolean holds(int page) {
		return page >= firstPage && page <= lastPage();
	}

	@Override
	public String toString() {
		return pageCount == 1 ? "page " + firstPage : "pages " + firstPage + "-" + lastPage();
	}
}
