package com.dwarfcraft.mixin;

import com.dwarfcraft.sim.profession.WorkstationHook;

import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerData;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Hooks {@link Villager#setVillagerData} so that a villager claiming a workstation mints a figure
 * (§S3.2). If this silently stops applying, professions still work and the world simply stops
 * producing figures from live play — which is why {@code require = 1} makes a missed injection a
 * crash rather than a quiet loss of the only live mint trigger.
 *
 * <p>No Fabric API event covers profession assignment, and an {@code @Accessor} cannot observe a
 * call, so an injection is the first of mixins.md's three options that works. HEAD is the injection
 * point because the hook needs the profession the villager is leaving, which this call is about to
 * overwrite; it reads state and decides nothing about the call itself, so it chains with any other
 * mod injecting here.
 *
 * <p>Vanilla reaches this method from {@code AssignProfessionFromJobSite}, which sets the villager's
 * {@code JOB_SITE} memory before assigning the profession — the hook classifies on that. Everything
 * else that writes villager data (levelling up, curing, spawning) reaches it too, and is refused
 * there rather than here: keeping the rule out of the mixin is what lets it be tested without a
 * game (§S3.3).
 */
@Mixin(Villager.class)
abstract class VillagerMixin {
	@Inject(method = "setVillagerData", at = @At("HEAD"), require = 1)
	private void dwarfcraft$mintOnWorkstationClaim(VillagerData data, CallbackInfo callback) {
		WorkstationHook.onVillagerDataSet((Villager) (Object) this, data);
	}
}
