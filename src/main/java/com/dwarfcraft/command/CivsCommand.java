package com.dwarfcraft.command;

import com.dwarfcraft.DwarfCraft;
import com.dwarfcraft.sim.figure.FigureLedger;
import com.dwarfcraft.sim.figure.FigureLedgerStorage;
import com.dwarfcraft.sim.figure.FigureView;
import com.dwarfcraft.sim.history.Civilization;
import com.dwarfcraft.sim.history.Incumbency;
import com.dwarfcraft.sim.history.Reign;
import com.dwarfcraft.sim.history.Span;
import com.dwarfcraft.sim.history.WorldHistory;
import com.dwarfcraft.sim.history.WorldHistoryStorage;
import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.name.EnglishRenderer;
import com.dwarfcraft.sim.name.Name;
import com.dwarfcraft.sim.name.NativeRenderer;
import com.dwarfcraft.sim.region.RegionStorage;
import com.dwarfcraft.sim.site.Site;
import com.dwarfcraft.sim.site.SiteData;
import com.dwarfcraft.sim.site.SiteStorage;
import com.dwarfcraft.sim.time.WorldAgeStorage;
import com.mojang.brigadier.Command;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.context.CommandContext;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.MinecraftServer;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;

/**
 * {@code /dwarfcraft civs [year]} — which civilizations stood, who ruled them, and which of their
 * offices were filled.
 *
 * <p><b>This is the first thing that makes a civilization visible to a player rather than to a
 * test.</b> Founding seats rulers, stamps territory and dissolves civilizations, and until this
 * command none of it could be looked at from inside a world: {@link RegionCommand} names the
 * claimants of one region and stops, no report printed a roster, a ruler or a reign, and every id
 * is a hash nobody can derive by hand. The simulation was correct in the tree and invisible the
 * moment a person looked at it, which is the same defect as a screen that shows the wrong number.
 *
 * <p><b>It takes a year, and that is not a convenience</b> (§A8.2, §S3.6.1a). Standing, ruling and
 * holding office are all dated queries, so a report of the present cannot see a civilization that
 * fell — which is most of the ones a long world ever had. The year argument is what turns this from
 * a census into a history; asked about year 40 it answers as of year 40, including for civilizations
 * that had already ended by the time anyone typed it.
 *
 * <p><b>Every id prints in the display form the other subcommands parse</b> ({@link FigureIds}), so
 * a ruler here is a copy-paste into {@code /dwarfcraft figure} rather than a dead end.
 */
final class CivsCommand {
	/**
	 * Resolving a ruler's name must never load a region (§S2.3), and the ledger's read path takes a
	 * {@link RegionStorage} to prove it — so this hands it one that fails on contact, for the reason
	 * {@code FigureCommand} does. Nothing here can reach it: the debit is called only from the mint,
	 * and there is no mint anywhere in this package.
	 */
	private static final RegionStorage REFUSES_TO_LOAD = (site, race) -> {
		throw new IllegalStateException("/dwarfcraft civs reached region storage; naming a ruler must "
				+ "never load a region (§S2.3), and this command mints nothing (§S3.2)");
	};

	private CivsCommand() {
	}

	/** The world as it is now. */
	static int run(CommandContext<CommandSourceStack> context) {
		return report(context, WorldAgeStorage.currentYear(context.getSource().getLevel()));
	}

	/** The world as it was in the year asked about, which is the same question with an argument. */
	static int inYear(CommandContext<CommandSourceStack> context) {
		return report(context, IntegerArgumentType.getInteger(context, "year"));
	}

	private static int report(CommandContext<CommandSourceStack> context, int year) {
		CommandSourceStack source = context.getSource();
		MinecraftServer server = source.getServer();
		WorldHistory history = WorldHistoryStorage.history(server);
		FigureLedger ledger = FigureLedgerStorage.ledger(server, REFUSES_TO_LOAD);
		SiteData sites = SiteStorage.sites(server);

		List<Civilization> standing = history.civilizationsIn(year);
		List<String> lines = new ArrayList<>();

		lines.add("Civilizations in year " + year + " — " + standing.size() + " standing of "
				+ history.civilizations().size() + " ever recorded");

		// A year the world has not reached is answerable and is not a forecast: an open span reads as
		// true forever, so "still standing in year 99999" is a statement about a record with no end
		// date on it. Said out loud, because the report is otherwise indistinguishable from one about
		// a year that was actually simulated.
		int now = WorldAgeStorage.currentYear(source.getLevel());

		if (year > now) {
			lines.add("  Year " + year + " is beyond this world's year " + now + ". What follows is "
					+ "what the records say, not a simulation of the years between: anything with no "
					+ "end date on it reads as true in every year after the one it began in.");
		}

		if (standing.isEmpty()) {
			lines.addAll(nobodyStood(history, year));
		} else {
			for (Civilization civilization : standing) {
				lines.addAll(civ(history, ledger, sites, civilization, year));
			}

			lines.add("Any id above can be pasted into /dwarfcraft figure.");
		}

		DwarfCraftCommand.send(source, lines);
		return Command.SINGLE_SUCCESS;
	}

	/**
	 * A year with nobody in it, answered with the years that do have somebody. An empty report is a
	 * true answer to the wrong year far more often than it is a world with no history, and a bare
	 * "none" cannot tell the two apart for the person reading it.
	 *
	 * <p>The facts are stated and the year is not diagnosed. History has gaps at both ends and in the
	 * middle — a year after every early civilization fell and before a later one was founded is
	 * nobody's year and nothing is wrong with it — so a line explaining <em>why</em> this year is
	 * empty would be guessing at which of those cases it is.
	 */
	private static List<String> nobodyStood(WorldHistory history, int year) {
		if (history.civilizations().isEmpty()) {
			return List.of("  No civilization has ever been recorded. A world founded with the "
					+ "civilization dial at zero is one of these, and so is a world whose founding "
					+ "has not run yet (§S3.2.4).");
		}

		int firstFounding = Integer.MAX_VALUE;
		int lastFounding = Integer.MIN_VALUE;
		int lastFall = Integer.MIN_VALUE;
		int open = 0;

		for (Civilization civilization : history.civilizations()) {
			Span span = civilization.span();
			firstFounding = Math.min(firstFounding, span.from());
			lastFounding = Math.max(lastFounding, span.from());

			if (span.until().isPresent()) {
				lastFall = Math.max(lastFall, span.until().getAsInt());
			} else {
				open++;
			}
		}

		List<String> lines = new ArrayList<>();
		lines.add("  Nobody stood in year " + year + ".");
		lines.add("  Foundings run from year " + firstFounding + " to year " + lastFounding
				+ (lastFall == Integer.MIN_VALUE
						? "; none has fallen"
						: "; the last fall was year " + lastFall)
				+ switch (open) {
					case 0 -> " and none still stands.";
					case 1 -> " and one still stands.";
					default -> " and " + open + " still stand.";
				});
		return List.copyOf(lines);
	}

	/** One civilization: what it is, how long it stood, who ruled it, and which seats were filled. */
	private static List<String> civ(WorldHistory history, FigureLedger ledger, SiteData sites,
			Civilization civilization, int year) {
		List<String> lines = new ArrayList<>();
		lines.add("  " + renderNative(civilization.name()) + " ("
				+ renderEnglish(civilization.name()) + ")");
		lines.add("    id: " + civilization.id().display());
		lines.add("    people: " + civilization.race() + ", template " + civilization.template());
		lines.add("    seat: " + seat(sites, civilization));
		lines.add("    stood: " + stood(civilization.span(), "still standing", "fell"));
		lines.add("    ruler: " + ruler(history, ledger, civilization, year));
		lines.addAll(offices(history, ledger, civilization, year));
		return lines;
	}

	/**
	 * Where this civilization is seated, which is the site its link carries the capital bit to
	 * (F1.1, D14).
	 *
	 * <p><b>Seatless is printed as an answer rather than as a blank</b>, because it is one: nothing
	 * requires a civilization to hold a capital, and a line reading "seat: —" is indistinguishable to
	 * the reader from a report that failed to look. §S3.6.2's legibility rule is the whole reason this
	 * command exists, and a state a player can be affected by — a civilization with no capital — has
	 * to say so in words.
	 *
	 * <p>The seat is not dated the way the rest of this report is, and that is a real limit stated
	 * rather than hidden: a link's archive word says the bit was once held but not in which year, so
	 * this answers where the capital is <em>now</em> even under a year argument. The date arrives when
	 * a link gets one.
	 */
	private static String seat(SiteData sites, Civilization civilization) {
		Optional<Site> seated = sites.links().seatOf(civilization.id()).flatMap(sites::site);

		if (seated.isEmpty()) {
			return "none — this civilization holds no capital. A founding gives one, so this is a "
					+ "civilization that has lost its seat or never had one (D14)";
		}

		Site site = seated.get();
		return renderNative(site.name()) + " (" + renderEnglish(site.name()) + "), "
				+ site.type() + " at region " + site.position().x() + "," + site.position().z();
	}

	/**
	 * A span as years a reader can compare against the year they asked about (§A8.1).
	 *
	 * <p><b>{@link Span#until} is exclusive and this line is not.</b> A civilization whose span ends
	 * in 21 stood through year 20 and did not stand in 21, so printing the stored number as the last
	 * year would be off by one everywhere it mattered — including beside a roster that correctly
	 * lists it as standing in year 20. The conversion is done here, once, and both numbers are shown
	 * so that neither reading is available.
	 */
	private static String stood(Span span, String open, String closed) {
		OptionalInt until = span.until();

		if (until.isEmpty()) {
			return "year " + span.from() + " onward (" + open + ")";
		}

		return "years " + span.from() + "–" + (until.getAsInt() - 1)
				+ " (" + closed + " in year " + until.getAsInt() + ")";
	}

	/**
	 * Who ruled in the year asked about. An interregnum is an ordinary answer and is printed as one
	 * (§S3.6.1a): a civilization between rulers is not a broken record, and saying so is the
	 * difference between a report and a puzzle.
	 */
	private static String ruler(WorldHistory history, FigureLedger ledger,
			Civilization civilization, int year) {
		Optional<Reign> reign = history.rulerOf(civilization.id(), year);

		if (reign.isEmpty()) {
			return "none — the throne was vacant in year " + year + ", which is an interregnum and "
					+ "not a missing record (§S3.6.1a)";
		}

		return figure(ledger, reign.get().ruler()) + ", reigned "
				+ stood(reign.get().span(), "still reigning", "ended");
	}

	/**
	 * The filled seats, which include the throne the reign above names. Both are printed because they
	 * are two records: a reign is who ruled and an incumbency is which office they sat in, and a
	 * founding that wrote one without the other is exactly the failure a report showing only one of
	 * them would hide (§S3.1, §S3.2).
	 *
	 * <p>Vacant offices are absent rather than listed, because a vacancy is the absence of a record —
	 * the roster of seats a civilization could fill lives on its template, not here.
	 */
	private static List<String> offices(WorldHistory history, FigureLedger ledger,
			Civilization civilization, int year) {
		List<Incumbency> filled = history.officesOf(civilization.id(), year);

		if (filled.isEmpty()) {
			return List.of("    offices: none filled in year " + year);
		}

		List<String> lines = new ArrayList<>(filled.size() + 1);
		lines.add("    offices filled: " + filled.size());

		for (Incumbency office : filled) {
			lines.add("      " + office.position() + " — " + figure(ledger, office.holder())
					+ ", held " + stood(office.span(), "still held", "vacated")
					+ ", link strength " + office.strength());
		}

		return List.copyOf(lines);
	}

	/**
	 * A figure as an id and, if the ledger still remembers them, a name. The id comes first and is
	 * never omitted: it is what the other subcommands take, and a ruler resolving to nothing is a
	 * true answer about a stripped or unrecorded record rather than a reason to print less (§S2.3).
	 */
	private static String figure(FigureLedger ledger, FigureId id) {
		Optional<FigureView> view = ledger.resolve(id);

		if (view.isEmpty()) {
			return id.display() + " — nothing recorded under this id";
		}

		return id.display() + " — " + renderEnglish(view.get().name())
				+ (view.get().isStripped() ? " (tombstone)" : "");
	}

	/** A name in its own tongue, the way {@code /dwarfcraft figure} and {@code region} print one. */
	private static String renderNative(Name name) {
		return new NativeRenderer(DwarfCraft.grammarLoader().grammar(),
				DwarfCraft.languageLoader().languages(),
				DwarfCraft.lexiconLoader().lexicon()).render(name);
	}

	private static String renderEnglish(Name name) {
		return new EnglishRenderer(DwarfCraft.grammarLoader().grammar(),
				DwarfCraft.lexiconLoader().lexicon()).render(name);
	}
}
