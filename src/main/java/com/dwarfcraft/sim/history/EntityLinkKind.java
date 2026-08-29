package com.dwarfcraft.sim.history;

import com.mojang.serialization.Codec;

import net.minecraft.util.StringRepresentable;

/**
 * What a figure is to an entity: the type on a {@link FigureEntityLink} (§59.7).
 *
 * <p>DF's {@code histfig_entity_link} carries a dozen of these — member, former member, prisoner,
 * slave, enemy, criminal, squad, position and the rest. <b>Two are shipped, because two are
 * written.</b> A kind nothing mints is a case every reader has to handle to say nothing about, and
 * the enum is the wrong place to record a plan: the founding writes membership and worship, so
 * membership and worship are what exist.
 *
 * <p>An enum rather than a datapack registry, for the reason
 * {@link com.dwarfcraft.sim.figure.LinkKind} is one: the roster query branches on {@link #MEMBER},
 * so a kind declared in JSON would either be a string nothing reads or a registry whose entries were
 * secretly mandatory.
 */
public enum EntityLinkKind implements StringRepresentable {
	/**
	 * Belongs to it. <b>This is what puts a figure on an entity's roster</b> — see
	 * {@link WorldHistory#rosterOf} — and therefore what keeps a civilization from dissolving
	 * (§S3.6.1).
	 */
	MEMBER("member"),

	/**
	 * Worships it. Never a membership: a figure's god is on the same link list at its own strength,
	 * and a worshipper is not thereby a member of anything — a civilization whose every citizen died
	 * but whose gods are still worshipped by foreigners is dissolved, which is the case that would
	 * go wrong if the roster query read the kind less carefully.
	 */
	DEITY("deity");

	/** Persisted, so the names are frozen. */
	public static final Codec<EntityLinkKind> CODEC =
			StringRepresentable.fromEnum(EntityLinkKind::values);

	private final String serializedName;

	EntityLinkKind(String serializedName) {
		this.serializedName = serializedName;
	}

	/** Whether a link of this kind puts its figure on the entity's roster. */
	public boolean rosters() {
		return this == MEMBER;
	}

	@Override
	public String getSerializedName() {
		return serializedName;
	}
}
