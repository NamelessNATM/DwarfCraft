package com.dwarfcraft.sim.work;

import static org.junit.jupiter.api.Assertions.assertFalse;

import com.dwarfcraft.DwarfCraft;
import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.SiteId;
import com.dwarfcraft.sim.lexicon.ShippedLexicon;
import com.dwarfcraft.sim.name.ShippedNameTypes;
import com.dwarfcraft.sim.race.ShippedRaces;
import com.dwarfcraft.sim.random.RandomScope;
import com.dwarfcraft.sim.region.AnnualPass;
import com.dwarfcraft.sim.region.CatchUpSpan;
import com.dwarfcraft.sim.region.GeneratedRegion;
import com.dwarfcraft.sim.region.RegionPos;
import com.dwarfcraft.sim.region.RegionScope;
import com.dwarfcraft.sim.region.RegionScratch;
import com.dwarfcraft.sim.region.RegionSites;
import com.dwarfcraft.sim.region.RegionState;
import com.dwarfcraft.sim.region.RegionTables;
import com.dwarfcraft.sim.seed.RegionSeeds;
import com.dwarfcraft.sim.sizing.CivDensity;
import com.dwarfcraft.sim.sizing.WorldShape;
import com.dwarfcraft.sim.sizing.WorldSize;
import com.dwarfcraft.sim.skeleton.Skeleton;
import com.dwarfcraft.sim.skeleton.SkeletonGenerator;
import com.dwarfcraft.sim.text.ShippedTextSets;
import com.dwarfcraft.sim.text.TextSets;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

/**
 * What a whole founding writes, reported rather than asserted (§2.4).
 *
 * <p>The counterpart to {@code FoundingCensusTest}, which counts people: this one counts works, the
 * copying that spreads them, and — the number it exists for — <b>how many one author wrote</b>. The
 * per-author cap was deleted rather than re-tuned, because it bounded DF's count of carried
 * artifacts and not authorship, so what is wanted is not the mean but the tail. A mean moves by a
 * fraction of a book when a cap of three comes off and says nothing; the largest back catalogue in
 * the world is the quantity the cap was believed to be holding down, and it is the quantity the
 * profession gate will actually hold down when it lands.
 *
 * <p><b>Off unless asked for</b>, for {@code FoundingCensusTest}'s reason — a whole-world founding
 * is not a build step. Gradle inherits the environment into the test JVM and does not forward
 * {@code -D}:
 *
 * <pre>DWARFCRAFT_WORK_CENSUS=1 DWARFCRAFT_WORK_CENSUS_OUT=/tmp/works.txt \
 *     ./gradlew test --tests '*FoundingLiteratureCensusTest'</pre>
 *
 * <p><b>Small/normal/200y, not the people census's dials.</b> This is the founding the changelog's
 * earlier literature figures were taken at, and a count of books read against a different span
 * would report the span rather than the change. The tables are the shipped ones including forms and
 * text sets, because titling draws and a founding run without them is a different stream.
 */
class FoundingLiteratureCensusTest {
	private static final Logger LOGGER = LoggerFactory.getLogger(DwarfCraft.MOD_ID);

	/** The seed the other censuses found at, so all of them are reading the same world. */
	private static final long WORLD_SEED = seed();

	private static long seed() {
		String override = System.getenv("DWARFCRAFT_CENSUS_SEED");
		return override == null ? 0x5EED_0F_DEC1_5105L : Long.parseLong(override);
	}

	/** The standard founding: the small world at normal density, two centuries deep. */
	private static final WorldShape SHAPE = new WorldShape(WorldSize.SMALL, CivDensity.NORMAL);

	private static final int FOUNDED_THROUGH = 200;

	/** The deleted cap, kept as a reading line: how much of the tail sat above it. */
	private static final int DELETED_CAP = 3;

	@Test
	@EnabledIfEnvironmentVariable(named = "DWARFCRAFT_WORK_CENSUS", matches = "1")
	void report() throws Exception {
		Skeleton skeleton = SkeletonGenerator.generate(WORLD_SEED, SHAPE.over(FOUNDED_THROUGH));
		List<RegionPos> civilized = skeleton.extent().ordered();

		assertFalse(civilized.isEmpty(), "the skeleton civilized nothing; a census would report a "
				+ "world that was never founded");

		ShippedTextSets.withShipped(sets -> {
			try {
				found(skeleton, civilized, sets);
			} catch (Exception failure) {
				throw new IllegalStateException("the founding did not complete", failure);
			}
		});
	}

	private void found(Skeleton skeleton, List<RegionPos> civilized, TextSets sets)
			throws Exception {
		RegionTables tables = RegionTables.of(ShippedLexicon.load(), ShippedNameTypes.load(), ShippedRaces.load(),
				ShippedContentForms.load(), sets);

		long started = System.nanoTime();
		List<Census> censuses = new ArrayList<>();

		try (ExecutorService workers = Executors.newFixedThreadPool(
				Math.max(1, Runtime.getRuntime().availableProcessors() - 1))) {
			List<Future<Census>> futures = new ArrayList<>();

			for (RegionPos pos : civilized) {
				Callable<Census> job = () -> found(pos, skeleton, tables);
				futures.add(workers.submit(job));
			}

			for (Future<Census> future : futures) {
				censuses.add(future.get());
			}
		}

		report(censuses, civilized.size(), (System.nanoTime() - started) / 1_000_000L);
	}

	/** One region's founding, run the way production runs it, read before the freeze. */
	private static Census found(RegionPos pos, Skeleton skeleton, RegionTables tables) {
		RegionScratch scratch = new RegionScratch(pos, pos.id(WORLD_SEED),
				skeleton.isCivilized(pos), tables);
		CatchUpSpan span = new CatchUpSpan(RegionState.FIRST_YEAR, FOUNDED_THROUGH);

		try (RandomScope region = RandomScope.root(RegionSeeds.derive(WORLD_SEED, pos.x(), pos.z()),
				pos.toString())) {
			try (RandomScope sites = region.push("sites")) {
				RegionSites.found(scratch, skeleton, sites.random());
			}

			AnnualPass.standard().run(scratch, region, span);
		}

		// The library lives on the scope and the buffer refuses it after the freeze, so the works
		// and the copy log are read here — the frozen region carries the people and the places.
		RegionScope scope = scratch.scope();
		List<WrittenContent> works = scope.works();
		int copies = scope.copyEvents().size();

		// D8's reading line beside the copy count: how big each place's collection came out. The
		// budget reads this, so a flat column here is a budget that is not feeding back.
		List<Integer> collections = new ArrayList<>();

		for (SiteId site : scope.sites()) {
			collections.add(scope.library().held(site).size());
		}

		Map<FigureId, Integer> byAuthor = new LinkedHashMap<>();
		int anonymous = 0;
		int untitled = 0;

		for (WrittenContent work : works) {
			if (work.author().isPresent()) {
				byAuthor.merge(work.author().get(), 1, Integer::sum);
			} else {
				anonymous++;
			}

			untitled += work.title().isEmpty() ? 1 : 0;
		}

		GeneratedRegion founded = scratch.freeze();
		int living = 0;

		for (GeneratedRegion.PendingFigure pending : founded.figures()) {
			living += pending.draft().isDead() ? 0 : 1;
		}

		return new Census(founded.sites().size(), founded.figures().size(), living, works.size(),
				copies, anonymous, untitled, byAuthor, collections);
	}

	/** One region's literature, counted. */
	private record Census(int sites, int figures, int living, int works, int copies, int anonymous,
			int untitled, Map<FigureId, Integer> byAuthor, List<Integer> collections) {
	}

	private static void report(List<Census> censuses, int civilizedRegions, long millis)
			throws IOException {
		int sites = 0;
		int figures = 0;
		int living = 0;
		int works = 0;
		int copies = 0;
		int anonymous = 0;
		int untitled = 0;
		int regionsWithAWork = 0;
		int mostInOneRegion = 0;

		// Region-local ids are globally unique, so the authors merge without collision.
		List<Integer> catalogues = new ArrayList<>();
		Map<Integer, Integer> histogram = new TreeMap<>();
		List<Integer> collections = new ArrayList<>();

		for (Census census : censuses) {
			sites += census.sites();
			figures += census.figures();
			living += census.living();
			works += census.works();
			copies += census.copies();
			anonymous += census.anonymous();
			untitled += census.untitled();
			regionsWithAWork += census.works() > 0 ? 1 : 0;
			mostInOneRegion = Math.max(mostInOneRegion, census.works());

			collections.addAll(census.collections());

			for (int written : census.byAuthor().values()) {
				catalogues.add(written);
				histogram.merge(written, 1, Integer::sum);
			}
		}

		catalogues.sort(Comparator.naturalOrder());
		collections.sort(Comparator.naturalOrder());

		int authors = catalogues.size();
		int overTheCap = 0;
		int worksAboveTheCap = 0;

		for (int written : catalogues) {
			if (written > DELETED_CAP) {
				overTheCap++;
				worksAboveTheCap += written - DELETED_CAP;
			}
		}

		StringBuilder out = new StringBuilder("founding literature census\n");
		out.append("  seed              0x").append(Long.toHexString(WORLD_SEED)).append('\n');
		out.append("  dials             ").append(SHAPE).append(", ").append(FOUNDED_THROUGH)
				.append(" years\n");
		out.append("  wall clock        ").append(millis).append(" ms\n");
		out.append("  civilized regions ").append(civilizedRegions).append("  sites ").append(sites)
				.append("  (").append(regionsWithAWork).append(" regions wrote anything)\n");
		out.append("  figures           ").append(figures).append("  living at ")
				.append(FOUNDED_THROUGH).append(": ").append(living).append('\n');
		out.append("  works             ").append(works).append("  most in one region: ")
				.append(mostInOneRegion).append("  anonymous: ").append(anonymous)
				.append("  untitled: ").append(untitled).append('\n');
		out.append("  copy events       ").append(copies).append(" (§2.1 — the copy count is this "
				+ "log, not a field)\n");
		if (!collections.isEmpty()) {
			long shelved = 0;
			int empty = 0;

			for (int size : collections) {
				shelved += size;
				empty += size == 0 ? 1 : 0;
			}

			out.append("  collections       max ").append(collections.getLast())
					.append("  p99 ").append(at(collections, 0.99))
					.append("  p90 ").append(at(collections, 0.90))
					.append("  median ").append(at(collections, 0.50))
					.append("  mean ").append(mean(shelved, collections.size()))
					.append("  empty ").append(empty).append(" of ").append(collections.size())
					.append(" places\n");
			out.append("  the ten largest   ");

			for (int i = 0; i < Math.min(10, collections.size()); i++) {
				out.append(' ').append(collections.get(collections.size() - 1 - i));
			}

			out.append("  (works held by one place — D8's budget reads this number, so a flat "
					+ "column is a budget not feeding back)\n");
		}

		out.append("  authors           ").append(authors).append(" of ").append(figures)
				.append(" figures (").append(percent(authors, figures))
				.append(" wrote at least one)\n");
		out.append("  works per author  ").append(mean(works - anonymous, authors))
				.append(" over authors, ").append(mean(works, figures)).append(" over figures\n");

		if (!catalogues.isEmpty()) {
			out.append("  the tail          max ").append(catalogues.getLast())
					.append("  p99 ").append(at(catalogues, 0.99))
					.append("  p95 ").append(at(catalogues, 0.95))
					.append("  p90 ").append(at(catalogues, 0.90))
					.append("  median ").append(at(catalogues, 0.50)).append('\n');
			out.append("  the ten longest   ");

			for (int i = 0; i < Math.min(10, catalogues.size()); i++) {
				out.append(' ').append(catalogues.get(catalogues.size() - 1 - i));
			}

			out.append("  (works by one author — this is the number the cap was believed to "
					+ "hold down)\n");
		}

		out.append("  above the deleted cap of ").append(DELETED_CAP).append(": ").append(overTheCap)
				.append(" authors (").append(percent(overTheCap, authors)).append("), ")
				.append(worksAboveTheCap).append(" works (").append(percent(worksAboveTheCap, works))
				.append(" of the corpus) — what a cap of ").append(DELETED_CAP)
				.append(" would have refused, had the stream been the same\n");
		out.append("  catalogue sizes\n");

		histogram.forEach((written, count) -> out.append("    ").append(written).append(": ")
				.append(count).append(" authors\n"));

		String text = out.toString();
		LOGGER.info("{}", text);

		String path = System.getenv("DWARFCRAFT_WORK_CENSUS_OUT");

		if (path != null) {
			Files.writeString(Path.of(path), text);
		}
	}

	/**
	 * The value at a quantile of the sorted catalogue sizes, by nearest rank.
	 *
	 * <p>Nearest rank rather than an interpolated quantile: the quantity is a count of books, and a
	 * p99 of 6.4 books is a number no author has.
	 */
	private static int at(List<Integer> sorted, double quantile) {
		int rank = (int) Math.ceil(quantile * sorted.size());
		return sorted.get(Math.clamp(rank - 1, 0, sorted.size() - 1));
	}

	private static String percent(long count, long total) {
		return total == 0 ? "n/a" : String.format("%.1f%%", 100.0 * count / total);
	}

	private static String mean(long count, long total) {
		return total == 0 ? "n/a" : String.format("%.2f", count / (double) total);
	}
}
