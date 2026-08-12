package com.dwarfcraft.command;

import com.dwarfcraft.sim.id.IdKind;
import com.dwarfcraft.sim.id.WorkId;
import com.dwarfcraft.sim.time.WorldAgeStorage;
import com.dwarfcraft.sim.work.ContentLedger;
import com.dwarfcraft.sim.work.ContentLedgerStorage;
import com.dwarfcraft.sim.work.ContentRedaction;
import com.dwarfcraft.sim.work.CopyLedgerStorage;
import com.mojang.brigadier.Command;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;

import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

/**
 * {@code /dwarfcraft content remove} — the one administrative write in this package (§2.7).
 *
 * <p><b>Why it is a write, and why it is here anyway.</b> Every other subcommand reads, and
 * {@code ReadOnlyCommandTest} is what keeps it that way; this one exists because §2.7's griefing
 * answer is a removal an operator can actually perform, and a server that can only remove books by
 * confiscating them one at a time does not have the answer. The removal acts on the <em>content
 * record</em>, so it reaches every copy at once — including copies in unloaded chunks, in chests
 * nobody has opened, and in the inventory of a player who is offline — because a physical book
 * carries ids and resolves them at the moment it is read (§2.1). Nothing sweeps the world.
 *
 * <p><b>Gated one level above the reports.</b> They are permission level 2 because reading state
 * cannot break a save; this deletes a record permanently and is level 3.
 *
 * <p><b>It does not delete the fact that a removal happened.</b> What stays is a
 * {@link ContentRedaction} — the id, the hand, the two years — so the removal is auditable and the
 * id can never be written again. Copy events stay too: they record acts that happened, and are
 * never pruned (§1.9).
 */
final class ContentCommand {
	private ContentCommand() {
	}

	/**
	 * Removes the record an admin named, and reports what it was — the byline included, because the
	 * most common reason to run this is a work by somebody in particular and the operator should see
	 * the ledger agreeing with them before it is gone.
	 */
	static int remove(CommandContext<CommandSourceStack> context) {
		CommandSourceStack source = context.getSource();
		MinecraftServer server = source.getServer();

		Optional<WorkId> parsed = parse(StringArgumentType.getString(context, "id"));

		if (parsed.isEmpty()) {
			source.sendFailure(Component.literal("Not a work id. Expected a uuid, optionally prefixed "
					+ IdKind.WORK.prefix() + ":"));
			return 0;
		}

		WorkId work = parsed.get();
		ContentLedger content = ContentLedgerStorage.ledger(server);

		// Read before the removal: afterwards the count is zero by construction, and how far the work
		// had already spread is the number that says what the removal actually undid.
		int copies = CopyLedgerStorage.ledger(server).copies(work);
		int year = WorldAgeStorage.age(server).currentYear(source.getLevel().getGameTime());

		Optional<ContentRedaction> removed = content.remove(work, year);

		if (removed.isEmpty()) {
			// Two different facts said as one line on purpose: an id nothing was ever recorded under
			// and an id an operator already removed are both "there is nothing here to remove", and
			// the second says so with the year attached.
			String already = content.redaction(work)
					.map(redaction -> " It was removed in year " + redaction.removedYear() + ".")
					.orElse("");
			source.sendFailure(Component.literal("No work is recorded as " + work.display() + "."
					+ already));
			return 0;
		}

		ContentRedaction redaction = removed.get();

		// Broadcast to the other operators, unlike every report in this package: this one changed the
		// world, and a permanent removal is exactly the kind of act a co-admin should not have to
		// reconstruct from a log file.
		source.sendSuccess(() -> Component.literal("Removed work " + work.display()
				+ " (composed " + redaction.composedYear() + " by "
				+ redaction.author().map(author -> author.display()).orElse("nobody recorded")
				+ ", " + copies + (copies == 1 ? " copy" : " copies") + " in the world)."
				+ " Every copy of it is now an untitled work by an unknown hand."), true);

		return Command.SINGLE_SUCCESS;
	}

	/**
	 * The id an admin typed, accepting both the raw uuid and the {@code WRK:} display form. Same
	 * shape as {@link FigureIds#parse}, and an absence means a typo rather than an unknown work.
	 */
	private static Optional<WorkId> parse(String text) {
		String trimmed = text.trim();
		String prefix = IdKind.WORK.prefix().toLowerCase(Locale.ROOT) + ":";

		if (trimmed.toLowerCase(Locale.ROOT).startsWith(prefix)) {
			trimmed = trimmed.substring(prefix.length()).trim();
		}

		try {
			return Optional.of(WorkId.fromUuid(UUID.fromString(trimmed)));
		} catch (IllegalArgumentException notAUuid) {
			return Optional.empty();
		}
	}
}
