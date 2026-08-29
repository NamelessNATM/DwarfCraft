package com.dwarfcraft.command;

import com.dwarfcraft.DwarfCraft;
import com.dwarfcraft.sim.deity.Pantheon;
import com.dwarfcraft.sim.figure.Descent;
import com.dwarfcraft.sim.figure.Figure;
import com.dwarfcraft.sim.figure.FigureLedger;
import com.dwarfcraft.sim.figure.FigureLedgerStorage;
import com.dwarfcraft.sim.figure.FigureView;
import com.dwarfcraft.sim.figure.RelationLedgerStorage;
import com.dwarfcraft.sim.figure.Relationship;
import com.dwarfcraft.sim.figure.Tombstone;
import com.dwarfcraft.sim.history.FigureEntityLink;
import com.dwarfcraft.sim.history.Incumbency;
import com.dwarfcraft.sim.history.WorldHistory;
import com.dwarfcraft.sim.history.WorldHistoryStorage;
import com.dwarfcraft.sim.id.CivId;
import com.dwarfcraft.sim.id.DeityId;
import com.dwarfcraft.sim.id.EntityId;
import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.GovernmentId;
import com.dwarfcraft.sim.id.SiteId;
import com.dwarfcraft.sim.name.EnglishRenderer;
import com.dwarfcraft.sim.name.Grammar;
import com.dwarfcraft.sim.name.Name;
import com.dwarfcraft.sim.name.NativeRenderer;
import com.dwarfcraft.sim.personality.Facet;
import com.dwarfcraft.sim.personality.Personalities;
import com.dwarfcraft.sim.personality.Personality;
import com.dwarfcraft.sim.population.PopulationPoolData;
import com.dwarfcraft.sim.population.PopulationPoolStorage;
import com.dwarfcraft.sim.race.Race;
import com.dwarfcraft.sim.region.RegionPos;
import com.dwarfcraft.sim.region.RegionStateData;
import com.dwarfcraft.sim.region.RegionStateStorage;
import com.dwarfcraft.sim.region.RegionStorage;
import com.dwarfcraft.sim.region.RegionTables;
import com.dwarfcraft.sim.skeleton.SkeletonStorage;
import com.dwarfcraft.sim.time.WorldAgeStorage;
import com.mojang.brigadier.Command;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * {@code /dwarfcraft figure <id>} — everything the world will admit about one identity.
 *
 * <p><b>This subcommand is a direct check on §S2.3.</b> Resolution always succeeds and may return
 * less, so there are three outcomes here and none of them is an error: a full record, a stub, or
 * nothing recorded at all. An id no world ever minted prints as an id no world ever minted. If this
 * command ever fails on an unknown id, the resolve contract has been broken somewhere upstream, and
 * this is where that shows.
 *
 * <p>The report is assembled through {@link FigureView} first and widened only where the extra
 * fields genuinely exist — the same discipline every other caller is held to. What a stub cannot
 * answer is printed as not remembered rather than omitted, because a silently shorter report reads
 * as a figure with no profession rather than as a figure whose profession was stripped.
 */
final class FigureCommand {
	/**
	 * The ledger's read path must never reach region storage (§S2.3), so this command hands it one
	 * that fails on contact. Nothing here can call it: {@code debitPopulation} is reachable only
	 * from the mint, and there is no mint on any path in this package. If that ever stops being
	 * true, an admin typing {@code /dwarfcraft figure} finds out immediately rather than a player
	 * discovering it as a silently loaded region three commits later.
	 */
	private static final RegionStorage REFUSES_TO_LOAD = (site, race) -> {
		throw new IllegalStateException("/dwarfcraft figure reached region storage; resolving an id "
				+ "must never load a region (§S2.3), and this command mints nothing (§S3.2)");
	};

	private FigureCommand() {
	}

	static int run(CommandContext<CommandSourceStack> context) {
		CommandSourceStack source = context.getSource();
		String raw = StringArgumentType.getString(context, "id");
		Optional<FigureId> parsed = FigureIds.parse(raw);

		if (parsed.isEmpty()) {
			// A typo is not an absence. §S2.3 is about ids that resolve to less than a record, not
			// about text that is not an id, and answering both the same way would hide the typo.
			source.sendFailure(Component.literal("'" + raw.trim() + "' is not a figure id; expected "
					+ "a uuid, optionally prefixed with FIG:"));
			return 0;
		}

		FigureId id = parsed.get();
		MinecraftServer server = source.getServer();
		FigureLedger ledger = FigureLedgerStorage.ledger(server, REFUSES_TO_LOAD);
		Optional<FigureView> view = ledger.resolve(id);

		List<String> lines = new ArrayList<>();
		lines.add(id.display());
		lines.add("  record: " + record(view));
		lines.add("  origin: " + origin(source.getLevel(), id));
		lines.addAll(known(server, ledger, view, WorldAgeStorage.currentYear(source.getLevel())));

		DwarfCraftCommand.send(source, lines);
		return Command.SINGLE_SUCCESS;
	}

	private static String record(Optional<FigureView> view) {
		if (view.isEmpty()) {
			return "nothing recorded under this id";
		}

		return view.get().isStripped()
				? "tombstone — stripped to its stub, little is remembered (§S8.3)"
				: "full";
	}

	/**
	 * Which region minted this id and which of its figures they were. A search rather than a decode,
	 * so a miss says how far it looked: outside those bounds, "not found" is a statement about the
	 * search and not about the figure.
	 */
	private static String origin(ServerLevel level, FigureId id) {
		List<RegionPos> candidates = candidateRegions(level);
		Optional<FigureIds.Origin> found = FigureIds.locate(id, level.getSeed(), candidates);

		if (found.isPresent()) {
			FigureIds.Origin origin = found.get();
			return "region " + origin.region().x() + "," + origin.region().z()
					+ ", local ordinal " + origin.ordinal();
		}

		return "not found — ids are hashed rather than encoded, and the search covered "
				+ candidates.size() + " regions × ordinals 0.." + (FigureIds.ORDINALS_SEARCHED - 1);
	}

	/**
	 * Where an id could plausibly have come from: the regions the Skeleton made civilized, plus any
	 * region that has ever run a pass. Nothing else has minted anybody, and searching the whole
	 * unbounded grid is not something that terminates.
	 */
	private static List<RegionPos> candidateRegions(ServerLevel level) {
		Set<RegionPos> candidates = new LinkedHashSet<>();

		try {
			candidates.addAll(SkeletonStorage.get(level.getServer()).extent().ordered());
		} catch (IllegalStateException notGenerated) {
			// No Skeleton yet means no civilized regions to search. The write-back entries below are
			// still worth checking, and an empty candidate set reports itself honestly.
		}

		for (RegionStateData.Entry entry : RegionStateStorage.get(level).entries()) {
			candidates.add(entry.pos());
		}

		return List.copyOf(candidates);
	}

	/** The report proper: the view's own fields, then the ones only a full record carries. */
	private static List<String> known(MinecraftServer server, FigureLedger ledger,
			Optional<FigureView> view, int year) {
		if (view.isEmpty()) {
			return List.of("  Nothing else is known. Resolution succeeded and returned an absence, "
					+ "which is what §S2.3 promises for an id nothing has recorded — not an error, "
					+ "and not evidence that the id is wrong.");
		}

		FigureView figure = view.get();
		List<String> lines = new ArrayList<>();

		lines.add("  name (native): " + renderNative(figure.name()));
		lines.add("  name (English): " + renderEnglish(figure.name()));
		lines.add("  born: year " + figure.birthYear());
		lines.add("  died: " + (figure.isDead()
				? "year " + figure.deathYear().getAsInt()
				: "still alive"));

		// Exhaustive without a default: a third shape must fail to compile here rather than print a
		// figure with no detail under it. This is the sanctioned form of the branch — an instanceof
		// chain would have silently skipped the new shape (§S2.3).
		lines.addAll(switch (figure) {
			case Figure full -> fullRecord(server, ledger, full);
			case Tombstone stub -> stubRecord(stub);
		});

		// Outside the branch for the same reason descent is: an office is held between a figure and a
		// civilization, so stripping the record does not vacate the seat (§S2.3, §S3.2).
		lines.addAll(offices(server, figure.id(), year));
		lines.addAll(bonds(server, figure));

		// Outside the branch, because descent is not on either shape. It is a link, so a stripped
		// figure keeps every one of their parents and children — losing a record is not losing a
		// lineage (§5.2, §S2.3).
		lines.addAll(descent(server, ledger, figure.id()));

		lines.add("  personality (derived, never stored, §S8.2):");
		lines.addAll(personality(figure.id()));
		return lines;
	}

	private static List<String> fullRecord(MinecraftServer server, FigureLedger ledger,
			Figure figure) {
		List<String> lines = new ArrayList<>();
		lines.add("  race: " + figure.race());
		lines.add("  profession: " + figure.profession());
		lines.add("  site: " + figure.homeSite()
				.map(site -> site.display() + " — headcount " + headcount(server, site))
				.orElse("none recorded"));

		if (figure.deeds().isEmpty()) {
			lines.add("  deeds: none tallied");
		} else {
			lines.add("  deeds: " + figure.deeds().total() + " across "
					+ figure.deeds().kinds().size() + " kinds");

			for (Identifier deed : figure.deeds().kinds()) {
				lines.add("    " + deed + " ×" + figure.deeds().count(deed));
			}
		}

		return lines;
	}

	/**
	 * Which offices of which civilization they hold this year (§S3.2), which for a founding ruler is
	 * the law-making one their template declared last (§S3.1).
	 *
	 * <p>Asked by year like every other question of world history (§A8.2), so an admin inspecting a
	 * long-dead king is told the seat is not theirs now rather than being shown a seat they held four
	 * centuries ago as though they still sat in it.
	 */
	private static List<String> offices(MinecraftServer server, FigureId id, int year) {
		List<String> lines = new ArrayList<>();

		for (Incumbency office : WorldHistoryStorage.history(server).officesHeldBy(id, year)) {
			lines.add("  office: " + office.position() + " of " + office.civ().display()
					+ ", held since year " + office.span().from() + ", link strength "
					+ office.strength());
		}

		if (lines.isEmpty()) {
			lines.add("  office: none held in year " + year);
		}

		return lines;
	}

	/**
	 * What this person belongs to and what they worship: their figure-entity links (§59.7).
	 *
	 * <p><b>The one place a player can find out who somebody's god is</b>, and §S3.6.2's legibility
	 * rule is the whole reason it is printed. A worship link is stored as an id and a strength and
	 * the god behind it is derived, so nothing else in the game renders it — an unlisted deity link
	 * would be simulated state that affects a figure and cannot be looked at.
	 *
	 * <p>Takes no year, for the reason {@code rosterOf} takes none: a membership is cumulative and
	 * nothing in this build ends one.
	 */
	private static List<String> bonds(MinecraftServer server, FigureView figure) {
		List<String> lines = new ArrayList<>();
		WorldHistory history = WorldHistoryStorage.history(server);
		List<FigureEntityLink> held = history.linksOf(figure.id());

		// Which pantheon to look a god up in comes off this same list rather than off the figure's
		// primary-entity slot: a tombstone has no slot, and the membership is the record that says
		// whose gods these are anyway.
		Optional<CivId> polity = Optional.empty();

		for (FigureEntityLink link : held) {
			if (link.entity() instanceof CivId civ) {
				polity = Optional.of(civ);
				break;
			}
		}

		for (FigureEntityLink link : held) {
			lines.add("  " + link.kind().getSerializedName() + ": "
					+ entity(history, link.entity(), polity) + ", link strength " + link.strength());
		}

		if (lines.isEmpty()) {
			lines.add("  member of: nothing. A figure minted by a region belongs to no entity until "
					+ "something enrols them; a founding member always does (§59.7)");
		}

		return lines;
	}

	/**
	 * One entity, named where it can be named. A civilization and a god both have names; a site
	 * government has none by design (§S3.5.1), so its id is the whole answer and saying so is better
	 * than printing a blank.
	 */
	private static String entity(WorldHistory history, EntityId entity, Optional<CivId> polity) {
		return switch (entity) {
			case CivId civ -> history.civilization(civ)
					.map(found -> renderEnglish(found.name()) + " (" + civ.display() + ")")
					.orElseGet(() -> civ.display() + " — no such civilization in this world's history");

			case GovernmentId government -> government.display() + " — a site government, which "
					+ "carries no name of its own (§S3.5.1)";

			// Derived rather than stored, so the god is rebuilt from the civilization the worshipper
			// belongs to. A worshipper who belongs to no civilization has no pantheon to look in,
			// which is a state this build cannot produce and prints rather than throws.
			case DeityId god -> polity
					.flatMap(civ -> pantheonOf(history, civ).god(god))
					.map(found -> renderEnglish(found.name()) + " (" + god.display() + ")")
					.orElseGet(() -> god.display() + " — a god this worshipper's civilization does "
							+ "not name; the pantheon is derived from the civilization (§59.7)");
		};
	}

	private static Pantheon pantheonOf(WorldHistory history, CivId civ) {
		RegionTables tables = RegionTables.current();
		Identifier language = history.civilization(civ)
				.flatMap(found -> tables.races().get(found.race()))
				.map(Race::language)
				.orElseThrow(() -> new IllegalStateException("civilization " + civ.display()
						+ " has a worshipper and no people this build can name a god in"));

		return Pantheon.of(civ, language, tables.requireLexicon(), tables.requireGrammar());
	}

	private static List<String> stubRecord(Tombstone stub) {
		List<String> lines = new ArrayList<>();
		lines.add("  died at: " + stub.deathLocation()
				.map(place -> place.dimension() + " " + place.pos().toShortString())
				.orElse("not recorded"));
		lines.add("  race, profession, site, lineage and deeds: not remembered — this record was "
				+ "stripped to its stub, and every reference to it is still good (§S2.3)");
		return lines;
	}

	/**
	 * A parent resolves through the same contract as its child, so a lineage that walks into a
	 * stripped or unrecorded ancestor prints a shallow ancestry rather than a broken one (§S7.5).
	 */
	/**
	 * Their descent, as sentences (§5.2). Each line is one link rendered from this figure's end —
	 * <em>was born to</em> looking up, <em>gave birth to</em> or <em>sired</em> looking down — so
	 * there is one row on disk per fact and the direction decides how it reads.
	 */
	private static List<String> descent(MinecraftServer server, FigureLedger ledger, FigureId id) {
		List<String> sentences = new ArrayList<>();

		for (Relationship link : RelationLedgerStorage.ledger(server).of(id)) {
			if (link.kind().parental()) {
				sentences.add("    " + Descent.phrase(link, id) + " " + parent(ledger, link.other(id)));
			}
		}

		if (sentences.isEmpty()) {
			return List.of("  descent: none recorded — no link names them a parent or a child, which "
					+ "for a figure with a statistical parent is the ordinary case (§S3.2)");
		}

		List<String> lines = new ArrayList<>(sentences.size() + 1);
		lines.add("  descent (links, never a field on the record — §5.2):");
		lines.addAll(sentences);
		return List.copyOf(lines);
	}

	private static String parent(FigureLedger ledger, FigureId id) {
		Optional<FigureView> view = ledger.resolve(id);

		if (view.isEmpty()) {
			return id.display() + " — nothing recorded";
		}

		return id.display() + " — " + renderEnglish(view.get().name())
				+ (view.get().isStripped() ? " (tombstone)" : "");
	}

	private static String headcount(MinecraftServer server, SiteId site) {
		PopulationPoolData pools = PopulationPoolStorage.get(server);
		return pools.population(site) + "/" + pools.base(site);
	}

	private static List<String> personality(FigureId id) {
		Personality personality = Personalities.derive(id);
		List<String> lines = new ArrayList<>();

		for (Facet facet : Facet.values()) {
			lines.add("    " + facet.key() + ": " + personality.value(facet));
		}

		return lines;
	}

	/**
	 * Both renderers over the same tuple (§S10.2). The point of printing them side by side is that a
	 * name is stored as meaning and text is a view of it — a name that reads differently in the two
	 * is the system working, not a mismatch to reconcile.
	 */
	private static String renderNative(Name name) {
		Grammar grammar = DwarfCraft.grammarLoader().grammar();
		return new NativeRenderer(grammar, DwarfCraft.languageLoader().languages(),
				DwarfCraft.lexiconLoader().lexicon()).render(name);
	}

	private static String renderEnglish(Name name) {
		return new EnglishRenderer(DwarfCraft.grammarLoader().grammar(),
				DwarfCraft.lexiconLoader().lexicon()).render(name);
	}
}
