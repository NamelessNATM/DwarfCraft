package com.dwarfcraft.sim.race;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.core.UUIDUtil;
import net.minecraft.resources.Identifier;

import java.util.Objects;
import java.util.UUID;

/**
 * One live villager and the people they belong to (§9.1).
 *
 * <p><b>The villager is named by uuid, not held.</b> {@link net.minecraft.world.entity.npc.villager.Villager}
 * is an entity, and no simulation record may carry one across a tick or into a save (§S2.1). The
 * uuid is the vanilla entity's own, which is what makes this a row keyed <em>to</em> the villager
 * rather than a parallel object standing in for it: the entity keeps trading, keeps levelling its
 * profession and keeps claiming job sites, none of which this row participates in or can disturb.
 *
 * <p><b>The race is an id, not a {@link Race}.</b> The same shape a figure record has, for the same
 * reason: a villager whose race a pack has since removed still says which race it was, and reads
 * back as an id nothing resolves rather than as a row that fails to load. Resolution happens at the
 * point of use, against whatever {@link Races} table the caller already holds.
 */
public record VillagerRace(UUID villager, Identifier race) {
	public static final Codec<VillagerRace> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			UUIDUtil.CODEC.fieldOf("villager").forGetter(VillagerRace::villager),
			Identifier.CODEC.fieldOf("race").forGetter(VillagerRace::race))
			.apply(instance, VillagerRace::new));

	public VillagerRace {
		Objects.requireNonNull(villager, "villager");
		Objects.requireNonNull(race, "race");
	}

	@Override
	public String toString() {
		return "VillagerRace[" + villager + " is " + race + "]";
	}
}
