package com.dwarfcraft.command;

import com.dwarfcraft.DwarfCraft;
import com.dwarfcraft.sim.claim.Claim;
import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.journal.Acquisition;
import com.dwarfcraft.sim.journal.JournalData;
import com.dwarfcraft.sim.journal.JournalNote;
import com.dwarfcraft.sim.journal.JournalStorage;
import com.dwarfcraft.sim.knowledge.KnowledgeFlag;
import com.dwarfcraft.sim.knowledge.KnowledgeFlags;
import com.dwarfcraft.sim.knowledge.KnowledgeGrant;
import com.dwarfcraft.sim.time.WorldAgeStorage;
import com.mojang.brigadier.Command;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * {@code /dwarfcraft journal <figure>} — what one person has been told, and by whom.
 *
 * <p>The journal is the one part of §2 written for a player to read rather than for the simulation
 * to fold over, and until a screen exists this is the whole of it. It is also the only place the
 * distinction the store is built around is visible: <b>every line carries a source and a date, and
 * nothing carries a verdict.</b> Two entries disagreeing about the same subject are printed one
 * after the other in the order they were learned, with no ranking, no freshest-wins and no marker on
 * either — which is what the report has to look like if the weighing is the player's (§2.6).
 *
 * <p>Dates are the sources' own. A chronicle composed in 1043 reads <em>year 1043</em> whether it
 * was picked up yesterday or a century ago, because that is the number recency is judged by; the
 * year the reader came by it is not stored anywhere in the sim (§S12.4).
 *
 * <p><b>Read-only, like everything else in this package.</b> Writing a note is a write, so it is not
 * here and could not be — {@code ReadOnlyCommandTest} would fail on it. The door exists
 * ({@code JournalData.write}) and the thing that will call it is the player-facing journal, which
 * waits on a player having a {@link FigureId} at all.
 */
final class JournalCommand {
	private JournalCommand() {
	}

	static int run(CommandContext<CommandSourceStack> context) {
		CommandSourceStack source = context.getSource();
		String text = StringArgumentType.getString(context, "id");
		Optional<FigureId> figure = FigureIds.parse(text);

		// A typo is not an absence, the same distinction the other reports draw: text that does not
		// name a figure is a different fact from a figure nobody has ever told anything.
		if (figure.isEmpty()) {
			source.sendFailure(Component.literal("'" + text + "' is not a figure id; expected a uuid "
					+ "or the 'FIG:<uuid>' form logs and tooltips print"));
			return 0;
		}

		MinecraftServer server = source.getServer();
		int year = WorldAgeStorage.age(server).currentYear(source.getLevel().getGameTime());

		DwarfCraftCommand.send(source, report(JournalStorage.journals(server),
				DwarfCraft.knowledgeLoader().flags(), figure.get(), year));
		return Command.SINGLE_SUCCESS;
	}

	/**
	 * The report itself, over the store rather than over a server: nothing about rendering a journal
	 * needs one, and taking the data is what lets the no-verdict rule be asserted in a unit test
	 * rather than read off a screenshot.
	 */
	static List<String> report(JournalData journals, KnowledgeFlags tree, FigureId owner, int year) {
		List<Acquisition> entries = journals.entries(owner);
		List<JournalNote> notes = journals.notes(owner);

		List<String> lines = new ArrayList<>();
		lines.add("Journal — " + owner.display());
		lines.add("  it is year " + year + "; every date below is the source's own — the year of what "
				+ "is being asserted, not the year it was learned (§S12.4)");

		if (entries.isEmpty() && notes.isEmpty()) {
			lines.add("  nothing. Nobody has told this person anything and they have written nothing "
					+ "down, which is not a failed lookup");
			return List.copyOf(lines);
		}

		lines.add("");
		lines.add("Told (" + entries.size() + "), in the order it was learned:");

		if (entries.isEmpty()) {
			lines.add("  nothing yet");
		}

		for (Acquisition entry : entries) {
			lines.add("  year " + entry.asOf() + " — " + entry.source() + " " + said(entry, tree));
		}

		lines.add("");
		lines.add("Written down (" + notes.size() + "):");

		if (notes.isEmpty()) {
			lines.add("  nothing yet");
		}

		for (JournalNote note : notes) {
			lines.add("  year " + note.writtenYear() + " — " + note.text());
		}

		return List.copyOf(lines);
	}

	/** What the entry says, in the voice of the source: a book taught, a holder stated. */
	private static String said(Acquisition entry, KnowledgeFlags tree) {
		if (entry instanceof Acquisition.Taught taught) {
			return "taught " + flags(taught.taught(), tree);
		}

		Claim<?> claim = ((Acquisition.Asserted) entry).claim();
		return "said the " + claim.aspectId() + " of " + claim.about().display() + " is "
				+ claim.asserted();
	}

	/**
	 * The flags a reading granted, by name. A bit the tree no longer declares is printed as the bit
	 * it is rather than dropped: a pack that removed a flag left this reader knowing something
	 * nobody has a name for any more, which is a true statement about the save and a repair here
	 * would hide it (§2.5).
	 */
	private static String flags(List<KnowledgeGrant> granted, KnowledgeFlags tree) {
		List<String> named = new ArrayList<>();

		for (KnowledgeGrant grant : granted) {
			List<KnowledgeFlag> flags = tree.granted(grant);

			for (KnowledgeFlag flag : flags) {
				named.add(flag.id().toString());
			}

			int unnamed = Integer.bitCount(grant.mask()) - flags.size();

			if (unnamed > 0) {
				named.add(unnamed + " in " + grant.category().id() + " that nothing declares");
			}
		}

		return String.join(", ", named);
	}
}
