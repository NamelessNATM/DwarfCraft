package com.dwarfcraft.sim.history;

import com.mojang.serialization.Codec;

import net.minecraft.util.StringRepresentable;

/**
 * Why a founding seated fewer civilizations than the dial asked for (D11, D19).
 *
 * <p><b>A shortfall without a cause is the defect this entry has recorded twice.</b> DF's own
 * handling of a world that proceeds short stamps no reason, increments no counter and logs no line —
 * the only trace is a counter that never went up. We cannot even discard the world instead: the
 * terrain is Minecraft's and the seed is the player's, so proceeding short is not an opt-in a player
 * chose but the only outcome available (D19). That is what makes recording mandatory rather than
 * optional, and this is the recorded half.
 *
 * <p><b>Two causes, because the placement loop can see exactly two things.</b> A founding ends when a
 * whole cycle of the pool places nothing, and the cycle that proved it either dealt no pair at all or
 * dealt pairs the founder could not seat. Those are different worlds with different fixes — one is
 * the loaded packs' and one is the terrain's — and collapsing them into one sentence would send a
 * player looking in the wrong place. Neither is derivable after the fact, which is why they are
 * written down rather than recomputed (§1e).
 *
 * <p>The descriptions are the player's sentence rather than the operator's. There is no log line to
 * read by the time anybody asks this question: the founding is over, the loading screen is gone, and
 * what is left is {@code /dwarfcraft sizing} and {@code /dwarfcraft civs}.
 */
public enum ShortfallCause implements StringRepresentable {
	/** Nothing short: the world seated every civilization it asked for. */
	SEATED_IN_FULL("seated_in_full", "the world seated every civilization it asked for"),

	/**
	 * Nobody left to place: the pool refilled with no template-and-people pairing in it.
	 *
	 * <p>One sentence for two states, and §S3.2.3 argues they are one observation — either no loaded
	 * template names a people this world has, or every template that could found one has spent its
	 * placement quota. Both are answered by changing what is loaded, and neither is the seed's.
	 */
	NO_CANDIDATE_PEOPLES("no_candidate_peoples",
			"no people was left to found one: every civilization template loaded had either spent "
					+ "its placement quota or names nobody this world has"),

	/**
	 * Somebody to place and nowhere to put them: pairs were drawn and the founder could seat none of
	 * them.
	 *
	 * <p>This is F1.4's cost and the first time terrain can lose a world a civilization. A people
	 * whose founding biomes do not occur anywhere in the civilized extent is refused by every region
	 * it is offered, burns its fifty seat attempts, and proceeds short — a legal world rather than a
	 * defect, and the one a player can act on by moving the world-shape dial or the seed.
	 */
	NOWHERE_TO_STAND("nowhere_to_stand",
			"there was nowhere in this world's civilized regions they would settle: the peoples "
					+ "left to found only build in ground this world does not have");

	/** Frozen: these strings are on players' disks. */
	public static final Codec<ShortfallCause> CODEC = StringRepresentable.fromEnum(
			ShortfallCause::values);

	private final String id;
	private final String description;

	ShortfallCause(String id, String description) {
		this.id = id;
		this.description = description;
	}

	@Override
	public String getSerializedName() {
		return id;
	}

	/** What the cause says, in the words a command's report needs. */
	public String description() {
		return description;
	}
}
