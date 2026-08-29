package com.dwarfcraft.command;

import com.dwarfcraft.DwarfCraft;
import com.dwarfcraft.sim.figure.FigureLedger;
import com.dwarfcraft.sim.figure.FigureLedgerStorage;
import com.dwarfcraft.sim.figure.FigureView;
import com.dwarfcraft.sim.history.Civilization;
import com.dwarfcraft.sim.history.FoundingOutcome;
import com.dwarfcraft.sim.history.FoundingOutcomeStorage;
import com.dwarfcraft.sim.history.Incumbency;
import com.dwarfcraft.sim.history.Reign;
import com.dwarfcraft.sim.history.Span;
import com.dwarfcraft.sim.history.WorldHistory;
import com.dwarfcraft.sim.history.WorldHistoryStorage;
import com.dwarfcraft.sim.id.CivId;
import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.SiteId;
import com.dwarfcraft.sim.name.EnglishRenderer;
import com.dwarfcraft.sim.name.Name;
import com.dwarfcraft.sim.name.NativeRenderer;
import com.dwarfcraft.sim.region.RegionStorage;
import com.dwarfcraft.sim.site.EntitySiteLink;
import com.dwarfcraft.sim.site.Site;
import com.dwarfcraft.sim.site.SiteData;
import com.dwarfcraft.sim.site.SiteLinkFlag;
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

		DwarfCraftCommand.send(source, report(WorldHistoryStorage.history(server),
				FigureLedgerStorage.ledger(server, REFUSES_TO_LOAD), SiteStorage.sites(server),
				FoundingOutcomeStorage.of(server), Naming.shipped(), year,
				WorldAgeStorage.currentYear(source.getLevel())));
		return Command.SINGLE_SUCCESS;
	}

	/**
	 * The report itself, over the four stores it reads and nothing else.
	 *
	 * <p>Package-private and taking data rather than a {@link CommandSourceStack}, for the reason
	 * {@code ClaimsCommand.report} is: <b>the states this prints are the ones no world reaches on
	 * purpose</b> — a civilization with every link archived, a settlement whose builders were never
	 * written down — and a report that can only be exercised by founding a world and waiting for one
	 * is a report nothing checks. Every renderer is handed in, so this touches no static loader and
	 * no server.
	 *
	 * @param now the world's own year, which is what tells a year in the future from one that was
	 *     simulated. Passed rather than read, because the caller has the level and this does not
	 */
	static List<String> report(WorldHistory history, FigureLedger ledger, SiteData sites,
			Optional<FoundingOutcome> founding, Naming naming, int year, int now) {
		List<Civilization> standing = history.civilizationsIn(year);
		List<String> lines = new ArrayList<>();

		lines.add("Civilizations in year " + year + " — " + standing.size() + " standing of "
				+ history.civilizations().size() + " ever recorded");

		// What the world started with, said before the roster rather than left to be inferred from
		// it. "Ever recorded" is a count of what exists; a world that asked for twelve and seated
		// nine looks exactly like a world that asked for nine, and nothing else in the game can tell
		// a player which one they are in (D11).
		founding.filter(FoundingOutcome::fellShort)
				.ifPresent(outcome -> lines.add("  Its founding seated " + outcome.describe() + "."));

		// A year the world has not reached is answerable and is not a forecast: an open span reads as
		// true forever, so "still standing in year 99999" is a statement about a record with no end
		// date on it. Said out loud, because the report is otherwise indistinguishable from one about
		// a year that was actually simulated.
		if (year > now) {
			lines.add("  Year " + year + " is beyond this world's year " + now + ". What follows is "
					+ "what the records say, not a simulation of the years between: anything with no "
					+ "end date on it reads as true in every year after the one it began in.");
		}

		if (standing.isEmpty()) {
			lines.addAll(nobodyStood(history, year));
		} else {
			for (Civilization civilization : standing) {
				lines.addAll(civ(history, ledger, sites, naming, civilization, year));
			}

			lines.add("Any id above can be pasted into /dwarfcraft figure.");
		}

		return List.copyOf(lines);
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
			Naming naming, Civilization civilization, int year) {
		List<String> lines = new ArrayList<>();
		lines.add("  " + naming.own(civilization.name()) + " ("
				+ naming.english(civilization.name()) + ")");
		lines.add("    id: " + civilization.id().display());
		lines.add("    people: " + civilization.race() + ", template " + civilization.template());
		lines.add("    seat: " + seat(sites, naming, civilization));
		lines.addAll(ties(history, sites, naming, civilization));
		lines.add("    stood: " + stood(civilization.span(), "still standing", "fell"));
		lines.add("    ruler: " + ruler(history, ledger, naming, civilization, year));
		lines.add("    roster: " + roster(history, ledger, civilization));
		lines.addAll(offices(history, ledger, naming, civilization, year));
		return lines;
	}

	/**
	 * How many people this civilization has ever named and how many of them are still alive — the
	 * predicate §S3.6.1 dissolves on, printed as the two numbers it is made of.
	 *
	 * <p><b>This is the line that makes the founder cohort inspectable</b> (§59.7). A founding names
	 * ten and nine of them hold no office and no reign, so before F2.9's membership links every one
	 * of them was invisible to this report and to everything else that reads the world — which is
	 * the state §S3.6.2's legibility rule exists to forbid.
	 *
	 * <p><b>The living count is the dissolution predicate said out loud, and that is deliberate.</b>
	 * A player looking at a civilization that is about to fall should be able to see why: not "it
	 * fell", but "one of its ten is left". A count that disagreed with {@link Dissolution} would be a
	 * report of a rule rather than a reading of it, so both come off {@code rosterOf}.
	 *
	 * <p>Takes no year, for the reason the roster takes none: membership is cumulative and keeps its
	 * dead, so "who has this civilization ever named" is not a question about a year.
	 */
	private static String roster(WorldHistory history, FigureLedger ledger,
			Civilization civilization) {
		List<FigureId> named = history.rosterOf(civilization.id());

		if (named.isEmpty()) {
			return "nobody. A civilization whose record names no one dissolves the moment it is "
					+ "asked, so this is a record written without a founding behind it (§S3.6.1)";
		}

		int living = 0;

		for (FigureId member : named) {
			if (ledger.resolve(member).filter(view -> !view.isDead()).isPresent()) {
				living++;
			}
		}

		return named.size() + " named, " + living + " still alive"
				+ (living == 0 ? " — this civilization dissolves on the next pass (§S3.6.1)" : "");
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
	 * <p><b>Seatless is two answers, and the archive word is what tells them apart</b> (§59.13). A
	 * civilization that never had a capital and one whose capital was sacked are different worlds,
	 * and {@link com.dwarfcraft.sim.site.SiteLinks#seatOf} answers both with the same empty; the
	 * second question — has it ever been seated — is
	 * {@link com.dwarfcraft.sim.site.SiteLinks#everSeatedAt}, which is why the link book keeps a word
	 * per link rather than deleting.
	 *
	 * <p>The seat is not dated the way the rest of this report is, and that is a real limit stated
	 * rather than hidden: a link's archive word says the bit was once held but not in which year, so
	 * this answers where the capital is <em>now</em> even under a year argument, and a lapsed one
	 * cannot say when it lapsed. The date arrives when a link gets one.
	 */
	private static String seat(SiteData sites, Naming naming, Civilization civilization) {
		Optional<SiteId> where = sites.links().seatOf(civilization.id());

		if (where.isPresent()) {
			return settlement(sites, naming, where.get());
		}

		List<SiteId> former = sites.links().everSeatedAt(civilization.id());

		if (former.isEmpty()) {
			return "none, and never any — this civilization has held no capital at any time. Nothing "
					+ "requires one, and a nomadic or unfounded civilization is exactly this (D14)";
		}

		return "none now — the seat lapsed. It was last stamped on "
				+ list(former.stream().map(site -> settlement(sites, naming, site)).toList())
				+ ", whose link still carries the capital bit in its archive word (§59.13)";
	}

	/**
	 * Every settlement this civilization is tied to, live and lapsed, and what each tie means.
	 *
	 * <p><b>Sitelessness is the state this block exists to print</b>, and it is three states rather
	 * than one: a civilization tied to nothing, one whose ties have all lapsed, and one holding land
	 * it still stands on. A report that showed only the live ties would render the first two
	 * identically, which is the defect §S3.6.2 forbids — a correct state no reader can express — and
	 * it would also be the only reader in the tree of the archive word the link book pays a word per
	 * link to keep (§59.13).
	 *
	 * <p><b>Not the same question as the seat, and not the same as ownership.</b> The capital is one
	 * bit on one of these links (D14); who <em>holds</em> a site is
	 * {@link com.dwarfcraft.sim.site.SiteLinks#holders}, and at year 1 the holder is the site's
	 * government rather than the civilization that founded it (§S3.5) — so a civilization's own ties
	 * are its land-holding and its seat, and printing them as ownership would name the wrong entity.
	 * What each tie means is therefore printed as the flags it is, live ones and archived ones apart.
	 */
	private static List<String> ties(WorldHistory history, SiteData sites, Naming naming,
			Civilization civilization) {
		List<EntitySiteLink> links = sites.links().of(civilization.id());

		if (links.isEmpty()) {
			return List.of("    sites: none — this civilization is tied to no settlement. Links are "
					+ "never deleted, so no tie means none was ever made rather than that one lapsed "
					+ "(§59.13)");
		}

		int live = 0;

		for (EntitySiteLink link : links) {
			if (!link.flags().isEmpty()) {
				live++;
			}
		}

		List<String> lines = new ArrayList<>(links.size() + 1);
		lines.add("    sites: " + links.size() + " tied, " + live + " still meaning anything");

		for (EntitySiteLink link : links) {
			lines.add("      " + settlement(sites, naming, link.site()) + " — " + meaning(link)
					+ "; " + builder(history, naming, sites, link.site()));
		}

		return List.copyOf(lines);
	}

	/** What a tie means now and what it used to, with neither reading as the other (§59.13). */
	private static String meaning(EntitySiteLink link) {
		if (link.flags().isEmpty() && link.archived().isEmpty()) {
			return "nothing, and never anything: the link was minted and no caller ever gave it a "
					+ "meaning, which is what a " + link.type().getSerializedName() + " tie is (§59.9)";
		}

		String archived = "once " + list(link.archived().stream()
				.map(SiteLinkFlag::getSerializedName).toList());

		if (link.flags().isEmpty()) {
			return "nothing now, " + archived + ". The link is kept rather than deleted, so who once "
					+ "held this stays answerable (§59.13)";
		}

		return list(link.flags().stream().map(SiteLinkFlag::getSerializedName).toList())
				+ (link.archived().isEmpty() ? "" : ", and " + archived);
	}

	/**
	 * Who built a settlement, which is provenance and not ownership — permanently true, and true of
	 * a site its builders lost centuries ago (§59.4, D12).
	 *
	 * <p><b>A site with no maker says so in words.</b> The field is absent on seven of DF's creators
	 * and on anything the world did not found on purpose, so a blank here would be a reader failing
	 * to look rather than a settlement nobody built — and {@link Site#maker} carries the rule that
	 * everything reading a site has to render without it.
	 */
	private static String builder(WorldHistory history, Naming naming, SiteData sites, SiteId id) {
		Optional<Site> site = sites.site(id);

		if (site.isEmpty()) {
			return "nothing is recorded about who built it";
		}

		Optional<CivId> maker = site.get().maker();

		if (maker.isEmpty()) {
			return "no builder recorded, which is an ordinary state rather than a lost field: a site "
					+ "may stand without anyone having written down who raised it (§59.4)";
		}

		return "built by " + history.civilization(maker.get())
				.map(built -> naming.english(built.name()) + " " + maker.get().display())
				.orElse(maker.get().display() + " — nothing recorded under this id");
	}

	/**
	 * A settlement named and placed, or the id alone where the world has no record under it. The
	 * second is reachable from a link, because a link names a site rather than holding one.
	 */
	private static String settlement(SiteData sites, Naming naming, SiteId id) {
		Optional<Site> site = sites.site(id);

		if (site.isEmpty()) {
			return id.display() + " — no settlement recorded under this id";
		}

		Name name = site.get().name();
		return naming.own(name) + " (" + naming.english(name) + "), " + site.get().type()
				+ " at region " + site.get().position().x() + "," + site.get().position().z();
	}

	/** A list of things said as one, and an empty one said as "nothing" rather than as a blank. */
	private static String list(List<String> items) {
		return items.isEmpty() ? "nothing" : String.join(", ", items);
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
	private static String ruler(WorldHistory history, FigureLedger ledger, Naming naming,
			Civilization civilization, int year) {
		Optional<Reign> reign = history.rulerOf(civilization.id(), year);

		if (reign.isEmpty()) {
			return "none — the throne was vacant in year " + year + ", which is an interregnum and "
					+ "not a missing record (§S3.6.1a)";
		}

		return figure(ledger, naming, reign.get().ruler()) + ", reigned "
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
	private static List<String> offices(WorldHistory history, FigureLedger ledger, Naming naming,
			Civilization civilization, int year) {
		List<Incumbency> filled = history.officesOf(civilization.id(), year);

		if (filled.isEmpty()) {
			return List.of("    offices: none filled in year " + year);
		}

		List<String> lines = new ArrayList<>(filled.size() + 1);
		lines.add("    offices filled: " + filled.size());

		for (Incumbency office : filled) {
			lines.add("      " + office.position() + " — " + figure(ledger, naming, office.holder())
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
	private static String figure(FigureLedger ledger, Naming naming, FigureId id) {
		Optional<FigureView> view = ledger.resolve(id);

		if (view.isEmpty()) {
			return id.display() + " — nothing recorded under this id";
		}

		return id.display() + " — " + naming.english(view.get().name())
				+ (view.get().isStripped() ? " (tombstone)" : "");
	}

	/**
	 * The two renderers this report prints a name in, held together because every line that names
	 * anything wants both — a name in its own tongue, the way {@code /dwarfcraft figure} and
	 * {@code region} print one, and the same name in English.
	 *
	 * <p><b>Handed in rather than read from the static loaders</b>, which is what lets the report be
	 * asked a question outside a running game: the loaders throw before mod initialisation, so a
	 * report reaching them directly could only ever be exercised by a world.
	 */
	record Naming(NativeRenderer inTongue, EnglishRenderer inEnglish) {
		/** The renderers over the packs the running game loaded. Throws outside a loaded game. */
		static Naming shipped() {
			return new Naming(
					new NativeRenderer(DwarfCraft.grammarLoader().grammar(),
							DwarfCraft.languageLoader().languages(),
							DwarfCraft.lexiconLoader().lexicon()),
					new EnglishRenderer(DwarfCraft.grammarLoader().grammar(),
							DwarfCraft.lexiconLoader().lexicon()));
		}

		String own(Name name) {
			return inTongue.render(name);
		}

		String english(Name name) {
			return inEnglish.render(name);
		}
	}
}
