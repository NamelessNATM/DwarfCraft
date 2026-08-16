package com.dwarfcraft.sim.artifact;

import com.dwarfcraft.sim.time.WorldAgeStorage;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import java.util.Objects;

/**
 * The one live transformation the world has: a player taking an upgraded item off a smithing table
 * (Artifacts §8.2).
 *
 * <p><b>The rule is not in the mixin, for {@code WorkstationHook}'s reason</b> — a mixin cannot be
 * tested without a game, and everything decided here is decidable from two stacks and a year.
 *
 * <p><b>The name reaches the result whether or not this runs, and that is the trap this file
 * exists for.</b> A smithing transform assembles its result by applying the base stack's whole
 * component patch to the recipe's template, so vanilla carries the artifact reference across on its
 * own. What vanilla cannot do is rewrite the record: without this hook a named diamond sword would
 * come off the table as a netherite sword the ledger still describes as a diamond one, and every
 * later reader — a tooltip, a rumour, a book — would say the wrong thing while nothing anywhere
 * threw. <b>The failure mode of a missing hook here is a quiet lie rather than a lost name</b>,
 * which is why the mixin injects with {@code require = 1}.
 *
 * <p><b>It cannot ask whether the item is named</b>, and that is deliberate rather than awkward: §1
 * gives one file the right to name the flag, so this hands both stacks to {@link ArtifactMint} and
 * lets the door answer. An ordinary upgrade — which is nearly all of them — leaves through the
 * mint's first line.
 *
 * <p><b>Trims, repairs and re-enchants pass through unchanged</b> without needing to be excluded
 * here. They produce the same form they consumed, and the door files nothing for a form that did not
 * change (§8.2). This is the same posture the rest of the mod takes about special cases: the
 * distinction falls out of what the objects are, rather than out of a list of recipes somebody
 * remembered to write down.
 */
public final class SmithingHook {
	private SmithingHook() {
	}

	/**
	 * Called as the result leaves the table, with the base still in its slot.
	 *
	 * <p><b>Server-side only</b>, like everything that writes simulation state: the client renders a
	 * result it was sent and decides nothing about it.
	 *
	 * <p><b>A world with no captured age does nothing.</b> A transformation is a dated event, and a
	 * world nothing has written an age for has no year that is not invented — the same refusal
	 * {@code /dwarfcraft debug name} makes, and for the same reason. Nothing in such a world can be
	 * named either, so the silence costs a real object nothing.
	 */
	public static void onResultTaken(Player player, ItemStack base, ItemStack result) {
		Objects.requireNonNull(player, "player");
		Objects.requireNonNull(base, "base");
		Objects.requireNonNull(result, "result");

		if (!(player.level() instanceof ServerLevel level)) {
			return;
		}

		MinecraftServer server = level.getServer();

		if (!WorldAgeStorage.isCaptured(server)) {
			return;
		}

		ArtifactMint.transform(base, result, WorldAgeStorage.currentYear(level),
				ArtifactLedgerStorage.ledger(server));
	}
}
