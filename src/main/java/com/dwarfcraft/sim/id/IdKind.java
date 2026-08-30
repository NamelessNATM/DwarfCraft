package com.dwarfcraft.sim.id;

/**
 * The kinds of simulation identity. The {@code tag} byte is mixed into every derived id, so two
 * kinds derived from the same (region, ordinal) never collide.
 *
 * <p>Tags and prefixes are part of the id derivation and of every save that contains an id.
 * Renumbering a tag silently changes every id of that kind — never reuse or reorder them; only
 * append.
 */
public enum IdKind {
	REGION("RGN", (byte) 1),
	FIGURE("FIG", (byte) 2),
	SITE("SIT", (byte) 3),
	WORK("WRK", (byte) 4),
	EVENT("EVT", (byte) 5),

	/** A civilization. World-scale: named by the world it is in, not by a region (§A8). */
	CIV("CIV", (byte) 6),

	/** A war between civilizations. World-scale for the same reason. */
	WAR("WAR", (byte) 7),

	/**
	 * A locatable object (§2.4). Region-scoped like the work it may proxy: it is minted by the pass
	 * that composed one, out of that region's own ordinal space.
	 */
	ARTIFACT("ART", (byte) 8),

	/**
	 * A site government (§S3.5). Named by the site it was minted for rather than by a region or by
	 * the world — see {@link GovernmentId}.
	 */
	GOVERNMENT("GOV", (byte) 9),

	/**
	 * A god (§59.7). Named by the civilization whose pantheon it belongs to and by its place in that
	 * pantheon — see {@link DeityId}.
	 */
	DEITY("DEI", (byte) 10),

	/**
	 * One seat of one office of one entity (§60.1). Named by that triple rather than by an ordinal —
	 * see {@link SeatId}, the one kind whose tuple carries a data-declared id.
	 */
	SEAT("SEA", (byte) 11);

	private final String prefix;
	private final byte tag;

	IdKind(String prefix, byte tag) {
		this.prefix = prefix;
		this.tag = tag;
	}

	/** Short human-facing marker used in logs, tooltips and command output. */
	public String prefix() {
		return prefix;
	}

	byte tag() {
		return tag;
	}
}
