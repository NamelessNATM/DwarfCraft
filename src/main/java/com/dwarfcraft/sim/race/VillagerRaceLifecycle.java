package com.dwarfcraft.sim.race;

import com.dwarfcraft.DwarfCraft;

import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;

import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.ConversionParams;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.npc.villager.Villager;

import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * How a row in {@link VillagerRaceData} ends: the villager died, or the villager was replaced by
 * another entity that is still the same person (§9.1).
 *
 * <p><b>Why conversion needs a hook at all.</b> Keying the table by entity uuid is the house rule —
 * the uuid is the vanilla object, and mod data hangs off it. Conversion is the one vanilla operation
 * that replaces the object while keeping the person: {@code Mob.convertTo} builds a fresh entity and
 * discards the old one, and nothing in {@code ConversionType.convert} copies the uuid across. So a
 * villager zombified by a zombie and later cured comes back with a uuid the table has never seen,
 * and without this the answer to what they are is "nothing" — which a player reads, correctly, as
 * data loss, because their dwarf came back a stranger. The alternative — storing the race on the
 * entity so it rides along — is a component on a vanilla entity, which is the thing §9.1 exists to
 * avoid. Both directions carry, because both are the same person: villager to zombie villager and
 * zombie villager back to villager.
 *
 * <p><b>The two hooks cannot fight, and the order is vanilla's, not ours.</b> Zombification runs
 * inside {@code LivingEntity.die}: the killer's {@code killedEntity} converts the villager, and
 * Fabric fires {@code AFTER_DEATH} later in the same method, at the {@code broadcastEntityEvent}
 * call. So the carry has already moved the row to the zombie villager's uuid by the time the death
 * hook runs, and the death hook then finds nothing under the dead villager's uuid and does nothing.
 * If that order ever inverted, the symptom would be a zombie villager with no race — visible, and
 * covered by a test rather than by a comment.
 *
 * <p><b>Forgetting is bookkeeping, not history.</b> A stale row is harmless on its own, since uuids
 * are not reissued and no dead villager's row can ever be read as somebody else's. It is dropped
 * because a table that only ever grows is a table nobody notices until a server has run for a year.
 * Whatever history keeps of the person is kept by the figure ledger, which is where the tombstone
 * rule lives (§S6.4); this table only ever said what a villager standing in the world is.
 */
public final class VillagerRaceLifecycle {
	private VillagerRaceLifecycle() {
	}

	/** Registered once, at mod init. */
	public static void register() {
		ServerLivingEntityEvents.MOB_CONVERSION.register(VillagerRaceLifecycle::onConversion);
		ServerLivingEntityEvents.AFTER_DEATH.register(VillagerRaceLifecycle::onDeath);
	}

	/**
	 * Moves {@code previous}'s race onto {@code converted} and drops the old row, answering whether
	 * there was a race to move. Server thread only.
	 *
	 * <p>The old row goes here rather than being left for the death hook because only one of the two
	 * conversions is a death: curing discards the zombie villager without killing it, so nothing else
	 * would ever come for that row.
	 */
	public static boolean carry(VillagerRaceData races, UUID previous, UUID converted) {
		Objects.requireNonNull(races, "races");
		Objects.requireNonNull(previous, "previous");
		Objects.requireNonNull(converted, "converted");

		Optional<Identifier> race = races.raceOf(previous);

		if (race.isEmpty()) {
			return false;
		}

		races.assign(converted, race.get());
		races.forget(previous);
		return true;
	}

	private static void onConversion(Mob previous, Mob converted, ConversionParams params) {
		// A conversion that keeps the original alive spawns a second creature rather than replacing
		// the first, and a second creature is not the same person. Only the replacing kind carries.
		if (!params.type().shouldDiscardAfterConversion()) {
			return;
		}

		if (!(previous.level() instanceof ServerLevel level)) {
			return;
		}

		if (carry(VillagerRaceStorage.villagerRaces(level.getServer()), previous.getUUID(),
				converted.getUUID())) {
			DwarfCraft.LOGGER.debug("Race carried across a conversion: {} is now {}",
					previous.getUUID(), converted.getUUID());
		}
	}

	private static void onDeath(LivingEntity entity, DamageSource cause) {
		// Only villagers are ever in the table, so this guard is what keeps every mob death in the
		// world from touching saved data to learn the same thing.
		if (!(entity instanceof Villager) || !(entity.level() instanceof ServerLevel level)) {
			return;
		}

		VillagerRaceStorage.villagerRaces(level.getServer()).forget(entity.getUUID());
	}
}
