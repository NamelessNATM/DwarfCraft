package com.dwarfcraft.client.mixin;

import com.dwarfcraft.client.screen.UnfoundedWorld;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.worldselection.WorldOpenFlows;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Refuses to open a save whose founding never completed (§S3.2.4, T2.6g). If this silently stops
 * applying, a world nobody founded opens and plays like any other, which is the hazard the marker
 * exists for, so the injection is {@code require = 1}.
 *
 * <p><b>Why a mixin</b> (mixins.md's three questions). There is no Fabric API event for a
 * single-player world being opened — the ones that exist fire on the server, which is already too
 * late: this refusal has to happen on the near side of {@code Minecraft.doWorldLoad}, whose wait has
 * no exit for a server that stops. An {@code @Accessor} is no help, because the problem is a decision
 * rather than an unreachable field. And it cannot live in our own class: {@code openWorld} is the
 * door, and nothing of ours is called before it.
 *
 * <p><b>What vanilla does here.</b> {@code openWorld(String, Runnable)} is four lines — set the
 * {@code selectWorld.data_read} message screen, {@code createWorldAccess(levelId)}, return if it came
 * back null, then {@code openWorldLoadLevelData(access, callback)}. The injection is at {@code HEAD},
 * which is the only point before the access is created, and creating one takes the session lock this
 * refusal is meant to leave untouched. The {@code Runnable} is the flow's own way back — vanilla
 * hands it down to {@code askForBackup} as the cancel action — so handing it to the alert screen
 * returns the player to the world list they clicked from.
 *
 * <p>It does nothing at all unless a marker is on disk, so every ordinary world opens untouched.
 */
@Mixin(WorldOpenFlows.class)
abstract class WorldOpenFlowsMixin {
	@Shadow
	@Final
	private Minecraft minecraft;

	@Inject(method = "openWorld", at = @At("HEAD"), cancellable = true, require = 1)
	private void dwarfcraft$refuseAWorldNobodyFounded(String levelId, Runnable back,
			CallbackInfo callback) {
		if (!UnfoundedWorld.refuses(minecraft, levelId)) {
			return;
		}

		UnfoundedWorld.refuse(minecraft, levelId, back);
		callback.cancel();
	}
}
