package com.dwarfcraft.sim.site;

import com.mojang.serialization.Codec;

import net.minecraft.util.StringRepresentable;

/**
 * What an entity's tie to a site <em>means</em>, stamped by whoever founded or took it (§59.9).
 *
 * <p>Every one of these is caller-stamped. {@link SiteLinks} mints a link carrying none of them,
 * and what a link means is decided by the door that asked for it — which is why the same helper
 * serves the government mint, the founding pass and the seat, and why a fifth caller costs the
 * writer nothing.
 *
 * <p><b>Four, because four are written at a founding.</b> DF's flag word has more bits and its
 * fortress-ending sweep clears one of them — a player-fortress flag no worldgen path sets. A
 * constant nothing writes is a value that only ever appears in a mask, and the entry's own rule
 * about DF's dead current-owner field applies to it: what is declared eventually gets read as
 * truth. The fortress bit lands with the fortress ending that sets it.
 *
 * <p>Serialized by name rather than as a bit word. The bit numbers are DF's — 0 residence, 1
 * capital, 9 land-for-holding, 10 central-holding-land, corrected from an earlier reading of 17/18
 * — and they are its layout rather than our format; a save is read by people as well as by parsers,
 * and a renumbered bit is a silently different flag on every link ever written.
 */
public enum SiteLinkFlag implements StringRepresentable {
	/**
	 * The entity lives here. With {@link SiteLinkType#ALL} this is the ownership predicate, and it
	 * is deliberately <em>not</em> cleared when a site is destroyed in worldgen: a ruin still has an
	 * owner (§59.13).
	 */
	RESIDENCE("residence"),

	/**
	 * The seat. A civilization's capital is this bit on its link to a site, and there is no scalar
	 * seat on either end (D14) — moving a capital is one clear and one set, with no site record
	 * touched and no territory recomputed.
	 *
	 * <p>Read with {@link SiteLinks#seatOf} and written with {@link SiteLinks#seat}, which is the
	 * clear-then-set. At most one of an entity's links carries it, and that is asserted at the writer
	 * rather than assumed: two capital bits read as correct from either link alone.
	 */
	CAPITAL("capital"),

	/**
	 * The site counts as land the entity holds. Gated at year 1 behind the founder template's
	 * land-holder flag <em>and</em> the depth gate {@code min == 0 && max > 0}, which is why it is
	 * stamped rather than derived: whether a site is land-holding is a fact about which founding
	 * door ran, and {@link Site.Depth} is caller-stamped too (§59.9).
	 */
	LAND_FOR_HOLDING("land_for_holding"),

	/** The land is the entity's central holding. Dwarf-fortress-shaped sites only, per DF's ladder. */
	CENTRAL_HOLDING_LAND("central_holding_land");

	/** Persisted, so the names are frozen. */
	public static final Codec<SiteLinkFlag> CODEC = StringRepresentable.fromEnum(SiteLinkFlag::values);

	private final String serializedName;

	SiteLinkFlag(String serializedName) {
		this.serializedName = serializedName;
	}

	@Override
	public String getSerializedName() {
		return serializedName;
	}
}
