package com.dwarfcraft.sim.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.actor.ActorCategories;
import com.dwarfcraft.sim.actor.ActorRosterData;
import com.dwarfcraft.sim.birth.Conception;
import com.dwarfcraft.sim.birth.ConceptionQueue;
import com.dwarfcraft.sim.birth.ConceptionQueueData;
import com.dwarfcraft.sim.birth.Pregnancy;
import com.dwarfcraft.sim.birth.PregnancyQueue;
import com.dwarfcraft.sim.birth.PregnancyQueueData;
import com.dwarfcraft.sim.claim.Claim;
import com.dwarfcraft.sim.claim.ClaimLedger;
import com.dwarfcraft.sim.claim.ClaimLedgerData;
import com.dwarfcraft.sim.claim.ClaimSubject;
import com.dwarfcraft.sim.claim.ClaimTypes;
import com.dwarfcraft.sim.claim.HolderId;
import com.dwarfcraft.sim.claim.Place;
import com.dwarfcraft.sim.ethics.EthicLayer;
import com.dwarfcraft.sim.ethics.Ethics;
import com.dwarfcraft.sim.ethics.EthicsLoader;
import com.dwarfcraft.sim.ethics.PersonalEthics;
import com.dwarfcraft.sim.ethics.ShippedRegistries;
import com.dwarfcraft.sim.figure.Figure;
import com.dwarfcraft.sim.figure.FigureDraft;
import com.dwarfcraft.sim.figure.FigureLedger;
import com.dwarfcraft.sim.figure.FigureLedgerData;
import com.dwarfcraft.sim.figure.TombstoneLedgerData;
import com.dwarfcraft.sim.gene.Genome;
import com.dwarfcraft.sim.harness.PooledRegionStorage;
import com.dwarfcraft.sim.harness.TestRaces;
import com.dwarfcraft.sim.history.Civilization;
import com.dwarfcraft.sim.history.FoundingOutcome;
import com.dwarfcraft.sim.history.ShortfallCause;
import com.dwarfcraft.sim.history.WorldHistory;
import com.dwarfcraft.sim.history.WorldHistoryData;
import com.dwarfcraft.sim.event.Event;
import com.dwarfcraft.sim.event.EventLog;
import com.dwarfcraft.sim.id.CivId;
import com.dwarfcraft.sim.id.EventId;
import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.RegionId;
import com.dwarfcraft.sim.knowledge.KnowledgeFlags;
import com.dwarfcraft.sim.journal.Acquisition;
import com.dwarfcraft.sim.journal.JournalData;
import com.dwarfcraft.sim.journal.JournalNote;
import com.dwarfcraft.sim.knowledge.KnowledgePoolData;
import com.dwarfcraft.sim.knowledge.ShippedKnowledge;
import com.dwarfcraft.sim.marriage.MarriageQueue;
import com.dwarfcraft.sim.marriage.MarriageQueueData;
import com.dwarfcraft.sim.marriage.PendingMarriage;
import com.dwarfcraft.sim.id.SiteId;
import com.dwarfcraft.sim.id.WorkId;
import com.dwarfcraft.sim.name.Name;
import com.dwarfcraft.sim.figure.FigureView;
import com.dwarfcraft.sim.id.SeatId;
import com.dwarfcraft.sim.office.Departure;
import com.dwarfcraft.sim.office.Opening;
import com.dwarfcraft.sim.office.Polity;
import com.dwarfcraft.sim.office.SeatBookData;
import com.dwarfcraft.sim.office.SeatFill;
import com.dwarfcraft.sim.office.ShippedOffices;
import com.dwarfcraft.sim.office.SuccessionPass;
import com.dwarfcraft.sim.population.PopulationPoolData;
import com.dwarfcraft.sim.profession.ProfessionMint;
import com.dwarfcraft.sim.race.VillagerRaceData;
import com.dwarfcraft.sim.region.RegionStateData;
import com.dwarfcraft.sim.seed.RegionSeedData;
import com.dwarfcraft.sim.skeleton.Skeleton;
import com.dwarfcraft.sim.skeleton.SkeletonGenerator;
import com.dwarfcraft.sim.territory.TerritoryData;
import com.dwarfcraft.sim.territory.TerritoryStamp;
import com.dwarfcraft.sim.time.WorldAge;
import com.dwarfcraft.sim.value.PersonalValues;
import com.dwarfcraft.sim.value.ValueProfile;
import com.dwarfcraft.sim.value.Values;
import com.dwarfcraft.sim.artifact.ArtifactLedger;
import com.dwarfcraft.sim.artifact.ArtifactLedgerData;
import com.dwarfcraft.sim.artifact.WorldgenProxyMint;
import com.dwarfcraft.sim.id.ArtifactId;
import com.dwarfcraft.sim.work.ContentLedger;
import com.dwarfcraft.sim.work.CopyEvent;
import com.dwarfcraft.sim.work.CopyLedger;
import com.dwarfcraft.sim.work.CopyLedgerData;
import com.dwarfcraft.sim.work.ContentLedgerData;
import com.dwarfcraft.sim.work.ReadershipData;
import com.dwarfcraft.sim.work.SubjectPoolData;
import com.dwarfcraft.sim.work.WrittenContent;
import com.dwarfcraft.sim.sizing.WorldShape;
import com.dwarfcraft.sim.work.Judgement;
import com.dwarfcraft.sim.figure.LinkKind;
import com.dwarfcraft.sim.figure.RelationLedger;
import com.dwarfcraft.sim.figure.RelationLedgerData;
import com.dwarfcraft.sim.figure.Relationship;
import com.dwarfcraft.sim.id.GovernmentId;
import com.dwarfcraft.sim.id.SiteId;
import com.dwarfcraft.sim.region.RegionPos;
import com.dwarfcraft.sim.site.Site;
import com.dwarfcraft.sim.site.SiteData;
import com.dwarfcraft.sim.site.SiteLinkFlag;
import com.dwarfcraft.sim.site.SiteLinkType;
import com.dwarfcraft.sim.site.SiteLinks;
import com.mojang.serialization.Codec;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.NbtOps;
import net.minecraft.resources.Identifier;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * §E5 against the actual bytes: a figure's derived stances and values reach no file the mod writes.
 *
 * <p>The same test {@code PersonalityTest} makes for §S8.2, widened to every store rather than the
 * two ledgers — because the tempting place to put an outlier stance is not the figure record, which
 * is obviously immutable, but the claim ledger or the region state, which are obviously not. The
 * derivation is run for every figure in the fixture before anything is encoded, so a cache that
 * wrote through on first use would be caught here rather than as a world file that grew.
 *
 * <p>Written overrides are a different thing and are allowed to persist (§E5.2) — as claims, dated
 * and attributed. What must never appear is the <em>derived</em> layer, which is free and would
 * otherwise be paid for once per figure per trigger.
 */
class DerivedOverrideStorageTest {
	private static final Path MAIN = Path.of("src/main/java");

	/** Mirrors SaveIntegrityTest: every file the mod declares in a world save. */
	private static final Pattern DECLARATION = Pattern.compile(
			"new SavedDataType<>\\(\\s*\\n\\s*DwarfCraft\\.id\\(\"([\\w_]+)\"\\)");

	private static final long SEED = 0x1234_5678_9ABC_DEF0L;
	private static final RegionId REGION = RegionId.of(SEED, -3, 42);
	private static final SiteId ORIGIN = SiteId.of(REGION, 0);

	private static final Identifier DWARF = id("dwarf");
	private static final Identifier OVERWORLD = Identifier.fromNamespaceAndPath("minecraft", "overworld");

	private static final Name NAME = new Name(id("dwarvish"), id("person"),
			List.of(new Name.Part(id("iron"), id("noun"))));

	private static final int FIGURES = 200;

	/**
	 * <b>The done criterion.</b> Every store the mod writes, encoded after every figure in it has
	 * had their conscience and their convictions derived, and not one ethic or value token in any of
	 * them.
	 */
	@Test
	void noStoreCarriesAnEthicOrAValue() {
		EthicsLoader.Tables tables = ShippedRegistries.load();
		Ethics ethics = tables.ethics();
		Values values = tables.values();

		Map<String, String> stores = populatedStores(ethics, values);

		List<String> forbidden = new ArrayList<>();
		ethics.triggers().forEach(trigger -> forbidden.add(trigger.toString()));
		ethics.continuum().forEach(stance -> forbidden.add(stance.id().toString()));
		values.ids().forEach(type -> forbidden.add(type.toString()));
		// Field names as well as ids, for the leak that writes a stance under a name of its own.
		// Not "override": the region seed store's pins are already called that, and they are not
		// this kind of override.
		forbidden.addAll(List.of("ethic", "stance", "value_type", "strength"));

		stores.forEach((store, written) -> {
			String lower = written.toLowerCase(Locale.ROOT);

			for (String token : forbidden) {
				assertFalse(lower.contains(token.toLowerCase(Locale.ROOT)),
						() -> "the " + store + " store wrote '" + token + "'; §E5 derives personal "
								+ "stances and values and stores none of them: " + written);
			}
		});
	}

	/**
	 * And the structural half: nothing persistable can carry one in or out. A store that took an
	 * {@link EthicLayer} would be the mutable per-figure table §E5 diverges from DF to avoid, and it
	 * would arrive one field at a time.
	 */
	@Test
	void nothingPersistableExposesOrAcceptsADerivedOverride() {
		List<Class<?>> persisted = List.of(Figure.class, FigureLedgerData.class,
				TombstoneLedgerData.class, ClaimLedgerData.class, ContentLedgerData.class,
				CopyLedgerData.class, ReadershipData.class, KnowledgePoolData.class,
				SubjectPoolData.class,
				PopulationPoolData.class, RegionStateData.class, RegionSeedData.class, Skeleton.class,
				ActorRosterData.class, WorldHistoryData.class, ArtifactLedgerData.class,
				JournalData.class, RelationLedgerData.class, Relationship.class,
				MarriageQueueData.class, PendingMarriage.class);

		List<Class<?>> derived = List.of(EthicLayer.class, ValueProfile.class);

		for (Class<?> type : persisted) {
			for (Method method : type.getDeclaredMethods()) {
				for (Class<?> forbidden : derived) {
					assertNotEquals(forbidden, method.getReturnType(),
							() -> type.getSimpleName() + "." + method.getName() + " hands out a "
									+ "stored " + forbidden.getSimpleName() + "; §E5 says it is "
									+ "derived");

					for (Class<?> parameter : method.getParameterTypes()) {
						assertNotEquals(forbidden, parameter,
								() -> type.getSimpleName() + "." + method.getName() + " takes a "
										+ forbidden.getSimpleName() + ", so something is trying to "
										+ "set one");
					}
				}
			}
		}

		// No codec in either derivation: there is nothing to serialize them with.
		for (Class<?> type : List.of(PersonalEthics.class, PersonalValues.class, EthicLayer.class,
				ValueProfile.class)) {
			for (var field : type.getDeclaredFields()) {
				assertFalse(Codec.class.isAssignableFrom(field.getType()),
						() -> type.getSimpleName() + "." + field.getName() + " is a codec; §E5 means "
								+ "there is nothing to encode");
			}
		}
	}

	/**
	 * The list above is only "every store" for as long as it is kept up. A new saved-data file is
	 * exactly where a per-figure stance table would land, so adding one has to come past this test.
	 */
	@Test
	void everyStoreTheModDeclaresIsOneThisTestEncodes() {
		Set<String> declared = new TreeSet<>();

		for (Path source : sources()) {
			Matcher declarations = DECLARATION.matcher(read(source));

			while (declarations.find()) {
				declared.add(declarations.group(1));
			}
		}

		assertEquals(declared, new TreeSet<>(populatedStores(ShippedRegistries.ethics(),
				ShippedRegistries.values()).keySet()),
				"a store is written to a world save without this test looking inside it");
	}

	/**
	 * Every store, with as much in it as its public API allows, after the derivation has been run
	 * for every figure. {@code region_state} is written through a package-private flush and is
	 * encoded empty; the reflective half above covers the field that would have to be added to it.
	 */
	private static Map<String, String> populatedStores(Ethics ethics, Values values) {
		PopulationPoolData pools = new PopulationPoolData();
		pools.establish(ORIGIN, DWARF, FIGURES);

		FigureLedgerData figures = new FigureLedgerData();
		TombstoneLedgerData tombstones = new TombstoneLedgerData();
		FigureLedger ledger = new FigureLedger(figures, tombstones, new PooledRegionStorage(pools));

		ActorRosterData actors = new ActorRosterData();

		ClaimLedgerData claims = new ClaimLedgerData();
		ClaimLedger beliefs = new ClaimLedger(claims);
		ClaimSubject<Place> whereIsTheCrown = ClaimTypes.LOCATION.about(WorkId.of(REGION, 0));

		int overriding = 0;
		int held = 0;

		for (int ordinal = 0; ordinal < FIGURES; ordinal++) {
			Figure minted = new ProfessionMint(ledger).professionTaken(ORIGIN, draft(ordinal));

			// The thing that must not write: derived for everyone, before anything is encoded.
			EthicLayer conscience =
					PersonalEthics.derive(ethics, minted.id(), minted.race(), SEED);
			ValueProfile convictions =
					PersonalValues.derive(values, minted.id(), minted.race(), SEED);

			overriding += conscience.isEmpty() ? 0 : 1;
			held += convictions.size();

			// And an actor, so the roster is not empty either: a standing is exactly the shape a
			// stance would be smuggled in as.
			actors.assign(minted.id(), ordinal % 2 == 0
					? ActorCategories.CIV_ACTOR
					: ActorCategories.PLOTTER, 1102);

			// And a figure who believes something, so the claim store is not empty either.
			beliefs.hear(new Claim<>(whereIsTheCrown,
					new Place(OVERWORLD, new BlockPos(ordinal, 40, -880)), 1102,
					HolderId.of(minted.id())));
		}

		// A fixture where nothing was derived would pass the byte check for the wrong reason.
		assertTrue(overriding > 0, "no figure in the fixture is an ethical outlier");
		assertTrue(held > 0, "no figure in the fixture holds a value of their own");

		ledger.strip(FigureId.of(REGION, 3), Optional.empty());

		ContentLedgerData works = new ContentLedgerData();
		WrittenContent poem = new WrittenContent(WorkId.of(REGION, 1), Optional.empty(),
				Optional.empty(), id("poem"), List.of(), SiteId.of(REGION, 1), 1102,
				new Judgement(3));
		new ContentLedger(works).register(poem);

		// And a copy of it, so the log is not empty either: an event carrying a stance is exactly the
		// shape §E5 forbids, and an empty log would pass the byte check for the wrong reason.
		CopyLedgerData copies = new CopyLedgerData();
		new CopyLedger(new ContentLedger(works), copies)
				.record(CopyEvent.byScribe(poem.id(), SiteId.of(REGION, 1), 1103,
						FigureId.of(REGION, 0)));

		ArtifactLedgerData proxies = new ArtifactLedgerData();
		new ArtifactLedger(proxies)
				.register(WorldgenProxyMint.forWorldgen(poem, ArtifactId.of(REGION, 0), (site, year) -> 2));

		RegionSeedData seeds = new RegionSeedData();
		seeds.pin(-3, 42, SEED);

		// And who they are to each other (§5.2). Populated with a kin link and a symmetric one,
		// because an empty store would pass the byte check for the wrong reason — "what this figure
		// is to that one" is exactly the shape a per-figure stance would be smuggled in as.
		RelationLedgerData relations = new RelationLedgerData();
		RelationLedger web = new RelationLedger(relations);

		for (int ordinal = 2; ordinal < FIGURES; ordinal++) {
			web.relate(FigureId.of(REGION, ordinal), LinkKind.MOTHER, FigureId.of(REGION, 0), 1102);
			web.relate(FigureId.of(REGION, ordinal), LinkKind.FRIEND, FigureId.of(REGION, 1), 1103);
		}

		Map<String, String> stores = new LinkedHashMap<>();
		stores.put("figures", encode(FigureLedgerData.CODEC, figures));
		stores.put("tombstones", encode(TombstoneLedgerData.CODEC, tombstones));
		stores.put("population", encode(PopulationPoolData.CODEC, pools));
		stores.put("claims", encode(ClaimLedgerData.CODEC, claims));
		stores.put("content", encode(ContentLedgerData.CODEC, works));
		stores.put("copies", encode(CopyLedgerData.CODEC, copies));

		// Who read it, and what they came away knowing (§2.5). Both populated, because an empty
		// table would pass the byte check for the wrong reason — a per-figure stance smuggled in as
		// "what this figure believes" would land in exactly these two files.
		ReadershipData readership = new ReadershipData();
		KnowledgePoolData knowledge = new KnowledgePoolData();
		KnowledgeFlags flags = ShippedKnowledge.load();

		for (int ordinal = 0; ordinal < FIGURES; ordinal++) {
			readership.record(FigureId.of(REGION, ordinal), poem.id());
			// A surgical fact rather than a philosophical one on purpose: the knowledge tree has a
			// philosophy/ethics branch, and its id would trip the substring scan below without
			// anything having gone wrong. What that scan is looking for is a figure's own stance.
			knowledge.grant(FigureId.of(REGION, ordinal),
					flags.flag(id("medicine/surgery/bone_setting")).orElseThrow().grant());
		}

		stores.put("readership", encode(ReadershipData.CODEC, readership));
		stores.put("knowledge_pools", encode(KnowledgePoolData.CODEC, knowledge));

		// And what each of them has to write about (§2.4). Populated with a log everybody qualifies
		// for, because an empty pool would pass the byte check for the wrong reason — a cache keyed
		// by figure is exactly where a stance derived once and kept would be put.
		SubjectPoolData subjects = new SubjectPoolData();
		EventLog everythingThatHappened = EventLog.of(List.of(
				new Event(EventId.of(REGION, 0), id("battle"), 1100, 90, List.of()),
				new Event(EventId.of(REGION, 1), id("razing"), 1101, 40, List.of())));

		for (int ordinal = 0; ordinal < FIGURES; ordinal++) {
			subjects.advance(FigureId.of(REGION, ordinal), everythingThatHappened, event -> true);
		}

		stores.put("subject_pools", encode(SubjectPoolData.CODEC, subjects));

		// And where they were told it (§2.5). Populated with both halves for the same reason the two
		// above are: the notes half is free text a player typed, which is the one field in the whole
		// save that could carry any word at all, so an empty one would pass this scan by holding
		// nothing rather than by holding nothing derived.
		JournalData journals = new JournalData();

		for (int ordinal = 0; ordinal < FIGURES; ordinal++) {
			journals.record(new Acquisition.Taught(FigureId.of(REGION, ordinal), poem.id(),
					poem.composedYear(),
					List.of(flags.flag(id("medicine/surgery/bone_setting")).orElseThrow().grant())));
		}

		journals.write(new JournalNote(FigureId.of(REGION, 0), 1104,
				"the poem and the mason disagree about which range it stood behind"));

		stores.put("journals", encode(JournalData.CODEC, journals));
		stores.put("artifacts", encode(ArtifactLedgerData.CODEC, proxies));
		stores.put("relations", encode(RelationLedgerData.CODEC, relations));

		// And who has been promised to whom (§3.1). Populated for the reason the link store is: a
		// match is the one record in the save that is about a pair and not yet about a fact, which is
		// exactly the shape "how these two feel about each other" would arrive as.
		MarriageQueueData betrothals = new MarriageQueueData();
		MarriageQueue queue = new MarriageQueue(betrothals);

		for (int ordinal = 2; ordinal < FIGURES; ordinal++) {
			queue.schedule(PendingMarriage.inTheComingYear(FigureId.of(REGION, ordinal),
					FigureId.of(REGION, 1), 1103));
		}

		stores.put("betrothals", encode(MarriageQueueData.CODEC, betrothals));

		// And who has been booked a child (§4.3). Populated for the same reason, and it is the
		// newest store of the pair — so a derived fact that leaked into a save would most plausibly
		// arrive here, on a record that already names two people and a year.
		ConceptionQueueData booked = new ConceptionQueueData();
		ConceptionQueue conceptions = new ConceptionQueue(booked);

		for (int ordinal = 2; ordinal < FIGURES; ordinal++) {
			conceptions.book(Conception.inTheComingYear(FigureId.of(REGION, ordinal),
					FigureId.of(REGION, 1), 1103));
		}

		stores.put("conceptions", encode(ConceptionQueueData.CODEC, booked));

		// And who is expecting (§4.3). The newest of the three and the one with the most to leak: it
		// is the only queue row that carries a value copied off a figure — the father's genes — so a
		// personality, an orientation or a death year riding along with the snapshot would land here.
		PregnancyQueueData expecting = new PregnancyQueueData();
		PregnancyQueue pregnancies = new PregnancyQueue(expecting);

		for (int ordinal = 2; ordinal < FIGURES; ordinal++) {
			pregnancies.conceive(Pregnancy.inTheComingYear(FigureId.of(REGION, ordinal),
					FigureId.of(REGION, 1), Genome.EMPTY, 1103));
		}

		stores.put("pregnancies", encode(PregnancyQueueData.CODEC, expecting));
		stores.put("region_seeds", encode(RegionSeedData.CODEC, seeds));
		stores.put("region_state", encode(RegionStateData.CODEC, new RegionStateData()));
		WorldHistoryData history = new WorldHistoryData();
		history.update(WorldHistory.EMPTY.with(
				Civilization.founded(CivId.of(SEED, 0), TestRaces.MOUNTAIN, TestRaces.DWARF,
						NAME, 1000)));

		stores.put("actors", encode(ActorRosterData.CODEC, actors));
		stores.put("world_history", encode(WorldHistoryData.CODEC, history));
		stores.put("skeleton", encode(Skeleton.CODEC, SkeletonGenerator.generate(SEED, WorldShape.DEFAULT.over(300))));

		// What that civilization claims (§S3.4). Populated rather than encoded empty: a claim is a
		// record about a civilization and a place, which is the shape a stored ethic or value block
		// would most plausibly ride along on if one ever escaped the derivation.
		TerritoryData territory = new TerritoryData();
		territory.claim(CivId.of(SEED, 0), new TerritoryStamp.Stamp(
				Set.of(new RegionPos(0, 0)), Set.of(new RegionPos(0, 0), new RegionPos(1, 0))));

		stores.put("territory", encode(TerritoryData.CODEC, territory));

		// And the settlement it founded, with the ties that say who holds it (§59.4, §59.9).
		// Populated rather than encoded empty for the sharpest reason in this method: a site
		// government's value block is the one inherited-rather-than-derived block in the tree, so
		// this store is where a value block would land on disk if one ever did. It holds sites and
		// links and no governments, and this scan is what says so.
		SiteData sites = new SiteData();
		SiteLinks links = new SiteLinks();
		SiteId hold = SiteId.ofWorld(SEED, 0);
		GovernmentId government = GovernmentId.of(hold, 0);

		links.tie(government, hold, SiteLinkType.ALL, SiteLinkFlag.RESIDENCE);
		links.tie(CivId.of(SEED, 0), hold, SiteLinkType.ALL, SiteLinkFlag.LAND_FOR_HOLDING,
				SiteLinkFlag.CENTRAL_HOLDING_LAND, SiteLinkFlag.CAPITAL);

		sites.record(List.of(new Site(hold, id("mountain_hall"), NAME, new RegionPos(0, 0),
				Optional.of(CivId.of(SEED, 0)), 1000, new Site.Depth(0, 1),
				new Site.Farming(50, 0, 50, 0))), links.all());

		stores.put("sites", encode(SiteData.CODEC, sites));

		// Where that civilization's offices stand (§60.1). Populated rather than encoded empty for
		// the reason the settlements are: a seat is a record about a person holding a position in a
		// polity, which is exactly the shape a stored stance would ride along on — and the queue
		// beside it carries a second figure id per row. Built by running the real pass over a
		// polity, because a seat cannot be constructed from outside its own package (§3).
		SeatBookData seats = new SeatBookData();
		CivId polity = CivId.of(SEED, 0);
		SuccessionPass pass = SuccessionPass.of(
				Polity.of(polity, 1000, List.of(id("monarch")), 100), ShippedOffices.load(),
				figure -> Optional.empty(),
				new SeatFill() {
					@Override
					public Optional<FigureId> byDeclaredRule(Opening opening,
							Optional<FigureView> departing) {
						return Optional.empty();
					}

					@Override
					public Optional<FigureId> byCascade(Opening opening) {
						return Optional.of(FigureId.of(REGION, 0));
					}
				});

		seats.put(polity, pass.seats(),
				List.of(new Departure(SeatId.of(polity, id("general"), 0), FigureId.of(REGION, 1))));

		stores.put("seats", encode(SeatBookData.CODEC, seats));

		// The world's age (§A9). One int, and it is the one this test wants to see stay one int:
		// the pre-history dial is exactly the sort of world-scale record a per-figure stance table
		// would be attached to.
		stores.put("world_age", encode(WorldAge.CODEC, new WorldAge(300)));

		// What that founding was asked for and what it got (D11). Three scalars, and this scan is
		// what keeps them three: a record of the world's own creation is exactly where a per-figure
		// stance table would be hung if one ever escaped the derivation.
		stores.put("founding_outcome", encode(FoundingOutcome.CODEC,
				new FoundingOutcome(9, 7, ShortfallCause.NOWHERE_TO_STAND)));

		// What each live villager is (§9.1). Populated rather than encoded empty, because a table
		// keyed to a person and holding one id about them is the shape a stored stance would take
		// if it ever escaped the derivation — and a race id is a legal one, so the scan has to see
		// what a full row looks like.
		VillagerRaceData villagers = new VillagerRaceData();

		for (int ordinal = 0; ordinal < FIGURES; ordinal++) {
			villagers.assign(new UUID(SEED, ordinal), DWARF);
		}

		stores.put("villager_races", encode(VillagerRaceData.CODEC, villagers));
		return stores;
	}

	private static <T> String encode(Codec<T> codec, T value) {
		return codec.encodeStart(NbtOps.INSTANCE, value).getOrThrow().toString();
	}

	private static FigureDraft draft(int ordinal) {
		return FigureDraft.living(FigureId.of(REGION, ordinal), NAME, DWARF, 1102,
				Identifier.withDefaultNamespace("weaponsmith"), Optional.of(ORIGIN),
				Genome.EMPTY);
	}

	private static List<Path> sources() {
		try (Stream<Path> files = Files.walk(MAIN)) {
			return files.filter(path -> path.toString().endsWith(".java")).toList();
		} catch (IOException failure) {
			throw new UncheckedIOException("cannot walk " + MAIN.toAbsolutePath(), failure);
		}
	}

	private static String read(Path path) {
		try {
			return Files.readString(path);
		} catch (IOException failure) {
			throw new UncheckedIOException("cannot read " + path.toAbsolutePath(), failure);
		}
	}

	private static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath("dwarfcraft", path);
	}
}
