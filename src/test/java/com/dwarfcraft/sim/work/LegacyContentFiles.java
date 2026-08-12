package com.dwarfcraft.sim.work;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;

/**
 * Turns a file this build wrote into one an older build would have.
 *
 * <p>A test that wants a v1 or v2 content file writes a current one and edits it down, which only
 * works if the edit reaches every difference. Until length was narrated (§2.3) every entry carried
 * a {@code pages} key, and {@link Judgement#LEGACY_CODEC} requires it — so a synthetic old file
 * without one is not an old file at all, and a migration test built on it would be testing the
 * current reader against current bytes.
 */
final class LegacyContentFiles {
	private LegacyContentFiles() {
	}

	/** Adds the page count every entry carried before a work's length was measured off its pages. */
	static CompoundTag withStoredPages(CompoundTag file) {
		ListTag entries = file.getListOrEmpty("content");

		for (int i = 0; i < entries.size(); i++) {
			entries.getCompoundOrEmpty(i).putInt("pages", 12);
		}

		return file;
	}
}
