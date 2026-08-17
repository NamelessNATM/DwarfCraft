package com.dwarfcraft.client.mixin;

import com.dwarfcraft.client.screen.AbandonedCreation;
import com.dwarfcraft.sim.history.FoundingInProgress;
import com.mojang.blaze3d.systems.RenderSystem;

import net.minecraft.client.Minecraft;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.server.WorldStem;
import net.minecraft.server.packs.repository.PackRepository;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.storage.LevelStorageSource;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Optional;

/**
 * Makes the world-creation wait interruptible: pumps window events while a founding is running, and
 * leaves {@code doWorldLoad} when the player abandons one (§S3.2.4). If this silently stops
 * applying, the abort button on the loading screen can never be clicked and the founding cannot be
 * stopped, so the injection is {@code require = 1}.
 *
 * <p><b>Why a mixin</b> (mixins.md's three questions). There is no Fabric API for the world-load
 * wait — it is a bare {@code while} loop in {@code Minecraft}. An {@code @Accessor} cannot help,
 * because the problem is that a loop does not do something rather than that a field cannot be read.
 * And it cannot live in our own class: the loop is the client thread's only activity for the whole
 * of a founding, and nothing else runs on that thread to be given the work.
 *
 * <p><b>What vanilla does here.</b> {@code doWorldLoad} spins
 * {@code while (!singleplayerServer.isReady() || gui.overlay() != null)}, and each turn calls
 * {@code levelLoadingScreen.tick()}, then {@code renderFrame(false)}, then {@code runAllTasks()},
 * then {@code managedBlock}. <b>Nothing in that sequence polls window events.</b>
 * {@code RenderSystem.pollEvents()} is called from {@code Minecraft.run()} and from nowhere else in
 * the game, so for the entire duration of a world load the window renders and hears nothing: no
 * click, no key, no close. That is invisible when a world load is a second and a half. It is the
 * whole problem when it is a five-hundred-year founding that §S3.2.4 may re-roll from the top.
 *
 * <p>The injection is at the {@code LevelLoadingScreen.tick()} call, which is inside the loop and
 * occurs once in the method. It does nothing at all unless a founding is running, so an ordinary
 * world load — and every multiplayer join, which never reaches here — is untouched.
 *
 * <p><b>Cancelling is the only way out.</b> The loop's exit condition is {@code isReady()}, which
 * the server sets at the end of its first tick, and a server told to stop never gets there — so
 * halting the founding without leaving this method would hang the client permanently. The cancel
 * returns from {@code doWorldLoad} before the connection is ever made, which is what leaves the
 * client with nothing to disconnect from.
 */
@Mixin(Minecraft.class)
abstract class MinecraftWorldLoadMixin {
	@Shadow
	private IntegratedServer singleplayerServer;

	@Shadow
	private boolean isLocalServer;

	@Inject(method = "doWorldLoad",
			at = @At(value = "INVOKE",
					target = "Lnet/minecraft/client/gui/screens/LevelLoadingScreen;tick()V"),
			cancellable = true, require = 1)
	private void dwarfcraft$letTheFoundingBeAbandoned(
			LevelStorageSource.LevelStorageAccess access, PackRepository packs, WorldStem stem,
			Optional<GameRules> rules, boolean tracked, CallbackInfo callback) {
		if (!FoundingInProgress.founding()) {
			return;
		}

		// The one line that makes the loading screen a screen rather than a picture. Called on the
		// render thread, which is the thread that owns the window and the thread vanilla itself
		// polls from — this is the same call, made during the one wait vanilla forgot to make it in.
		RenderSystem.pollEvents();

		if (!FoundingInProgress.abortRequested()) {
			return;
		}

		// Taken and cleared before anything else can look: from here on the client has no
		// single-player server, which is what stops the title screen and everything behind it from
		// believing a world is open.
		Minecraft client = (Minecraft) (Object) this;
		IntegratedServer server = singleplayerServer;

		singleplayerServer = null;
		isLocalServer = false;

		AbandonedCreation.announce(client);
		callback.cancel();

		// Queued rather than run here, so that the client thread gets back to its own loop and draws
		// the message once before it spends the next second or two blocked on the server stopping.
		// Run inline, the player would click and watch the frozen screen they were trying to escape.
		client.execute(() -> AbandonedCreation.unwind(client, server, access, stem, rules));
	}
}
