package com.dwarfcraft.sim.site;

import com.dwarfcraft.sim.history.Civilization;
import com.dwarfcraft.sim.id.CivId;
import com.dwarfcraft.sim.id.SiteId;
import com.dwarfcraft.sim.name.Name;
import com.dwarfcraft.sim.name.NameTypes;
import com.dwarfcraft.sim.region.RegionPos;

import net.minecraft.resources.Identifier;

import java.util.List;

/**
 * Parents and places for the government-mint guards.
 *
 * <p>The civilizations are built directly rather than through {@code CivFounder}, because what is
 * under test is the derivation copy and not the founding: a mint that read something off its parent
 * it should not would be equally wrong whichever door made the parent, and routing through the
 * founder would drag a lexicon, a grammar and a seat pool into a test about eight fields.
 *
 * <p>{@link #WHERE} is where the site stands rather than where the civilization is seated. The two
 * used to be one field and are now two facts: the site's position, and the capital bit on a link
 * that nothing here stamps (F1.1, D14).
 */
final class Fixtures {
	static final long SEED = 0x60_7E_C7_1A_3D_59_B2_04L;

	static final RegionPos WHERE = new RegionPos(3, -7);

	/** The site the governments below are minted over. Its ground says nothing to the mint. */
	static final SiteId SITE = SiteId.of(WHERE.id(SEED), 0);

	private Fixtures() {
	}

	/** The {@code ordinal}-th civilization of a world: a template, a people and a year. */
	static Civilization civilization(String template, String people, long ordinal) {
		return Civilization.founded(CivId.of(SEED, ordinal), id(template), id(people),
				new Name(id(people), NameTypes.CIVILIZATION, List.of(new Name.Part(id("iron"), id("noun")))), 1);
	}

	static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath("dwarfcraft", path);
	}
}
