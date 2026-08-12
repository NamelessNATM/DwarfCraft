package com.dwarfcraft.sim.region;

import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.artifact.ArtifactLedger;
import com.dwarfcraft.sim.artifact.ArtifactLedgerData;
import com.dwarfcraft.sim.figure.DeathCauses;
import com.dwarfcraft.sim.figure.DeedCounts;
import com.dwarfcraft.sim.figure.Figure;
import com.dwarfcraft.sim.figure.FigureDraft;
import com.dwarfcraft.sim.figure.FigureLedger;
import com.dwarfcraft.sim.figure.FigureLedgerData;
import com.dwarfcraft.sim.figure.Tombstone;
import com.dwarfcraft.sim.figure.TombstoneLedgerData;
import com.dwarfcraft.sim.harness.PooledRegionStorage;
import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.RegionId;
import com.dwarfcraft.sim.id.SiteId;
import com.dwarfcraft.sim.name.Name;
import com.dwarfcraft.sim.population.PopulationPoolData;
import com.dwarfcraft.sim.population.PopulationPoolData.Headcount;
import com.dwarfcraft.sim.seed.RegionSeedData;
import com.dwarfcraft.sim.work.ContentLedger;
import com.dwarfcraft.sim.work.CopyLedger;
import com.dwarfcraft.sim.work.CopyLedgerData;
import com.dwarfcraft.sim.work.ContentLedgerData;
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
 * <p><b>The content model is stated, not discovered.</b> No History system exists yet
 * ({@link AnnualPass#standard()} runs no steps), so a real generated region commits nothing and
 * would measure zero. The loads below are therefore derived from what §S3.6 says bounds figure
 * count — job sites — anchored on vanilla's own village density, and each is written down with its
 * derivation. The bytes-per-record constants this produces are measurements; the per-region totals
 * are those constants times a stated population, and move when the population model does.
 */
class RegionByteCostTest {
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

	private static final Identifier DWARF = id("dwarf");
	private static final Identifier HUMAN = id("human");

	private static final List<Identifier> PROFESSIONS = List.of(
			id("mason"), id("smith"), id("farmer"), id("brewer"), id("miner"),
			id("weaver"), id("fisher"), id("fletcher"), id("scribe"), id("cartwright"));

	/** Deeds the placeholder filter treats as a trace (§S7.4), so a dead figure is actually kept. */
	private static final List<Identifier> TRACES =
			List.copyOf(NotabilityFilter.PLACEHOLDER_TRACES);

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
	 * The number open item 2 asked for. Everything else in this class exists to make it defensible.
	 */
	@Test
	void aRegionCostsAMeasuredNumberOfBytesOnDisk() {
		Measured cold = measure(COLD);
		Measured witnessed = measure(WITNESSED);
		Measured dense = measure(DENSE);

		LOG.info("region = {}x{} blocks ({} chunks a side)",
				RegionPos.SIZE_BLOCKS, RegionPos.SIZE_BLOCKS, RegionPos.SIZE_CHUNKS);

		for (Measured measured : List.of(cold, witnessed, dense)) {
			LOG.info("{}: {} sites + {} figures per region -> {} B/region marginal on disk "
							+ "({} B averaged over a small save, {} B uncompressed), "
							+ "{} B/figure on disk; {}",
					measured.load().name(), measured.load().sitesPerRegion(),
					measured.load().figuresPerRegion(), measured.compressedPerRegion(),
					measured.averagePerRegion(), measured.rawPerRegion(),
					measured.compressedPerFigure(), measured.load().derivation());
		}

		for (Measured measured : List.of(cold, witnessed, dense)) {
			LOG.info("{} convergence (regions -> B/region on disk): {}",
					measured.load().name(), measured.convergence());
		}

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
		RegionCommitter committer = new RegionCommitter(ledger, content,
			new CopyLedger(content, new CopyLedgerData()),
			new ArtifactLedger(new ArtifactLedgerData()), pools);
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
				.plus(sizes(RegionSeedData.CODEC, seeds));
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
			scratch.addSite(new SiteDraft(site, villagers + STATISTICAL_SLACK,
					List.of(new Headcount(DWARF, villagers - villagers / 4),
							new Headcount(HUMAN, villagers / 4))));
		}

		List<FigureId> committed = new ArrayList<>(load.figuresPerRegion());

		for (int s = 0; s < load.sitesPerRegion(); s++) {
			SiteId site = sites.get(s);

			for (int f = 0; f < load.figuresPerSite(); f++) {
				int i = s * load.figuresPerSite() + f;
				FigureId figureId = scratch.nextFigureId();

				// The witnessed case is mostly dead people with a trace (§S7.4) and a living
				// workforce on top: a region's ledger entry is dominated by its history, not by
				// whoever happens to be alive when the player walks in.
				boolean alive = f >= load.figuresPerSite() - Math.min(20, load.figuresPerSite() / 3);
				int birth = 1 + (i * 7) % 280;

				// Descent from two earlier figures in this same batch, which the upward closure
				// (§S7.5) keeps. Roughly a third carry it; a lineage every figure had would
				// overstate the cost, and none would understate it.
				Optional<Figure.Parentage> parentage = i >= 2 && i % 3 == 0
						? Optional.of(new Figure.Parentage(committed.get(i - 1), committed.get(i - 2)))
						: Optional.empty();

				scratch.addFigure(site, new FigureDraft(figureId, name(i),
						i % 4 == 0 ? HUMAN : DWARF, birth,
						alive ? OptionalInt.empty() : OptionalInt.of(birth + 40 + i % 30),
						alive ? Optional.empty() : Optional.of(DeathCauses.OLD_AGE),
						PROFESSIONS.get(i % PROFESSIONS.size()), Optional.of(site), parentage,
						alive ? DeedCounts.EMPTY : deeds(i)));
				committed.add(figureId);
			}
		}

		scratch.recordSimulatedTo(300);
		return scratch.freeze();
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
