package com.dwarfcraft.sim.site;

import com.mojang.serialization.Codec;

import net.minecraft.util.StringRepresentable;

/**
 * What kind of tie an {@link EntitySiteLink} is, and half of the ownership predicate (§59.9).
 *
 * <p><b>{@link #NONE} is what a link is born as, and that is the point of the field existing.</b>
 * DF's link creator stamps no type and no flag — every meaning arrives from the caller after the
 * creator returns — so a link that still reads {@code NONE} is one that was minted and never given
 * a reason. Without the state there would be nothing to distinguish "filed but unstamped" from
 * "filed and meant", and the caller-stamping property could not be asserted at all.
 *
 * <p><b>Two entries, because two are written.</b> DF's enum is longer, and the extra entries are
 * df-structures commentary about which entity types have been <em>observed</em> holding which type
 * — a player census, not a set of things its founding paths write (§59.14). Every founding path in
 * the entry writes {@link #ALL}. An entry nothing writes would be an enum constant that only ever
 * appeared in a switch, and the next writer adds its own.
 */
public enum SiteLinkType implements StringRepresentable {
	/** Minted, filed in both indexes, and not yet given a meaning. What the creator writes. */
	NONE("none"),

	/**
	 * The whole of the site, which is the type every founding path stamps. With
	 * {@link SiteLinkFlag#RESIDENCE} it is the ownership predicate — see
	 * {@link EntitySiteLink#holding()}.
	 */
	ALL("all");

	/** Persisted, so the names are frozen. */
	public static final Codec<SiteLinkType> CODEC = StringRepresentable.fromEnum(SiteLinkType::values);

	private final String serializedName;

	SiteLinkType(String serializedName) {
		this.serializedName = serializedName;
	}

	@Override
	public String getSerializedName() {
		return serializedName;
	}
}
