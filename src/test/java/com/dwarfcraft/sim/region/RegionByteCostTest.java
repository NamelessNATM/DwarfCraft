package com.dwarfcraft.sim.region;

import com.dwarfcraft.sim.actor.ActorRosterData;
import com.dwarfcraft.sim.birth.ConceptionQueue;
import com.dwarfcraft.sim.birth.ConceptionQueueData;
import com.dwarfcraft.sim.birth.PregnancyQueue;
import com.dwarfcraft.sim.birth.PregnancyQueueData;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.artifact.ArtifactLedger;
import com.dwarfcraft.sim.gene.Genome;
import com.dwarfcraft.sim.history.Chronicle;
import com.dwarfcraft.sim.history.WorldHistory;
import com.dwarfcraft.sim.marriage.MarriageQueue;
import com.dwarfcraft.sim.marriage.MarriageQueueData;
import com.dwarfcraft.sim.artifact.ArtifactLedgerData;
import com.dwarfcraft.sim.figure.DeathCauses;
import com.dwarfcraft.sim.figure.DeedCounts;
import com.dwarfcraft.sim.figure.Descent;
import com.dwarfcraft.sim.figure.FigureDraft;
import com.dwarfcraft.sim.figure.FigureLedger;
import com.dwarfcraft.sim.figure.FigureLedgerData;
import com.dwarfcraft.sim.figure.LinkKind;
import com.dwarfcraft.sim.figure.Relations;
import com.dwarfcraft.sim.figure.ShippedCounters;
import com.dwarfcraft.sim.figure.Relationship;
import com.dwarfcraft.sim.figure.Tombstone;
import com.dwarfcraft.sim.figure.TombstoneLedgerData;
import com.dwarfcraft.sim.harness.CensusRecord;
import com.dwarfcraft.sim.harness.PooledRegionStorage;
import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.RegionId;
import com.dwarfcraft.sim.id.SiteId;
import com.dwarfcraft.sim.name.Name;
import com.dwarfcraft.sim.population.PopulationPoolData;
import com.dwarfcraft.sim.seed.RegionSeedData;
import com.dwarfcraft.sim.work.ContentLedger;
import com.dwarfcraft.sim.work.CopyLedger;
import com.dwarfcraft.sim.work.CopyLedgerData;
import com.dwarfcraft.sim.work.ContentLedgerData;
import com.dwarfcraft.sim.figure.RelationLedger;
import com.dwarfcraft.sim.figure.RelationLedgerData;
import com.dwarfcraft.sim.figure.Counters;
import com.mojang.serialization.Codec;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.Identifier;

import org.junit.jupiter.api.Test;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;

/**
 * What one region costs on disk (Substrate open item 2, §S4.6).
 *
 * <p>512 was chosen as a middle and never measured, and the sizing bands under it were arithmetic
 * over a number nobody had produced. This produces it: a region's contents are built, committed
 * through the real commit stage into the real ledgers, and the save files those ledgers write are
 * encoded with their own codecs and gzipped exactly as {@code SavedDataStorage} writes them.
 *
 * <p><b>The measured quantity is a slope, not a total.</b> Save files carry fixed overhead — a
 * version stamp, a wrapper compound, a gzip header — and gzip's dictionary warms up over the first
 * few records. Committing an increasing number of identical-shaped regions and taking the marginal
 * bytes per region strips all of that out, and the per-count table below shows it converging.
 *
 * <p><b>Every store a region writes into is in the sum.</b> Six of them, and the count is the thing
 * to check when a store is added: the relation ledger spent a while being constructed by this
 * fixture and left out of the total, which is the failure mode a per-region figure has — it stays
 * plausible while quietly excluding whatever landed last.
 *
 * <p><b>One load is measured and three are stated.</b> {@link #MEASURED} is what a founding
 * actually leaves in the ledger, read out of a census run; the sizing constants are taken on it.
 * The other three predate there being a founding to read — they are derived from what §S3.6 says
 * bounds figure count, anchored on vanilla's own village density — and they are kept because they
 * still bound the question a census cannot answer, which is what a region costs after a player has
 * lived beside it and the live mint route (§S3.2) has been filling it for three centuries. Each is
 * written down with its derivation, and the log says which is which.
 *
 * <p>The bytes-per-record constants this produces are measurements; the per-region totals are those
 * constants times a population, and move when the population does — which is exactly what F2 did to
 * them by widening the notability cut.
 */
class RegionByteCostTest {
	/** The registry the notability cut reads (§S8.1). Loaded once: it asks per figure. */
	private static final Counters DECLARED = ShippedCounters.load();

	private static final Logger LOG = LoggerFactory.getLogger("dwarfcraft-bytes");

	private static final long WORLD_SEED = 0x5EED_0B17_C057_1234L;

	/**
	 * Region counts the slope is taken over. The headline number is the marginal between the last
	 * two — what one more region costs a save that already holds a lot of them — because the
	 * average over a small save flatters itself on gzip's dictionary and then loses that advantage
	 * as the ledger fills with incompressible ids. The per-count table shows the difference.
	 */
	private static final int[] SAMPLES = {0, 1, 2, 4, 8, 16, 32, 64, 128, 256};

	/** Villagers a settlement holds beyond the ones minted out of it, so no debit hits an empty pool. */
	private static final int STATISTICAL_SLACK = 40;

	/**
	 * The founding this fixture's loads are drawn from, read out of a file a census run rewrites
	 * ({@link com.dwarfcraft.sim.harness.CensusRecord}).
	 *
	 * <p><b>Read rather than written down, because the written-down version went stale twice.</b>
	 * The bonds-per-figure ratio used to be a literal here with a javadoc quoting the census that
	 * produced it — and a javadoc cannot be re-run. It survived births landing, which turned half of
	 * every link store into parentage, and then survived F2 widening the notability cut, which
	 * raised the recorded population it is a ratio against by 259%. It stayed plausible through
	 * both, which is the failure mode: a number that is merely stale looks exactly like a number
	 * that is right. This one either is the current census's or fails to load.
	 */
	private static final CensusRecord CENSUS = CensusRecord.load();

	/**
	 * Friendships, rivalries and marriages per <em>recorded</em> figure, at the census's rate.
	 *
	 * <p>Per recorded figure rather than per simulated one, because the ledger only ever holds the
	 * ones the cut kept. A link outlives the cut its endpoints did not (§5.2), so the ratio is a
	 * property of the store and not of who survived.
	 */
	private static final double SOCIAL_BONDS_PER_FIGURE = CENSUS.socialBondsPerRecordedFigure();

	/**
	 * Parentage rows per recorded figure, at the census's rate, and the reason this is a second
	 * number rather than part of the one above.
	 *
	 * <p><b>A social bond and a parentage row enter the store through different doors.</b> A meeting
	 * is one row through {@code Relations#relate}; a birth is two rows through {@code Descent#record}
	 * (§5.2). The old constant was one figure because nothing wrote parentage — the note under it
	 * said so, and said the number would move when births landed. Births landed: parentage is now
	 * 55.8% of every link in the census, and a fixture writing that total through the social door
	 * would measure a store that does not exist.
	 */
	private static final double PARENTAGE_ROWS_PER_FIGURE = CENSUS.parentageRowsPerRecordedFigure();

	/**
	 * Endpoint slots per socially bonded figure, from the same census. The web is concentrated —
	 * most of a region's cast is in no friendship at all and the ones who are are in several — and
	 * drawing the fixture's links across every figure instead would hand gzip a different set of
	 * repeated ids than a real save holds.
	 */
	private static final double LINKS_PER_BONDED_FIGURE = CENSUS.linksPerSociallyBondedFigure();

	/**
	 * The non-parentage kinds the census found, commonest first. A kind is a serialized string on
	 * every row, so writing the census's total in the wrong mix measures the wrong bytes.
	 */
	private static final List<LinkKind> BOND_KINDS = CENSUS.socialKindsByCount();

	private static final Identifier DWARF = id("dwarf");
	private static final Identifier HUMAN = id("human");

	private static final List<Identifier> PROFESSIONS = List.of(
			id("mason"), id("smith"), id("farmer"), id("brewer"), id("miner"),
			id("weaver"), id("fisher"), id("fletcher"), id("scribe"), id("cartwright"));

	/** Deeds the filter treats as a trace (§S7.4), so a dead figure is actually kept. */
	private static final List<Identifier> TRACES = DECLARED.ids();

	private static final Identifier LANGUAGE = id("dwarvish");
	private static final Identifier PERSON = id("person");
	private static final Identifier NOUN = id("noun");
	private static final Identifier ADJECTIVE = id("adjective");

	/**
	 * Name concepts, at the length the shipped lexicon uses. Names are two identifiers per part and
	 * every figure carries one, so concept path length is a real per-figure cost rather than a
	 * detail of the fixture.
	 */
	private static final List<Identifier> CONCEPTS = List.of(
			id("iron"), id("mountain"), id("hammer"), id("gold"), id("stone"),
			id("deep"), id("ember"), id("anvil"), id("granite"), id("torch"),
			id("bronze"), id("furnace"), id("silver"), id("cavern"), id("bright"),
			id("copper"), id("obsidian"), id("bulwark"), id("quarry"), id("kindled"));

	/**
	 * What a region holds, and why.
	 *
	 * <p>Sites are anchored on vanilla: villages generate on a 34-chunk spacing, so a 32×32-chunk
	 * region averages just under one. Figures follow §S3.6 — a settlement employs as many people as
	 * it has workstations, ~20 in a plains village, and a working life of ~40 years turns those over
	 * ~2.5 times a century.
	 */
	private record Load(String name, int sitesPerRegion, int figuresPerSite, String derivation) {
		int figuresPerRegion() {
			return sitesPerRegion * figuresPerSite;
		}

		/** Friendships, rivalries and marriages the region's pass left behind (§A4 stage 8). */
		int socialBondsPerRegion() {
			return (int) Math.round(figuresPerRegion() * SOCIAL_BONDS_PER_FIGURE);
		}

		/**
		 * Figures the region records a lineage for. Two rows each — a mother and a father — so this
		 * is half the parentage rate, and the rows themselves are written by {@code Descent#record}.
		 */
		int childrenPerRegion() {
			return (int) Math.round(figuresPerRegion() * PARENTAGE_ROWS_PER_FIGURE / 2.0);
		}

		/** Every row in the region's link store, however it got written. */
		int bondsPerRegion() {
			return socialBondsPerRegion() + 2 * childrenPerRegion();
		}

		/**
		 * How many of the region's figures the social links are spread over, at the census's rate,
		 * floored at a set {@link #bond} can actually lay that many distinct pairs across.
		 *
		 * <p><b>Why the floor is computed and not a literal 2.</b> The rate and the floor are
		 * independent of each other, and the census moved them past each other. A two-figure set
		 * holds no pair the stride scheme can reach — {@code stride <= (bonded - 1) / 2} is an
		 * empty range at two — so the old floor's smallest set had zero capacity, and the lightest
		 * load asking for any link at all threw rather than measured. That went unseen only because
		 * the concentration used to round to three on every load; at 6.23 ends per bonded figure
		 * the cold band rounds to two and it fires.
		 *
		 * <p>So the floor asks the writer what it can hold instead of guessing. Spreading a load's
		 * links a figure or two wider than the census's concentration is a real distortion, but it
		 * is bounded, it only touches the loads too light to realise the ratio, and the alternative
		 * is not a truer measurement — it is no measurement.
		 */
		int bondedFiguresPerRegion() {
			int bonded = (int) Math.round(2 * socialBondsPerRegion() / LINKS_PER_BONDED_FIGURE);
			return Math.min(figuresPerRegion(),
					Math.max(smallestSetHolding(socialBondsPerRegion()), bonded));
		}

		/**
		 * The fewest figures {@link #bond} can write {@code links} distinct pairs over: it walks
		 * strides 1 through {@code (n - 1) / 2}, and each stride gives {@code n} pairs in each of
		 * the census's kinds. Three is where the walk starts, since anything smaller has no stride.
		 */
		private static int smallestSetHolding(int links) {
			int n = 3;

			while ((n - 1) / 2 * n * BOND_KINDS.size() < links) {
				n++;
			}

			return n;
		}
	}

	/** A region entered cold at year 300: 300 years caught up, and only the notable committed. */
	private static final Load COLD = new Load("cold catch-up", 1, 15,
			"1 village, 300 years of turnover (~150 lives), ~10% left a trace (§S7.4)");

	/** A region lived beside for 300 years: everyone who ever took a profession is in the ledger. */
	private static final Load WITNESSED = new Load("witnessed 300y", 1, 150,
			"1 village x 20 workstations x 2.5 turnovers/century x 3 centuries (§S3.6, §S7.4)");

	/** The bad case: three settlements, all witnessed. Not typical; it is what bounds the band. */
	private static final Load DENSE = new Load("dense witnessed", 3, 150,
			"3 settlements in one region, each witnessed for 300 years");

	/**
	 * The load a founding actually produces, which the three above predate.
	 *
	 * <p>They were derived from §S3.6 because no History system existed to read one off — the class
	 * note says so. One exists now, and it disagrees with the model: a census region records 25
	 * figures where the witnessed band assumes 150. The band is not wrong so much as answering a
	 * different question — it is what a region costs if a player lives beside it for three centuries
	 * of a world that keeps minting through the live route (§S3.2) — but it is the wrong thing to
	 * derive a save-size estimate from, because a founding does not produce it.
	 *
	 * <p>This one is what the sizing constants are taken on, and it is the only load in this file
	 * whose figure count is measured rather than argued.
	 */
	private static final Load MEASURED = new Load("census founding", 1,
			(int) Math.round(CENSUS.recordedFiguresPerRegion()),
			CENSUS.describe() + ", " + CENSUS.figuresRecorded() + " recorded over "
					+ CENSUS.civilizedRegions() + " civilized regions");

	/**
	 * The number open item 2 asked for. Everything else in this class exists to make it defensible.
	 */
	@Test
	void aRegionCostsAMeasuredNumberOfBytesOnDisk() {
		Measured founding = measure(MEASURED);
		Measured cold = measure(COLD);
		Measured witnessed = measure(WITNESSED);
		Measured dense = measure(DENSE);
		List<Measured> all = List.of(founding, cold, witnessed, dense);

		LOG.info("region = {}x{} blocks ({} chunks a side)",
				RegionPos.SIZE_BLOCKS, RegionPos.SIZE_BLOCKS, RegionPos.SIZE_CHUNKS);
		LOG.info("loads drawn from {}: {} social bonds and {} parentage rows per recorded figure, "
						+ "social web {} ends per bonded figure, kinds {}",
				CENSUS.describe(), String.format("%.3f", SOCIAL_BONDS_PER_FIGURE),
				String.format("%.3f", PARENTAGE_ROWS_PER_FIGURE),
				String.format("%.2f", LINKS_PER_BONDED_FIGURE), BOND_KINDS);

		for (Measured measured : all) {
			LOG.info("{}: {} sites + {} figures + {} social bonds + {} lineages per region "
							+ "-> {} B/region marginal on disk "
							+ "({} B averaged over a small save, {} B uncompressed), "
							+ "{} B/figure on disk; {}",
					measured.load().name(), measured.load().sitesPerRegion(),
					measured.load().figuresPerRegion(), measured.load().socialBondsPerRegion(),
					measured.load().childrenPerRegion(),
					measured.compressedPerRegion(),
					measured.averagePerRegion(), measured.rawPerRegion(),
					measured.compressedPerFigure(), measured.load().derivation());
		}

		for (Measured measured : all) {
			LOG.info("{} convergence (regions -> B/region on disk): {}",
					measured.load().name(), measured.convergence());
		}

		// What the sizing constants are taken on, said in the units they are written in: the
		// per-figure rate, and the whole census world's save as a check that the estimate composed
		// from it lands on the founding it claims to describe.
		LOG.info("SIZING: BYTES_PER_FIGURE_ON_DISK = {} B, measured on {}",
				founding.compressedPerFigure(), MEASURED.derivation());
		LOG.info("SIZING: the whole census world is {} recorded figures over {} regions "
						+ "-> {} MB at the per-figure rate, {} MB at the per-region rate",
				CENSUS.figuresRecorded(), CENSUS.civilizedRegions(),
				megabytes(CENSUS.figuresRecorded() * founding.compressedPerFigure()),
				megabytes((long) CENSUS.civilizedRegions() * founding.compressedPerRegion()));

		// What the number is for: a world someone has actually walked across.
		for (int radius : new int[] {8, 32, 64}) {
			int regions = (2 * radius + 1) * (2 * radius + 1);
			int blocks = (2 * radius + 1) * RegionPos.SIZE_BLOCKS;
			LOG.info("{} blocks explored ({} regions): {} MB cold, {} MB witnessed, {} MB dense",
					blocks, regions,
					megabytes(regions * cold.compressedPerRegion()),
					megabytes(regions * witnessed.compressedPerRegion()),
					megabytes(regions * dense.compressedPerRegion()));
		}

		// A region that stayed the same shape cannot have changed cost. These bands are wide on
		// purpose: they catch a field added to Figure without anyone noticing what it costs at
		// world scale, not a byte of jitter.
		assertTrue(witnessed.compressedPerRegion() > 0, "the measurement measured nothing");
		assertTrue(witnessed.compressedPerFigure() < 200,
				() -> "a figure costs " + witnessed.compressedPerFigure() + " B on disk, up from ~60");
		assertTrue(dense.compressedPerRegion() < 256 * 1024,
				() -> "the dense band costs " + dense.compressedPerRegion() + " B/region");

		// Per-figure cost must not depend on how much history a region holds: if it does, the
		// per-region totals cannot be composed from a population estimate at all.
		assertTrue(Math.abs(dense.compressedPerFigure() - witnessed.compressedPerFigure())
						< witnessed.compressedPerFigure() / 2 + 8,
				() -> "per-figure cost moved with density: " + witnessed.compressedPerFigure()
						+ " B at " + witnessed.load().figuresPerRegion() + " figures vs "
						+ dense.compressedPerFigure() + " B at " + dense.load().figuresPerRegion());
	}

	/**
	 * §S8.3 quotes 64–128 bytes for a stub without having measured one. Nothing strips today, so
	 * this is the cost of the option rather than of anything in a current save — but it is the
	 * number the sizing bands would move to if a stripper ever ran.
	 */
	@Test
	void aTombstoneCostsWhatSection8Point3Claims() {
		int stubs = 20_000;
		Sizes empty = stubs(0);
		Sizes full = stubs(stubs);
		long raw = (full.raw() - empty.raw()) / stubs;
		long compressed = (full.compressed() - empty.compressed()) / stubs;

		LOG.info("tombstone stub: {} B uncompressed, {} B on disk (§S8.3 claims 64-128 B)",
				raw, compressed);

		assertTrue(raw > 0 && raw < 256, () -> "a stub encodes to " + raw + " B uncompressed");
	}

	/**
	 * What changing {@link RegionPos#SIZE_CHUNKS} would actually cost, which is the question open
	 * item 2 was really asking.
	 *
	 * <p>Everything a region persists is content — figures and sites — and content scales with
	 * world area, not with how the grid is cut. The only thing that scales with region <em>count</em>
	 * is the write-back entry, measured here. Halving the region edge quadruples the number of those
	 * entries and leaves every other byte where it was, so bytes do not argue for or against 512:
	 * the argument has to be made on generation granularity and eviction churn instead.
	 */
	@Test
	void regionSizeMovesOnlyTheFixedPerRegionCost() {
		int entries = 20_000;
		Sizes empty = states(0);
		Sizes full = states(entries);
		long raw = (full.raw() - empty.raw()) / entries;
		long compressed = (full.compressed() - empty.compressed()) / entries;

		long witnessedPerRegion = measure(WITNESSED).compressedPerRegion();
		int area = 4096;

		LOG.info("region write-back entry: {} B uncompressed, {} B on disk", raw, compressed);

		for (int edge : new int[] {256, 512, 1024}) {
			int regions = (area / edge) * (area / edge);
			double contentScale = (double) (edge * edge) / (RegionPos.SIZE_BLOCKS * RegionPos.SIZE_BLOCKS);
			long content = Math.round(regions * witnessedPerRegion * contentScale);
			LOG.info("{} blocks of witnessed world at a {}-block region edge: {} regions, "
							+ "{} B content + {} B write-back entries",
					area, edge, regions, content, regions * compressed);
		}

		assertTrue(compressed * 64 < witnessedPerRegion,
				() -> "a write-back entry costs " + compressed + " B against " + witnessedPerRegion
						+ " B of content, which is no longer negligible; region size now has a "
						+ "byte cost and §S4.6 needs revisiting");
	}

	/**
	 * What the link store costs per link, and what that makes of the budget it was never in.
	 *
	 * <p>The store is measured on its own as well as inside the save because the two questions it
	 * has to answer differ: the save says what a region costs today, and this says what a row costs.
	 *
	 * <p>Births were what that re-budget was waiting for, and they have landed. The store used to
	 * scale with encounters; parentage is now the majority of every link in it, and it scales with
	 * population instead — which is the thing to watch, because nothing bounds a link store's row
	 * count the way a site's workstations bound its headcount.
	 */
	@Test
	void aLinkCostsAMeasuredNumberOfBytes() {
		int count = 20_000;
		Sizes empty = links(0);
		Sizes full = links(count);
		long raw = (full.raw() - empty.raw()) / count;
		long compressed = (full.compressed() - empty.compressed()) / count;

		double bondsPerCensusRegion = CENSUS.bonds() / (double) CENSUS.civilizedRegions();

		LOG.info("relationship: {} B uncompressed, {} B on disk", raw, compressed);
		LOG.info("a census region holds {} bonds -> {} B/region of link store; "
						+ "the witnessed fixture holds {} -> {} B",
				String.format("%.1f", bondsPerCensusRegion),
				Math.round(bondsPerCensusRegion * compressed), WITNESSED.bondsPerRegion(),
				WITNESSED.bondsPerRegion() * compressed);
		LOG.info("a birth writes two parentage rows (§5.2): {} B on disk per child born, and the "
						+ "census says that is {}% of every link in the store",
				2 * compressed,
				String.format("%.1f", 100.0 * CENSUS.parentageBonds() / CENSUS.bonds()));

		assertTrue(raw > 0 && raw < 256, () -> "a link encodes to " + raw + " B uncompressed");

		// Two ids, a kind and an int (§S6.2). If a link ever costs what a figure does, it is
		// carrying something a link should not, and a store nothing bounds the row count of is the
		// wrong place for it.
		long perFigure = measure(WITNESSED).compressedPerFigure();
		assertTrue(compressed < perFigure,
				() -> "a link costs " + compressed + " B on disk against a figure's " + perFigure
						+ " B; the link store is no longer the cheap tier §S6.2 keeps always-loaded");
	}

	/** A link store of {@code count} links, at the census's concentration, sized as its own file. */
	private static Sizes links(int count) {
		RelationLedgerData data = new RelationLedgerData();
		RelationLedger ledger = new RelationLedger(data);
		int figures = Math.max(2, (int) Math.round(2 * count / LINKS_PER_BONDED_FIGURE));
		int written = 0;

		for (int stride = 1; stride <= (figures - 1) / 2 && written < count; stride++) {
			for (LinkKind kind : BOND_KINDS) {
				for (int i = 0; i < figures && written < count; i++) {
					ledger.install(new Relationship(figure(i), figure((i + stride) % figures), kind,
							1 + (written * 37) % 300));
					written++;
				}
			}
		}

		return sizes(RelationLedgerData.CODEC, data);
	}

	/** A figure of the {@code i}th region, so ids are as spread across regions as a real store's. */
	private static FigureId figure(int i) {
		return FigureId.of(RegionId.of(WORLD_SEED, i % 64, i / 64), i);
	}

	/** A write-back file holding {@code count} regions' baselines, sized as its own file. */
	private static Sizes states(int count) {
		RegionStateData data = new RegionStateData();

		for (int i = 0; i < count; i++) {
			RegionState state = new RegionState();
			state.markSimulated(300 + i % 200);
			data.flush(new RegionPos(i % 512, i / 512), state);
		}

		return sizes(RegionStateData.CODEC, data);
	}

	/** A stub ledger of {@code count} entries, sized as its own file. */
	private static Sizes stubs(int count) {
		TombstoneLedgerData ledger = new TombstoneLedgerData();

		for (int i = 0; i < count; i++) {
			ledger.append(new Tombstone(FigureId.of(RegionId.of(WORLD_SEED, i % 64, i / 64), i),
					name(i), 100 + i % 400, OptionalInt.of(600 + i % 400), Optional.empty()));
		}

		return sizes(TombstoneLedgerData.CODEC, ledger);
	}

	/** Builds {@code regions} regions of {@code load}, commits them, and measures the save. */
	private Measured measure(Load load) {
		List<Long> compressed = new ArrayList<>(SAMPLES.length);
		List<Long> raw = new ArrayList<>(SAMPLES.length);
		List<String> convergence = new ArrayList<>(SAMPLES.length);

		for (int sample : SAMPLES) {
			Sizes sizes = save(sample, load);
			compressed.add(sizes.compressed());
			raw.add(sizes.raw());

			if (sample > 0) {
				convergence.add(sample + ":" + (sizes.compressed() - compressed.getFirst()) / sample);
			}
		}

		int last = SAMPLES.length - 1;
		int step = SAMPLES[last] - SAMPLES[last - 1];
		long compressedPerRegion = (compressed.get(last) - compressed.get(last - 1)) / step;
		long rawPerRegion = (raw.get(last) - raw.get(last - 1)) / step;
		long averagePerRegion = (compressed.get(last) - compressed.getFirst()) / SAMPLES[last];

		return new Measured(load, compressedPerRegion, rawPerRegion, averagePerRegion,
				compressedPerRegion / load.figuresPerRegion(), String.join(" ", convergence));
	}

	/**
	 * A whole world's simulation save after {@code regions} regions have been generated and
	 * committed. Every store a region writes into is included, so nothing a region costs is left
	 * out by being in a file this test forgot about.
	 */
	private Sizes save(int regions, Load load) {
		PopulationPoolData pools = new PopulationPoolData();
		FigureLedgerData figureData = new FigureLedgerData();
		TombstoneLedgerData tombstones = new TombstoneLedgerData();
		FigureLedger ledger = new FigureLedger(figureData, tombstones, new PooledRegionStorage(pools));
		ContentLedger content = new ContentLedger(new ContentLedgerData());
		RelationLedgerData relations = new RelationLedgerData();
		RegionCommitter committer = new RegionCommitter(ledger,
			Chronicle.inMemory(WorldHistory.EMPTY), content,
			new CopyLedger(content, new CopyLedgerData()),
			new ArtifactLedger(new ArtifactLedgerData()), new RelationLedger(relations),
			new MarriageQueue(new MarriageQueueData()),
			new ConceptionQueue(new ConceptionQueueData()),
			new PregnancyQueue(new PregnancyQueueData()), new ActorRosterData(), pools,
			NotabilityFilter.declaredBy(() -> DECLARED), RegionOwners.nobody());
		RegionStateData states = new RegionStateData();
		RegionSeedData seeds = new RegionSeedData();

		for (int i = 0; i < regions; i++) {
			RegionPos pos = new RegionPos(i % 16, i / 16);
			committer.commit(build(pos, load));

			// A region that ran years is dirty and writes its baseline back (§S6.4). This is the
			// only per-region fixed cost in the save; everything else scales with content.
			RegionState state = new RegionState();
			state.markSimulated(300);
			states.flush(pos, state);
		}

		return sizes(FigureLedgerData.CODEC, figureData)
				.plus(sizes(TombstoneLedgerData.CODEC, tombstones))
				.plus(sizes(PopulationPoolData.CODEC, pools))
				.plus(sizes(RegionStateData.CODEC, states))
				.plus(sizes(RegionSeedData.CODEC, seeds))
				.plus(sizes(RelationLedgerData.CODEC, relations));
	}

	/**
	 * One region's generation output, built through the real scratch buffer so ids are derived from
	 * {@code (regionId, ordinal)} exactly as a worker would derive them — id bytes are a third of a
	 * figure's record and a fixture that invented them would measure the wrong thing.
	 */
	private GeneratedRegion build(RegionPos pos, Load load) {
		RegionId region = pos.id(WORLD_SEED);
		RegionScratch scratch = new RegionScratch(pos, region, true);
		List<SiteId> sites = new ArrayList<>(load.sitesPerRegion());

		for (int s = 0; s < load.sitesPerRegion(); s++) {
			SiteId site = scratch.nextSiteId();
			int villagers = load.figuresPerSite() + STATISTICAL_SLACK;
			sites.add(site);
			// One people per settlement (§59.5). The races alternate across sites so the pool's
			// bytes still carry more than one identifier in the world being measured.
			scratch.addSite(new SiteDraft(site, s % 2 == 0 ? DWARF : HUMAN,
					villagers + STATISTICAL_SLACK));
		}

		List<FigureId> committed = new ArrayList<>(load.figuresPerRegion());

		for (int s = 0; s < load.sitesPerRegion(); s++) {
			SiteId site = sites.get(s);
			// Whoever this settlement is of: a figure is drawn out of its headcount, so a figure of
			// another people could not be paid for here (§59.5).
			Identifier people = s % 2 == 0 ? DWARF : HUMAN;

			for (int f = 0; f < load.figuresPerSite(); f++) {
				int i = s * load.figuresPerSite() + f;
				FigureId figureId = scratch.nextFigureId();

				// The witnessed case is mostly dead people with a trace (§S7.4) and a living
				// workforce on top: a region's ledger entry is dominated by its history, not by
				// whoever happens to be alive when the player walks in.
				boolean alive = f >= load.figuresPerSite() - Math.min(20, load.figuresPerSite() / 3);
				int birth = 1 + (i * 7) % 280;

				// Descent from two earlier figures in this same batch, which the upward closure
				// (§S7.5) keeps. It is two links and no bytes on the record (§5.2), which is
				// exactly the cost this fixture is here to measure.
				//
				// How many carry one is the census's rate, spread evenly rather than taken at a
				// stride: a stride has to round to a whole number of figures and the rate does not,
				// and at the loads here that rounding is worth a few percent of the link store.
				int children = load.childrenPerRegion();
				int figures = load.figuresPerRegion();

				if (i >= 2 && (long) i * children / figures != (long) (i - 1) * children / figures) {
					Descent.record(scratch.scope().relations(), figureId, committed.get(i - 1),
							committed.get(i - 2), birth);
				}

				scratch.addFigure(site, new FigureDraft(figureId, name(i),
						people, birth,
						alive ? OptionalInt.empty() : OptionalInt.of(birth + 40 + i % 30),
						alive ? Optional.empty() : Optional.of(DeathCauses.OLD_AGE),
						PROFESSIONS.get(i % PROFESSIONS.size()), Optional.of(site), Optional.empty(),
						alive ? DeedCounts.EMPTY : deeds(i), Genome.EMPTY));
				committed.add(figureId);
			}
		}

		bond(scratch, committed, load);
		scratch.recordSimulatedTo(300);
		return scratch.freeze();
	}

	/**
	 * The links the region's three centuries left behind, written through the pass's own book so
	 * they arrive at the commit stage the way a real founding's do.
	 *
	 * <p>Pairs are taken at a fixed stride around the bonded subset, which gives every link two
	 * distinct endpoints and no pair twice — a duplicate would be swallowed by the book's keying
	 * (§S4.5) and the region would quietly measure fewer links than the census says it holds.
	 *
	 * <p>The parentage rows are not written here: they go in through {@code Descent#record} while
	 * the figures are built, because that is the door a birth uses.
	 */
	private void bond(RegionScratch scratch, List<FigureId> figures, Load load) {
		int bonded = load.bondedFiguresPerRegion();
		int target = load.socialBondsPerRegion();
		Relations relations = scratch.scope().relations();
		int written = 0;

		for (int stride = 1; stride <= (bonded - 1) / 2 && written < target; stride++) {
			for (LinkKind kind : BOND_KINDS) {
				for (int i = 0; i < bonded && written < target; i++) {
					// Spread over the span rather than all in one year: `since` is an int per link
					// and a column of identical years is the one thing gzip would flatter.
					relations.relate(figures.get(i), kind, figures.get((i + stride) % bonded),
							1 + (written * 37) % 300);
					written++;
				}
			}
		}

		if (written < target) {
			throw new IllegalStateException(load.name() + " wanted " + target + " bonds over "
					+ bonded + " figures, which cannot hold that many distinct pairs; only "
					+ written + " were written and the measurement would understate the store");
		}
	}

	/** A two-part name, the shape every figure and stub carries. */
	private static Name name(int i) {
		return new Name(LANGUAGE, PERSON, List.of(
				new Name.Part(CONCEPTS.get(i % CONCEPTS.size()), ADJECTIVE),
				new Name.Part(CONCEPTS.get((i * 13 + 5) % CONCEPTS.size()), NOUN)));
	}

	/** One qualifying trace, plus a second tally on some, since deeds are counts and not a list. */
	private static DeedCounts deeds(int i) {
		DeedCounts deeds = DeedCounts.of(TRACES.get(i % TRACES.size()), 1 + i % 3);
		return i % 5 == 0 ? deeds.plus(TRACES.get((i + 2) % TRACES.size()), 1) : deeds;
	}

	/**
	 * The file a store writes: its codec's output wrapped and gzipped, which is what
	 * {@code SavedDataStorage} does. Compressed is the disk number; raw is what the same records
	 * cost before gzip gets at the repetition in them.
	 */
	private static <T> Sizes sizes(Codec<T> codec, T value) {
		Tag encoded = codec.encodeStart(NbtOps.INSTANCE, value).getOrThrow();
		CompoundTag file = new CompoundTag();
		file.put("data", encoded);

		try {
			ByteArrayOutputStream compressed = new ByteArrayOutputStream();
			NbtIo.writeCompressed(file, compressed);

			ByteArrayOutputStream raw = new ByteArrayOutputStream();

			try (DataOutputStream out = new DataOutputStream(raw)) {
				NbtIo.write(file, out);
			}

			return new Sizes(compressed.size(), raw.size());
		} catch (IOException e) {
			throw new UncheckedIOException("could not size " + value.getClass().getSimpleName(), e);
		}
	}

	private static String megabytes(long bytes) {
		return String.format("%.1f", bytes / (1024.0 * 1024.0));
	}

	private static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath("dwarfcraft", path);
	}

	private record Sizes(long compressed, long raw) {
		Sizes plus(Sizes other) {
			return new Sizes(compressed + other.compressed, raw + other.raw);
		}
	}

	private record Measured(Load load, long compressedPerRegion, long rawPerRegion,
			long averagePerRegion, long compressedPerFigure, String convergence) {
	}
}
