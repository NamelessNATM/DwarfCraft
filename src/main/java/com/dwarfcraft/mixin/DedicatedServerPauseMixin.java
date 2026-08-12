package com.dwarfcraft.mixin;

import com.dwarfcraft.pregen.PreGenGate;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.dedicated.DedicatedServer;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Keeps an empty dedicated server ticking while it is founding its world (§A13). If this silently
 * stops applying, a founding started from the console stalls at zero the moment the empty-server
 * pause kicks in, and never resumes — which is the exact failure it was written to fix.
 *
 * <p><b>What vanilla does here.</b> {@code MinecraftServer.tickServer} counts ticks with nobody
 * connected, and once that passes {@code pauseWhenEmptySeconds()} it autosaves, ticks the network
 * and <em>returns</em> — skipping {@code tickChildren}, and with it every per-tick event a mod can
 * register. {@code pause-when-empty-seconds} defaults to 60. A founding runs when nobody is
 * connected, by construction: {@link PreGenGate} refuses logins until the world exists. So the
 * default configuration of the machine this feature targets pauses the founding roughly a minute in,
 * with the console still answering and nothing else moving.
 *
 * <p><b>Why a mixin</b> (mixins.md's three questions). There is no Fabric API for the empty-server
 * pause, and no event that fires while it is in effect. An {@code @Accessor} cannot help: the state
 * is vanilla's own {@code emptyTicks} counter, and resetting it every tick would need a tick we do
 * not get. And it cannot live in our own class — the decision is made inside {@code tickServer},
 * before anything of ours runs.
 *
 * <p>Narrow on purpose: it reports zero — "never pause" — only while a founding is actually
 * running, and hands back the operator's configured value the rest of the time, including on an
 * unfounded server that nobody has founded yet. A server idling at the invitation to found is idle
 * and should pause like any other.
 */
@Mixin(DedicatedServer.class)
abstract class DedicatedServerPauseMixin {
	@Inject(method = "pauseWhenEmptySeconds", at = @At("HEAD"), cancellable = true, require = 1)
	private void dwarfcraft$doNotPauseAFounding(CallbackInfoReturnable<Integer> callback) {
		if (PreGenGate.running((MinecraftServer) (Object) this) != null) {
			// Zero is vanilla's own "never": tickServer's guard is `if (seconds > 0)`.
			callback.setReturnValue(0);
		}
	}
}
