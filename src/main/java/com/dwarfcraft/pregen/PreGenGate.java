package com.dwarfcraft.pregen;

import com.dwarfcraft.DwarfCraft;
import com.dwarfcraft.registry.ModRegistries;
import com.dwarfcraft.sim.history.WorldFounding;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerLoginConnectionEvents;

import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;

import java.util.Objects;

/**
 * The lifecycle of an operator's pre-generation, and the door it holds shut while it runs (§A13).
 *
 * <p><b>An unfounded world does not admit players.</b> This is the whole of what "found a world
 * ahead of play" means as an enforced property rather than an intention: history is generated
 * server-side before anybody is in the world (§S7.1e), and the one moment that could be violated is
 * a dedicated server that has started but not yet been founded. Letting somebody in then would mean
 * either founding underneath them — minutes of frozen server with a client sat on "Joining world" —
 * or handing them a world with no Skeleton, no age and no history, which every store in the mod
 * throws on rather than answers.
 *
 * <p>The refusal names the command, because a server nobody can join and a server that will not say
 * why are the same server to whoever is trying to join it.
 *
 * <p><b>The founding is driven from the server tick.</b> That is what makes it interruptible, what
 * keeps the console answering, and what keeps a founding of tens of minutes from tripping the
 * watchdog — see {@link PreGeneration} for why a command cannot simply do the work.
 */
public final class PreGenGate {
	private PreGenGate() {
	}

	/** Registered once, at mod init. */
	public static void register() {
		ServerLifecycleEvents.SERVER_STARTED.register(PreGenGate::inviteOperator);
		ServerLifecycleEvents.SERVER_STOPPING.register(PreGenGate::stop);
		ServerTickEvents.END_SERVER_TICK.register(PreGenGate::tick);

		// Main thread: the login listener is ticked by the server connection list, not by netty, so
		// this reads the world's own record rather than a copy of it kept for the network's sake.
		ServerLoginConnectionEvents.QUERY_START.register((handler, server, sender, synchronizer) -> {
			if (WorldFounding.isFounded(server)) {
				return;
			}

			// Literal, not translatable: a joining client may not have the mod, and a raw
			// translation key is the least useful thing to hand somebody being turned away.
			handler.disconnect(Component.literal("This world has not been founded yet.\n"
					+ "An operator must run /dwarfcraft pregen from the server console."));
		});
	}

	/** The pre-generation running on {@code server}, or null. Server thread only. */
	public static PreGeneration running(MinecraftServer server) {
		Objects.requireNonNull(server, "server");
		return server.overworld().getAttached(ModRegistries.PRE_GENERATION);
	}

	/**
	 * Installs {@code founding} as the pre-generation this server is running. Server thread only,
	 * and only from the command that started it.
	 */
	static void begin(MinecraftServer server, PreGeneration founding) {
		server.overworld().setAttached(ModRegistries.PRE_GENERATION,
				Objects.requireNonNull(founding, "founding"));
	}

	/**
	 * Tells an operator what the server is waiting for, once, at start.
	 *
	 * <p>At {@code warn}, because an unfounded world is a server nobody can join, and a line about
	 * that at {@code info} is a line under a hundred other lines.
	 */
	private static void inviteOperator(MinecraftServer server) {
		if (!WorldFounding.heldForOperator(server)) {
			return;
		}

		DwarfCraft.LOGGER.warn("This world has not been founded. Players cannot join until it is.");
		DwarfCraft.LOGGER.warn("Run '/dwarfcraft pregen' to see what the current dials would build, "
				+ "or '/dwarfcraft pregen <size> <density> <years>' to price another world.");
	}

	private static void tick(MinecraftServer server) {
		PreGeneration founding = running(server);

		if (founding == null) {
			return;
		}

		founding.advance(server);

		if (founding.isFinished()) {
			server.overworld().removeAttached(ModRegistries.PRE_GENERATION);
		}
	}

	/**
	 * Stops a founding that is still running when the server does.
	 *
	 * <p>Nothing is salvaged and nothing is recorded: the world's age is written only by a founding
	 * that finished, so an interrupted one leaves a world that is still waiting to be founded and
	 * founds again, from the beginning, on the next start.
	 */
	private static void stop(MinecraftServer server) {
		PreGeneration founding = running(server);

		if (founding == null || founding.isFinished()) {
			return;
		}

		founding.close();
		server.overworld().removeAttached(ModRegistries.PRE_GENERATION);

		DwarfCraft.LOGGER.warn("The server is stopping during a founding: {} of {} scope-years had "
				+ "run. This world is still unfounded and will found again from the beginning.",
				founding.scopeYearsDone(), founding.totalScopeYears());
	}
}
