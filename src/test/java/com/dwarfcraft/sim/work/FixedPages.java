package com.dwarfcraft.sim.work;

import com.dwarfcraft.sim.id.WorkId;

import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * A work of a fixed length, whose pages say which page they are.
 *
 * <p>Stands in for {@link Pages} wherever the thing under test is not narration: covers, volume
 * splitting, copying, removal. Those need a work to <em>have</em> a length, and they do not care
 * that the real one comes from an author's knowledge pool through the sentence banks (§2.3) —
 * building that here would drag a claim ledger and a datapack load into a test about a title.
 */
record FixedPages(WorkLength lengths) implements WorkPages {
	/** Every work the same length. */
	static FixedPages of(int length) {
		return new FixedPages(work -> length);
	}

	@Override
	public int pages(WorkId work) {
		return lengths.pages(work);
	}

	@Override
	public List<Component> of(WorkCarrier.Excerpt excerpt) {
		List<Component> pages = new ArrayList<>();

		Volumes.rangeOf(excerpt.volume(), lengths.pages(excerpt.work())).ifPresent(range -> {
			for (int page = range.firstPage(); page <= range.lastPage(); page++) {
				pages.add(Component.literal("page " + page));
			}
		});

		return List.copyOf(pages);
	}
}
