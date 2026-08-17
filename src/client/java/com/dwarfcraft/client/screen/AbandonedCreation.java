package com.dwarfcraft.client.screen;

import com.dwarfcraft.DwarfCraft;
import com.mojang.blaze3d.systems.RenderSystem;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import net.minecraft.client.gui.screens.worldselection.WorldCreationContext;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.server.WorldStem;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.storage.LevelStorageSource;

import java.io.IOException;
import java.util.Optional;
import java.util.concurrent.TimeUnit;

/**
 * Taking a world creation back (§S3.2.4): stop the server that was founding, delete the world it was
 * founding, and put the player back on the screen they set the dials on with the dials still on it.
 *
 * <h2>Why there is no vanilla path to copy</h2>
 *
 * <p>Because vanilla has nothing that takes this long. {@code Minecraft.doWorldLoad} starts the
 * integrated server and then spins the client thread until {@code isReady()}, and there is no other
 * way out of that loop — no cancel, no timeout, no escape key, and in 26.2 the loop does not poll
 * window events at all, so nothing the player does with the mouse or keyboard is even delivered. For
 * a world that starts in a second and a half that is a reasonable design. For a founding that runs
 * five hundred years across every civilized region, and which §S3.2.4 may re-roll from the top for
 * as long as the terrain refuses to seat anybody, it is a hang the player has to kill the game to
 * escape. The abort is therefore three separate things — pump the input, leave the loop, and undo
 * what the loop had already set up — and this is the third.
 *
 * <p><b>The world is deleted, and that is the point rather than a side effect.</b> What is on disk
 * at this moment is a level directory the create-world screen made seconds ago, holding a
 * {@code level.dat} of exactly the settings the player is on their way back to change, and an age
 * captured over years that did not all run. It is not a world; it is the wreck of the act being
 * cancelled. Leaving it would put an unplayable entry in the saves list and take the name the player
 * is about to re-use.
 *
 * <p><b>Nothing here decides anything about the simulation.</b> The founding stopped itself, on the
 * server, when it saw the abort at a year boundary. This only clears up after it.
 */
public final class AbandonedCreation {
	private AbandonedCreation() {
	}

	/**
	 * Says what is happening, before anything that blocks.
	 *
	 * <p>Separate from {@link #unwind} and called first, because stopping the server takes as long as
	 * it takes and the client thread is what does the waiting.
	 *
	 * <p><b>Shown, not merely set</b> (T2.6f). {@code setScreenAndShow} is vanilla's own set-and-draw:
	 * it sets the screen and renders one frame there and then, on this thread. Setting it and trusting
	 * the client to draw a frame before it reaches {@link #unwind} is a race against task ordering
	 * that this side loses — the queued unwind can be drained before the next frame, and then the
	 * first thing the player sees after clicking is the loading screen they were trying to leave,
	 * frozen for the length of the shutdown save.
	 */
	public static void announce(Minecraft client) {
		client.setScreenAndShow(new AbandoningWorld());
	}

	/**
	 * Halts {@code server}, deletes the level it was founding, and opens the world-creation screen
	 * with {@code stem}'s settings and {@code rules} restored.
	 *
	 * <p>Runs on the client thread, immediately after it has been let out of {@code doWorldLoad}, and
	 * blocks it while the server stops — which is what the player is being shown a message for. The
	 * caller has already cleared the client's own handles on the server; everything below this line
	 * is disk and screens.
	 *
	 * @param access the level the aborted creation opened. Already closed by the server's shutdown by
	 *        the time it is deleted, which is why the delete goes through a fresh access.
	 * @param rules the pending game rules {@code doWorldLoad} was handed — where all four sizing
	 *        dials live, and the reason this returns the player anywhere at all rather than to the
	 *        title screen
	 */
	public static void unwind(Minecraft client, IntegratedServer server,
			LevelStorageSource.LevelStorageAccess access, WorldStem stem,
			Optional<GameRules> rules) {
		stop(client, server);
		delete(client, access);
		reopen(client, stem, rules);
	}

	/**
	 * Waits for the founding's server to be gone, drawing the screen the whole time.
	 *
	 * <p>Everything after this needs the level's files closed and its session lock released, so the
	 * wait is not optional: the founding notices the abort at its next year boundary — measured at
	 * about two seconds — throws out of itself, and then the ordinary shutdown save runs. That last
	 * part was measured at 56 seconds after twelve seconds of a medium founding, and it is
	 * <em>ours</em>: vanilla's one {@code Saving chunks} line covers the level save, and what the
	 * level save writes is 87 MB of {@code data/dwarfcraft} ledgers for a directory that is deleted a
	 * second later (T2.6f). It scales with how far into the founding the abort landed rather than
	 * with the dials. Making it cheap is a change to persistence and is not this method's job; making
	 * it survivable is.
	 *
	 * <p><b>What is our business is that it used to be 56 seconds of nothing</b> (T2.6f).
	 * {@code halt(true)} joins the server thread, so the client thread sat inside a single call with
	 * no frame drawn and no window event answered; the compositor marked the window not responding,
	 * and a player who reads that as a crash and kills the game gets the husk this delete exists to
	 * prevent. So the join is unrolled into vanilla's own shape — the loop in
	 * {@code Minecraft.disconnect}, which halts without waiting and renders frames until the server
	 * thread is dead — with {@code pollEvents} added for the same reason
	 * {@link com.dwarfcraft.client.mixin.MinecraftWorldLoadMixin} adds it: vanilla's saves are short
	 * enough that nobody notices a window that has stopped answering, and this one is not.
	 *
	 * <p>{@code isShutdown()} is the server thread having ended, which is the same thing
	 * {@code halt(true)}'s join waited for, so nothing downstream is any less safe than it was.
	 */
	private static void stop(Minecraft client, IntegratedServer server) {
		long began = System.nanoTime();

		server.halt(false);

		while (!server.isShutdown()) {
			RenderSystem.pollEvents();
			client.renderFrame(false);
		}

		// Logged as one number because it is the number: this is the whole of what the player waits
		// through after the click, and every abort from here on records its own rather than leaving it
		// to be reconstructed from two vanilla timestamps.
		DwarfCraft.LOGGER.info("The abandoned world's server stopped in {}ms, nearly all of it the "
				+ "shutdown save of the history the founding had written (§S3.2.4)",
				TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - began));
	}

	/**
	 * Removes the level directory the abandoned creation made.
	 *
	 * <p>Through a fresh access rather than the one that was passed in: {@code stopServer} closes the
	 * server's access on its way out, and deleting needs a live session lock. This is how vanilla's
	 * own world-deletion works, on the same class.
	 *
	 * <p>A failure here is logged and survived. The player is going back to the creation screen
	 * either way, and a directory that could not be removed is a stray save rather than a reason to
	 * strand them.
	 */
	private static void delete(Minecraft client, LevelStorageSource.LevelStorageAccess access) {
		String levelId = access.getLevelId();

		try (LevelStorageSource.LevelStorageAccess fresh =
				client.getLevelSource().createAccess(levelId)) {
			fresh.deleteLevel();
			DwarfCraft.LOGGER.info("The abandoned world '{}' is deleted; it was never founded "
					+ "(§S3.2.4)", levelId);
		} catch (IOException failed) {
			DwarfCraft.LOGGER.error("The abandoned world '{}' could not be deleted. It is a partly "
					+ "founded world and must not be played; delete it by hand", levelId, failed);
		}
	}

	/**
	 * Opens the world-creation screen on the settings the abandoned world was going to be made with.
	 *
	 * <p><b>This is what the abort is <em>for</em>.</b> Sending the player to the title screen would
	 * make abandoning a founding cost them the seed, the name, the world type and the four sizing
	 * dials — so the choice would be between waiting out a hang and losing the settings that caused
	 * it, and nobody would abort. Vanilla's own Re-Create path takes a level's settings back into the
	 * creation screen, and that is exactly the shape needed here.
	 *
	 * <p>Game rules are set separately because {@code createFromExisting} does not carry them: in
	 * 26.2 the rules a new world is made with travel beside the level settings, as the
	 * {@code Optional<GameRules>} {@code doWorldLoad} takes, and that optional is where the world
	 * size, density, pre-history years and civilization count are.
	 *
	 * <p>If any of it fails the player still gets a screen. Losing the dials is bad; being left
	 * looking at nothing is worse.
	 */
	private static void reopen(Minecraft client, WorldStem stem, Optional<GameRules> rules) {
		try {
			LevelSettings settings = stem.worldDataAndGenSettings().data().getLevelSettings();

			CreateWorldScreen screen = CreateWorldScreen.createFromExisting(client,
					() -> client.setScreenAndShow(new TitleScreen()), settings,
					new WorldCreationContext(stem.worldDataAndGenSettings().genSettings(),
							stem.registries(), stem.dataPackResources(), settings.dataConfiguration()),
					null);

			rules.ifPresent(screen.getUiState()::setGameRules);
			client.setScreenAndShow(screen);
		} catch (RuntimeException failed) {
			DwarfCraft.LOGGER.error("The world-creation screen could not be reopened after the "
					+ "founding was abandoned; the settings are lost", failed);
			client.setScreenAndShow(new TitleScreen());
		}
	}
}
