package com.dwarfcraft;

import com.dwarfcraft.command.DwarfCraftCommand;
import com.dwarfcraft.pregen.PreGenCommand;
import com.dwarfcraft.pregen.PreGenGate;
import com.dwarfcraft.registry.ModBlocks;
import com.dwarfcraft.registry.ModEntities;
import com.dwarfcraft.registry.ModItems;
import com.dwarfcraft.registry.ModRegistries;
import com.dwarfcraft.sim.artifact.ArtifactLedgerStorage;
import com.dwarfcraft.sim.claim.ClaimLedgerStorage;
import com.dwarfcraft.sim.ethics.EthicsLoader;
import com.dwarfcraft.sim.figure.CounterLoader;
import com.dwarfcraft.sim.figure.DescentSalvage;
import com.dwarfcraft.sim.figure.FigureLedgerStorage;
import com.dwarfcraft.sim.figure.RelationLedgerStorage;
import com.dwarfcraft.sim.birth.ConceptionQueueStorage;
import com.dwarfcraft.sim.birth.PregnancyQueueStorage;
import com.dwarfcraft.sim.marriage.MarriageQueueStorage;
import com.dwarfcraft.sim.history.WorldFounding;
import com.dwarfcraft.sim.journal.JournalStorage;
import com.dwarfcraft.sim.knowledge.KnowledgeLoader;
import com.dwarfcraft.sim.knowledge.KnowledgePoolStorage;
import com.dwarfcraft.sim.language.LanguageLoader;
import com.dwarfcraft.sim.language.gen.LanguageGeneratorLoader;
import com.dwarfcraft.sim.language.gen.WorldLanguages;
import com.dwarfcraft.sim.lexicon.LexiconLoader;
import com.dwarfcraft.sim.name.GrammarLoader;
import com.dwarfcraft.sim.name.NameGrammarLoader;
import com.dwarfcraft.sim.office.OfficeLoader;
import com.dwarfcraft.sim.office.SeatBookStorage;
import com.dwarfcraft.sim.race.CivTemplateLoader;
import com.dwarfcraft.sim.race.RaceLoader;
import com.dwarfcraft.sim.race.VillagerRaceLifecycle;
import com.dwarfcraft.sim.race.VillagerRaceStorage;
import com.dwarfcraft.sim.recall.EventShapeLoader;
import com.dwarfcraft.sim.region.RegionApproachTrigger;
import com.dwarfcraft.sim.region.RegionPipeline;
import com.dwarfcraft.sim.save.AbandonedSave;
import com.dwarfcraft.sim.save.SaveIntegrity;
import com.dwarfcraft.sim.sizing.SizingCap;
import com.dwarfcraft.sim.sizing.WorldSizing;
import com.dwarfcraft.sim.skeleton.SkeletonStorage;
import com.dwarfcraft.sim.text.TextSetLoader;
import com.dwarfcraft.sim.work.ContentFormLoader;
import com.dwarfcraft.sim.work.ContentLedgerStorage;
import com.dwarfcraft.sim.work.CopyLedgerStorage;
import com.dwarfcraft.sim.work.ReadershipStorage;
import com.dwarfcraft.sim.work.SubjectPoolStorage;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;

import net.minecraft.resources.Identifier;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class DwarfCraft implements ModInitializer {
	public static final String MOD_ID = "dwarfcraft";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	private static LexiconLoader lexicon;
	private static LanguageLoader languages;
	private static GrammarLoader grammar;
	private static NameGrammarLoader nameTypes;
	private static LanguageGeneratorLoader languageGenerators;
	private static EthicsLoader ethics;
	private static KnowledgeLoader knowledge;
	private static TextSetLoader textSets;
	private static ContentFormLoader contentForms;
	private static RaceLoader races;
	private static CivTemplateLoader civTemplates;
	private static OfficeLoader offices;
	private static CounterLoader counters;
	private static EventShapeLoader eventShapes;

	@Override
	public void onInitialize() {
		// Registration order matters: registries first, then the content that keys off them.
		ModRegistries.init();
		ModBlocks.init();
		ModItems.init();
		ModEntities.init();

		// First on the event, and it must stay first: everything below reads saved data, and reading
		// it is what caches an empty instance over a file that failed to parse (§S6.5).
		ServerLifecycleEvents.SERVER_STARTED.register(SaveIntegrity::verify);

		// The other end of the same concern: a world whose founding the player abandoned is a world
		// the client is deleting, and every byte vanilla's shutdown save spends on our ledgers is
		// spent on a directory that will not exist when the write lands (§S3.2.4, T2.6f measured the
		// minute). A no-op unless the founding raised the abandonment verdict.
		ServerLifecycleEvents.BEFORE_SAVE.register(AbandonedSave::withholdOnAbandon);

		// The global ledgers are always-resident by design (§S6.2): read them once at startup
		// instead of letting the first resolve of a session pay for the disk hit.
		ServerLifecycleEvents.SERVER_STARTED.register(FigureLedgerStorage::makeResident);
		ServerLifecycleEvents.SERVER_STARTED.register(RelationLedgerStorage::makeResident);
		ServerLifecycleEvents.SERVER_STARTED.register(MarriageQueueStorage::makeResident);
		ServerLifecycleEvents.SERVER_STARTED.register(ConceptionQueueStorage::makeResident);
		ServerLifecycleEvents.SERVER_STARTED.register(PregnancyQueueStorage::makeResident);
		ServerLifecycleEvents.SERVER_STARTED.register(ContentLedgerStorage::makeResident);
		ServerLifecycleEvents.SERVER_STARTED.register(CopyLedgerStorage::makeResident);
		ServerLifecycleEvents.SERVER_STARTED.register(ReadershipStorage::makeResident);
		ServerLifecycleEvents.SERVER_STARTED.register(KnowledgePoolStorage::makeResident);
		ServerLifecycleEvents.SERVER_STARTED.register(SubjectPoolStorage::makeResident);
		ServerLifecycleEvents.SERVER_STARTED.register(JournalStorage::makeResident);
		ServerLifecycleEvents.SERVER_STARTED.register(ClaimLedgerStorage::makeResident);
		ServerLifecycleEvents.SERVER_STARTED.register(ArtifactLedgerStorage::makeResident);
		ServerLifecycleEvents.SERVER_STARTED.register(SeatBookStorage::makeResident);

		// What each live villager is (§9.1). Resident with the rest because it is read on the render
		// and lookup paths rather than on a simulation tick, and neither may pay for a disk hit.
		ServerLifecycleEvents.SERVER_STARTED.register(VillagerRaceStorage::makeResident);

		// And how a row ends (§9.1). Death drops it; conversion moves it, because curing mints a new
		// entity for the same person and a dwarf who came back a stranger reads as data loss.
		VillagerRaceLifecycle.register();

		// After both of the ledgers it spans, and before anything asks who anybody's mother is: a
		// save written before descent became a link carries it on the figure records, and this is
		// where it moves into the link store (§5.2). A no-op on every world saved since.
		ServerLifecycleEvents.SERVER_STARTED.register(DescentSalvage::migrate);

		// The tier everything else reads and nothing writes (§S4.1). Generated once, at world
		// creation; on every later start this call finds it already there and returns. The sizing
		// dials are read here and nowhere else in the simulation (§S7.1b) — the same discipline the
		// year dial has, for the same reason: the extent it produces is what every region, site and
		// figure is placed against.
		ServerLifecycleEvents.SERVER_STARTED.register(server -> {
			// A world waiting for an operator to found it is waiting for these dials too (§A13):
			// generating its Skeleton from the defaults now would settle the two of them that
			// decide the extent, minutes before anyone was asked.
			if (WorldFounding.heldForOperator(server)) {
				return;
			}

			WorldSizing.Result sizing = ModRegistries.sizingFrom(server.getGameRules());

			for (SizingCap cap : sizing.caps()) {
				LOGGER.warn("World sizing was capped — {}", cap.describe());
			}

			SkeletonStorage.generateOnce(server, sizing.sizing());
		});

		// Before anything reads this world at all: a world whose founding never completed is not a
		// world, and the level directory says so itself (§S3.2.4, T2.6g). First on STARTING so that
		// nothing below has begun treating a husk as a save.
		ServerLifecycleEvents.SERVER_STARTING.register(WorldFounding::refuseUnfoundedHusk);

		// The founding's share of the loading screen, claimed before the world starts loading so the
		// bar is monotonic across the chunk load and the founding together (§A10). STARTING, not
		// STARTED: the initial chunk load has already assigned the bar's denominator by the time
		// STARTED fires, and a weight added after that is a bar that steps backwards.
		ServerLifecycleEvents.SERVER_STARTING.register(server -> WorldFounding.reserveProgressOnce(
				server, ModRegistries.sizingFrom(server.getGameRules()).sizing()));

		// How old the world is, and the years that make it so (§A9). After the Skeleton, because
		// pre-history runs over a world that already knows where civilization is. This is the one
		// point at which the player's dial enters the simulation: the rule is read here and never
		// again, and what the world was founded with is what its records are dated against.
		ServerLifecycleEvents.SERVER_STARTED.register(server -> WorldFounding.foundOnce(server,
				server.getGameRules().get(ModRegistries.PRE_HISTORY_YEARS)));

		// Region generation is asked for by approach and by nothing else (§S4.2) — in particular
		// not by chunk load, which fires for reasons that are not a player going somewhere.
		RegionApproachTrigger.register();

		// The other half of that: what the requests are for. Generation runs on a bounded worker
		// pool and is installed on the server thread (§S4.5), and neither half waits for the other.
		// Registered after the trigger so a region approached this tick can be handed out on it.
		RegionPipeline.register();

		// Datapack content, not world state: the loader owns the table and swaps it on reload.
		lexicon = LexiconLoader.register();

		// The other two halves of rendering a name (§S10.2): what a concept is said as in a given
		// tongue, and what a part-of-speech tag means grammatically. Both are datapack tables.
		languages = LanguageLoader.register();
		grammar = GrammarLoader.register();
		languageGenerators = LanguageGeneratorLoader.register();

		// Which shape a name of a given kind takes (§S10.7). A third table beside those two, and
		// keyed independently of both: a name type selects the grammar body, a category selects the
		// word tables, and neither derives from the other (§S10.7).
		nameTypes = NameGrammarLoader.register();

		// Who lives in the world (§S3.1). A datapack table for the same reason literary forms are
		// one: race is an id everywhere it is stored and nothing in Java branches on which it is.
		races = RaceLoader.register();

		// What a civilization is made of, and which peoples found it (§S3.1). A table beside the races
		// rather than a block inside one: a template names several peoples and a people can be named by
		// several templates, so neither derives from the other (T2.4b).
		civTemplates = CivTemplateLoader.register();

		// What a roster's office ids resolve to: a precedence and a population threshold (§60, V0.1).
		// Its own table rather than a block on the template, because one office is named by several
		// rosters and precedence is read from the id alone (T2.4b, a third time).
		offices = OfficeLoader.register();

		// What societies sanction and what people care about (§E1). Two tables, one loader: the
		// disjointness of their key spaces is checked between them, which needs both in one pass.
		ethics = EthicsLoader.register();

		// What can be known (§2.5). Its own listener rather than a passenger on ethics: the tokens
		// it shares a key space with are checked against the resource manager, not against another
		// listener's table, so the two have no ordering between them.
		knowledge = KnowledgeLoader.register();

		// Authored phrasing, keyed by token name (§2.2). Not a book feature and not aware of one:
		// any system wanting written-sounding text names a set and gets its lines.
		textSets = TextSetLoader.register();

		// What kinds of thing can be written (§2.1). Its own listener rather than a passenger on
		// the text loader: the sets it points at are checked against the resource manager, not
		// against another listener's table, so the two have no ordering between them.
		contentForms = ContentFormLoader.register();

		// Which tallies a figure's record may be keyed by (§S8.1). A table rather than a Java set so
		// that the names the world counts by are content, like every other id a record stores.
		counters = CounterLoader.register();

		// Which slots an event type has, and what a teller must know to speak each one (§2.3). Its
		// own listener rather than a passenger on knowledge: the flags its gates name are checked
		// against the resource manager, not against another listener's table, so the two have no
		// ordering between them.
		eventShapes = EventShapeLoader.register();

		// Read-only, and the whole of the mod's in-game legibility surface until screens exist.
		// Registered last: it reads every store above and nothing above it reads commands.
		DwarfCraftCommand.register();

		// The one command that writes (§A13), and the gate that keeps an unfounded world empty
		// while it does. Registered after the reports so the /dwarfcraft root they share is built
		// by the read-only half first, and this one merges its subtree onto it.
		PreGenCommand.register();
		PreGenGate.register();

		// Before history, once per world (§S11.2). Writes datapack files and lets the ordinary
		// loader read them back; nothing downstream can tell the result was generated (§S11.1).
		// STARTED, not STARTING: the levels — and so the world seed the mint derives from — do not
		// exist yet when STARTING fires.
		ServerLifecycleEvents.SERVER_STARTED.register(WorldLanguages::mintOnce);

		LOGGER.info("DwarfCraft initialised");
	}

	public static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(MOD_ID, path);
	}

	/** The registered lexicon loader. Throws before mod init runs, which is a wiring bug. */
	public static LexiconLoader lexiconLoader() {
		if (lexicon == null) {
			throw new IllegalStateException("lexicon loader requested before mod initialisation");
		}

		return lexicon;
	}

	/** The registered language loader. Throws before mod init runs, which is a wiring bug. */
	public static LanguageLoader languageLoader() {
		if (languages == null) {
			throw new IllegalStateException("language loader requested before mod initialisation");
		}

		return languages;
	}

	/** The registered part-of-speech loader. Throws before mod init runs, which is a wiring bug. */
	public static GrammarLoader grammarLoader() {
		if (grammar == null) {
			throw new IllegalStateException("grammar loader requested before mod initialisation");
		}

		return grammar;
	}

	/** The registered name type loader. Throws before mod init runs, which is a wiring bug. */
	public static NameGrammarLoader nameTypeLoader() {
		if (nameTypes == null) {
			throw new IllegalStateException("name type loader requested before mod initialisation");
		}

		return nameTypes;
	}

	/** The registered language generator loader. Throws before mod init runs, a wiring bug. */
	public static LanguageGeneratorLoader languageGeneratorLoader() {
		if (languageGenerators == null) {
			throw new IllegalStateException("language generator loader requested before "
					+ "mod initialisation");
		}

		return languageGenerators;
	}

	/** The registered ethics and values loader. Throws before mod init runs, a wiring bug. */
	public static EthicsLoader ethicsLoader() {
		if (ethics == null) {
			throw new IllegalStateException("ethics loader requested before mod initialisation");
		}

		return ethics;
	}

	/** The registered content form loader. Throws before mod init runs, a wiring bug. */
	public static ContentFormLoader contentFormLoader() {
		if (contentForms == null) {
			throw new IllegalStateException("content form loader requested before mod initialisation");
		}

		return contentForms;
	}

	/** The registered counter loader. Throws before mod init runs, which is a wiring bug. */
	public static CounterLoader counterLoader() {
		if (counters == null) {
			throw new IllegalStateException("counter loader requested before mod initialisation");
		}

		return counters;
	}

	/** The registered race loader. Throws before mod init runs, which is a wiring bug. */
	public static RaceLoader raceLoader() {
		if (races == null) {
			throw new IllegalStateException("race loader requested before mod initialisation");
		}

		return races;
	}

	/** The registered civ template loader. Throws before mod init runs, which is a wiring bug. */
	public static CivTemplateLoader civTemplateLoader() {
		if (civTemplates == null) {
			throw new IllegalStateException("civ template loader requested before mod initialisation");
		}

		return civTemplates;
	}

	/** The registered office loader. Throws before mod init runs, which is a wiring bug. */
	public static OfficeLoader officeLoader() {
		if (offices == null) {
			throw new IllegalStateException("office loader requested before mod initialisation");
		}

		return offices;
	}

	/** The registered knowledge loader. Throws before mod init runs, which is a wiring bug. */
	public static KnowledgeLoader knowledgeLoader() {
		if (knowledge == null) {
			throw new IllegalStateException("knowledge loader requested before mod initialisation");
		}

		return knowledge;
	}

	/** The registered event shape loader. Throws before mod init runs, a wiring bug. */
	public static EventShapeLoader eventShapeLoader() {
		if (eventShapes == null) {
			throw new IllegalStateException("event shape loader requested before mod initialisation");
		}

		return eventShapes;
	}

	/** The registered text set loader. Throws before mod init runs, a wiring bug. */
	public static TextSetLoader textSetLoader() {
		if (textSets == null) {
			throw new IllegalStateException("text set loader requested before mod initialisation");
		}

		return textSets;
	}
}
