package com.dwarfcraft.sim.artifact;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.DwarfCraft;
import com.dwarfcraft.sim.id.SiteId;
import com.dwarfcraft.sim.id.WorkId;
import com.dwarfcraft.sim.lexicon.ShippedLexicon;
import com.dwarfcraft.sim.name.ShippedNameTypes;
import com.dwarfcraft.sim.race.ShippedRaces;
import com.dwarfcraft.sim.random.RandomScope;
import com.dwarfcraft.sim.region.AnnualPass;
import com.dwarfcraft.sim.region.CatchUpSpan;
import com.dwarfcraft.sim.region.GeneratedRegion;
import com.dwarfcraft.sim.region.RegionCommitter;
import com.dwarfcraft.sim.region.RegionPos;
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
import com.dwarfcraft.sim.work.CopyEvent;
import com.dwarfcraft.sim.work.ShippedContentForms;

import net.minecraft.resources.Identifier;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

/**
 * AR15: <b>a census of the named objects a whole founding produces</b>, reported rather than
 * asserted — {@code FoundingCensusTest} for the artifact layer.
 *
 * <p>Not a test of behaviour. Nothing here fails on a number, because the point is to read what a
 * founding now makes, moves, wants and writes down after AR11 turned every act of copying into an
 * object. What it does assert is only that the run happened and that the census can name every row
 * it counted — a census over an empty world reports zeroes that look like findings, and one with an
 * unaccounted bucket reports a total it cannot explain.
 *
 * <p><b>Off unless asked for.</b> A whole-world founding is a quarter of a million objects and
 * {@code build} must stay a build, so it is gated on an environment variable — Gradle inherits the
 * environment into the test JVM and does not forward {@code -D}:
 *
 * <pre>DWARFCRAFT_ARTIFACT_CENSUS=1 DWARFCRAFT_ARTIFACT_CENSUS_OUT=/tmp/artifacts.txt \
 *     ./gradlew test --tests '*ArtifactCensusTest' --rerun</pre>
 *
 * <p>{@code --rerun} because an environment variable is not a task input: a second census at other
 * dials is otherwise reported UP-TO-DATE, and the previous run's numbers stay on disk looking
 * current.
 *
 * <p>The shipped world runs in a stock Gradle test worker, and {@link #SHAPE} is what it cost to
 * make that true.
 *
 * <p>The pass is the production one, the install is the artifact half of the production one (see
 * {@link #measure}), and then {@link CensusPass} runs once over the ledger the way it runs at the
 * end of a founding. <b>The install is what this census needs and {@code FoundingCensusTest} does
 * not.</b> Moves, claims and the belief snapshot are all states of the ledger rather than of a
 * frozen region, and a census read off the freeze alone could report what a founding
 * <em>minted</em> and nothing about what became of it.
 *
 * <h2>Whole runs, not totals</h2>
 *
 * <p>Every run writes a <b>digest</b> — one sorted line per object — beside the prose report, and
 * that file rather than any number here is what two builds are compared on. A defect that changes
 * which object ends up where without changing how many there are hides from every count in this
 * class and shows up as a line in a diff.
 *
 * <p><b>The id is the last column on purpose.</b> Artifact ordinals are allocated from one
 * per-region counter that copying draws from during the pass and composition draws from at the
 * freeze, so adding a copy shifts the id of every manuscript minted after it. A diff keyed on ids
 * would therefore report a world as wholly rewritten by a change that moved one book. Compare the
 * lines without their last field to compare <em>worlds</em>; compare them with it to check that one
 * build founds one world twice the same way.
 *
 * <h2>The two AR11 numbers</h2>
 *
 * <p>AR11 committed to minting on both clocks against an estimate of what that would cost, and said
 * the lever if the measurement came back large is the copy rate rather than a second class of
 * artifact. The copy count and the share of the ledger it accounts for are reported here so the
 * decision has a number under it.
 *
 * <p>The second is the comparison against a pre-AR11 world, and it is <b>reconstructed rather than
 * run</b>: that build does not exist in the tree to found a world with — the last commit predates
 * the whole copying layer — so what is reported is what this run's own output would have collapsed
 * to under the old rules. Two of them, because AR11 changed two things: copying minted no objects at
 * all, and two anonymous acts of copying one work at one site in one year were indistinguishable at
 * install and became one row. Both are folds over this founding's own copy log, and both are stated
 * as reconstructions so that a later citation cannot read them as a measurement of an old world.
 */
class ArtifactCensusTest {
	private static final Logger LOGGER = LoggerFactory.getLogger(DwarfCraft.MOD_ID);

	/**
	 * The seed the rest of the artifact fixtures found at, so this is the same world they are read
	 * against.
	 *
	 * <p>Overridable by {@code DWARFCRAFT_ARTIFACT_CENSUS_SEED}: a rate read off one world is one
	 * sample. The default is the fixed seed, so a run with no arguments is the same census as before.
	 */
	private static final long WORLD_SEED = seed();

	/** The pre-history dial's default, and the span every civilized region runs (§S7.1). */
	private static final int FOUNDED_THROUGH = years();

	/**
	 * The shipped dials, and {@code DWARFCRAFT_ARTIFACT_CENSUS_SIZE} steps the world size down.
	 *
	 * <p>Unlike the seed, this changes what the numbers <em>mean</em> rather than which sample they
	 * are: a small world civilizes 115 regions against a medium one's 614, so every total below
	 * scales with it and none of them is comparable across two settings. Every report and every
	 * digest names the size it was taken at for exactly that reason.
	 *
	 * <p><b>It was added because the shipped size did not fit, and it is not the fix.</b> The first
	 * version of this census held a world's install resident and exhausted a stock Gradle test
	 * worker's heap — first on the figure ledger, which is not an artifact question at all, and then
	 * on the ledger and the digest lines, which are. Stepping the world down would have made the
	 * fixture pass while quietly measuring a smaller world than the one the numbers would be cited
	 * about; the heap is what the mod has, so the census was restructured to hold one region at a
	 * time instead (see {@link #measure}). The dial stays because a second sample of a rate is worth
	 * having and a fast run is worth having, not because the shipped world needs it.
	 */
	private static final WorldShape SHAPE = shape();

	private static long seed() {
		String override = System.getenv("DWARFCRAFT_ARTIFACT_CENSUS_SEED");
		return override == null ? 0x5EED_0F_DEC1_5105L : Long.parseLong(override);
	}

	private static int years() {
		String override = System.getenv("DWARFCRAFT_ARTIFACT_CENSUS_YEARS");
		return override == null ? 300 : Integer.parseInt(override);
	}

	private static WorldShape shape() {
		String override = System.getenv("DWARFCRAFT_ARTIFACT_CENSUS_SIZE");
		return override == null ? WorldShape.DEFAULT
				: new WorldShape(WorldSize.valueOf(override.toUpperCase(Locale.ROOT)),
						CivDensity.DEFAULT);
	}

	@Test
	@EnabledIfEnvironmentVariable(named = "DWARFCRAFT_ARTIFACT_CENSUS", matches = "1")
	void report() {
		// The sets are read lazily and every mint that names a copy resolves one, so the packs have
		// to stay open for the whole founding rather than only for the table build.
		ShippedTextSets.withShipped(sets -> {
			try {
				measure(sets);
			} catch (Exception failed) {
				throw new IllegalStateException("the artifact census did not finish", failed);
			}
		});
	}

	/**
	 * A whole world founded, installed and censused.
	 *
	 * <p><b>Founded in parallel and installed on this thread</b>, because that is what production
	 * does: the ledgers are not thread-safe and installs are serial (§S4.5).
	 *
	 * <p><b>With a bounded window of regions in flight.</b> {@code FoundingCensusTest} reduces each
	 * region to a handful of counts inside the worker and keeps nothing; this one has to hold the
	 * frozen region until it is installed, so founding every region before installing any would keep
	 * a world of them resident at once.
	 *
	 * <h2>The artifact half of the commit, and not the rest of it</h2>
	 *
	 * <p><b>This does not run {@link RegionCommitter}, and the reason is measured rather than
	 * stylistic:</b> a whole world through the real commit stage exhausts a stock Gradle test
	 * worker's heap, and what fills it is the figure ledger — a world's people, none of whom are an
	 * artifact question. The heap is not raised to accommodate a fixture; the fixture holds what it
	 * is measuring.
	 *
	 * <p>So the two calls below are the artifact half of {@code RegionCommitter#install}, in its
	 * order and with its semantics: <b>every proxy registered, tallied by the occasion its mint
	 * stamped, and then every displacement applied</b> — moves after mints, because a move names an
	 * object that has to exist for the row to land. Both doors are the ledger's own and neither is
	 * reachable any other way, so what is installed here is what a commit installs. What is given up
	 * is the commit stage's own accounting, and the one number of its that this census wants back —
	 * the §9.1 breakdown summing to the total — is asserted at the end instead of trusted.
	 *
	 * <h2>A ledger per region, and why that is the same answer</h2>
	 *
	 * <p>A world's ledger held whole is the other thing that does not fit, and unlike the figures it
	 * <em>is</em> what this census measures — so what changes is the residency rather than the
	 * measurement. <b>A founding's artifact layer has no cross-region state:</b> a region mints its
	 * own proxies from its own works and its own copy log, {@link Movers} folds the moves inside the
	 * one buffer that holds the people who make them, and nothing files a claim at all. So every
	 * question this census asks of a world's ledger has the same answer asked of each region's and
	 * summed — and the census walks each one, folds its counts in, writes its lines, and drops it.
	 *
	 * <p><b>{@link CensusPass} runs per region for the same reason and stays the once-per-object pass
	 * it promises to be</b>: it reads one record, its own displacement trail and its own creation
	 * event, and none of those is a thing another region holds a second half of.
	 *
	 * <p>The one number that is genuinely global is objects-per-work, so that index is the one thing
	 * kept across regions.
	 */
	private void measure(TextSets sets) throws Exception {
		RegionTables tables = RegionTables.of(ShippedLexicon.load(), ShippedNameTypes.load(), ShippedRaces.load(),
				ShippedContentForms.load(), sets);
		Skeleton skeleton = SkeletonGenerator.generate(WORLD_SEED, SHAPE.over(FOUNDED_THROUGH));
		List<RegionPos> civilized = skeleton.extent().ordered();

		assertFalse(civilized.isEmpty(), "the skeleton civilized nothing; a census over a world that "
				+ "was never founded reports zeroes that read as findings");

		Map<Identifier, Integer> byOccasion = new TreeMap<>();
		Copying copying = new Copying();
		Ledger read = new Ledger();
		int worksComposed = 0;
		int movesApplied = 0;
		int movesAlreadyApplied = 0;
		int stamped = 0;
		int unlocated = 0;
		int alreadyTaken = 0;

		long started = System.nanoTime();
		int threads = Math.max(1, Runtime.getRuntime().availableProcessors() - 1);

		try (ExecutorService workers = Executors.newFixedThreadPool(threads);
				Digest digest = new Digest(civilized.size())) {
			Deque<Future<GeneratedRegion>> inFlight = new ArrayDeque<>();
			Iterator<RegionPos> queue = civilized.iterator();

			while (inFlight.size() <= threads && queue.hasNext()) {
				inFlight.add(submit(workers, queue.next(), skeleton, tables));
			}

			while (!inFlight.isEmpty()) {
				GeneratedRegion region = inFlight.poll().get();

				// Read before the install, because the copy log is what the pre-AR11 reconstruction
				// folds over and the ledger holds objects rather than the acts that made them.
				copying.read(region.copies());
				worksComposed += region.works().size();

				ArtifactLedger artifacts = new ArtifactLedger(new ArtifactLedgerData());

				for (Proxied proxy : region.proxies()) {
					artifacts.register(proxy);
					byOccasion.merge(proxy.occasion(), 1, Integer::sum);
				}

				for (Displacement move : region.displacements()) {
					if (artifacts.displace(move)) {
						movesApplied++;
					} else {
						movesAlreadyApplied++;
					}
				}

				// The founding's last act, the way a world hands off to play (§6.1) — once per
				// object, which is what the pass promises, and which a ledger per region still is.
				CensusPass.Report snapshot = CensusPass.take(artifacts);
				stamped += snapshot.stamped();
				unlocated += snapshot.unlocated();
				alreadyTaken += snapshot.alreadyTaken();

				digest.write(walk(artifacts, read));

				if (queue.hasNext()) {
					inFlight.add(submit(workers, queue.next(), skeleton, tables));
				}
			}

			report(new Measured(civilized.size(), (System.nanoTime() - started) / 1_000_000L,
					byOccasion, worksComposed, movesApplied, movesAlreadyApplied, copying,
					new CensusPass.Report(stamped, unlocated, alreadyTaken), read,
					digest.finish()));
		}
	}

	/** One region's founding, run the way a worker runs it. */
	private static Future<GeneratedRegion> submit(ExecutorService workers, RegionPos pos,
			Skeleton skeleton, RegionTables tables) {
		Callable<GeneratedRegion> job = () -> {
			RegionScratch scratch = new RegionScratch(pos, pos.id(WORLD_SEED),
					skeleton.isCivilized(pos), tables);

			try (RandomScope region = RandomScope.root(
					RegionSeeds.derive(WORLD_SEED, pos.x(), pos.z()), pos.toString())) {
				try (RandomScope sites = region.push("sites")) {
					RegionSites.found(scratch, skeleton, sites.random());
				}

				AnnualPass.standard().run(scratch, region,
						new CatchUpSpan(RegionState.FIRST_YEAR, FOUNDED_THROUGH));
			}

			return scratch.freeze();
		};

		return workers.submit(job);
	}

	/**
	 * Everything one region's ledger holds, folded into {@code read} and handed back as digest lines.
	 *
	 * <p>One walk rather than four, because every question this census asks is asked of the same
	 * record: what it is, where it ended up, who wanted it, and what the world wrote down about it.
	 *
	 * <p>The lines come back sorted within the region, and the regions arrive in the skeleton's own
	 * order, so the file is deterministic without ever holding a world of lines. Sorting the whole
	 * digest would need every line resident at once, which is the thing this class does not do.
	 */
	private static List<String> walk(ArtifactLedger artifacts, Ledger read) {
		List<String> lines = new ArrayList<>();

		for (ArtifactRecord record : artifacts.entries()) {
			read.objects++;
			read.destroyed += record.isDestroyed() ? 1 : 0;
			read.untitled += record.isTitled() ? 0 : 1;
			record.proxies().ifPresent(work -> read.perWork.merge(work, 1, Integer::sum));
			read.byPlace.merge(place(record.where()), 1, Integer::sum);

			List<Displacement> history = artifacts.historyOf(record.id());
			read.moves += history.size();
			read.moved += history.isEmpty() ? 0 : 1;
			read.mostMoves = Math.max(read.mostMoves, history.size());

			for (Displacement move : history) {
				read.byMover.merge(mover(move), 1, Integer::sum);
			}

			List<ArtifactClaim> claims = artifacts.claimsOn(record.id());
			read.claimed += claims.isEmpty() ? 0 : 1;

			for (ArtifactClaim claim : claims) {
				read.byClaimKind.merge(claim.kind().tag().getSerializedName(), 1, Integer::sum);
				read.claimsHeld += claim.isHeld() ? 1 : 0;
			}

			read.believed(record);
			lines.add(line(record, history, claims));
		}

		lines.sort(null);
		return lines;
	}

	/**
	 * Which of {@link Movers}' producers wrote this row, read off the row itself.
	 *
	 * <p><b>Nothing stores the cause and nothing should</b> — {@link Displacement} refuses a
	 * {@code taker} or a {@code cause} column, because looting, conquest and theft are further
	 * writers of the same two fields rather than new machinery. So the shape of the move is what
	 * names the mover, and the shapes are disjoint today: only a death takes an object out of a
	 * hand, and only a finder takes one off a floor.
	 *
	 * <p>An unaccounted row means a producer landed that this census cannot name, and the census
	 * would otherwise report a move total it could not break down. That is the one thing here that
	 * fails.
	 */
	private static String mover(Displacement move) {
		if (move.from().isScattered() && move.to() instanceof Whereabouts.Carried) {
			return "found (picked up off a floor)";
		}

		if (move.from() instanceof Whereabouts.Carried) {
			if (move.to() instanceof Whereabouts.Carried) {
				return "bequeathed (a linked heir was standing there)";
			}

			if (move.to().isScattered()) {
				return "scattered (its holder died with nobody to take it)";
			}

			if (move.to() instanceof Whereabouts.Nowhere) {
				return "lost (its holder lived at no site)";
			}
		}

		return "unaccounted";
	}

	/** The state of the slot, as a word the report can group on. */
	private static String place(Whereabouts where) {
		return switch (where) {
			case Whereabouts.AtSite at -> "at a site, " + at.placement().getSerializedName();
			case Whereabouts.Carried ignored -> "carried by somebody";
			case Whereabouts.Nowhere ignored -> "nowhere";
		};
	}

	/**
	 * One object as a digest line, with everything that varies between two builds ahead of the id
	 * that varies between two ordinals.
	 */
	private static String line(ArtifactRecord record, List<Displacement> history,
			List<ArtifactClaim> claims) {
		StringBuilder line = new StringBuilder();

		line.append(record.proxies().map(WorkId::display).orElse("no work")).append(" | ");
		line.append(record.creation().map(Object::toString).orElse("creation unrecorded")).append(" | ");
		line.append(record.title().map(Object::toString).orElse("untitled")).append(" | ");
		line.append(place(record.where())).append(" | ");
		line.append(record.census().map(Object::toString).orElse("never written down")).append(" | ");
		line.append(history.size()).append(" moves");

		for (Displacement move : history) {
			line.append(" [").append(move.year()).append(' ').append(mover(move)).append(']');
		}

		line.append(" | ").append(claims.size()).append(" claims");

		for (ArtifactClaim claim : claims) {
			line.append(" [").append(claim.kind().tag().getSerializedName()).append(']');
		}

		line.append(" | ").append(record.destroyed().map(Object::toString).orElse("still exists"));

		// Last, and behind a tab, so `cut -f1` is the world and the whole line is the run.
		return line + "\t" + record.id().display();
	}

	/**
	 * The digest, written as the census walks rather than at the end of it.
	 *
	 * <p>Streamed for the reason the ledger is per region: a world's worth of lines held to be sorted
	 * is the second thing that does not fit. The order is the skeleton's region order and then each
	 * region's own sort, which is deterministic for a given world — and determinism is all a diff
	 * needs. A globally sorted file would be tidier and would cost the residency this class spends
	 * its whole shape avoiding.
	 *
	 * <p>Both fingerprints are fed line by line for the same reason, so a report can be cited without
	 * the file being attached to it.
	 */
	private static final class Digest implements AutoCloseable {
		private final Path path;
		private final BufferedWriter writer;
		private final MessageDigest world = sha256();
		private final MessageDigest run = sha256();

		private Digest(int civilizedRegions) throws IOException {
			this.path = path();
			Files.createDirectories(path.getParent());
			this.writer = Files.newBufferedWriter(path);

			// A header, so that two digests of two different worlds cannot be diffed without the
			// first line saying so. It is outside both fingerprints: what it names is the world, and
			// the fingerprints are of what the world contains.
			writer.write("# One line per named object. Written by ArtifactCensusTest.\n");
			writer.write("# Diff two of these to compare worlds — a defect that moves an object\n");
			writer.write("# without changing any count is a line here and nothing in the report.\n");
			writer.write("# Sorted within a region, regions in the skeleton's order.\n");
			writer.write("# The id is the last field, behind a tab, and moves when an unrelated mint\n");
			writer.write("# changes an ordinal: `cut -f1` compares worlds, the whole line compares runs.\n");
			writer.write("# seed=0x" + Long.toHexString(WORLD_SEED) + " dials=" + SHAPE + " years="
					+ FOUNDED_THROUGH + " regions=" + civilizedRegions + "\n");
		}

		private void write(List<String> lines) throws IOException {
			for (String line : lines) {
				writer.write(line);
				writer.write('\n');
				run.update((line + '\n').getBytes(StandardCharsets.UTF_8));
				world.update((line.split("\t")[0] + '\n').getBytes(StandardCharsets.UTF_8));
			}
		}

		private Written finish() throws IOException {
			writer.flush();
			return new Written(path, hex(world), hex(run));
		}

		@Override
		public void close() throws IOException {
			writer.close();
		}

		private static MessageDigest sha256() {
			try {
				return MessageDigest.getInstance("SHA-256");
			} catch (NoSuchAlgorithmException impossible) {
				throw new IllegalStateException("SHA-256 is not available", impossible);
			}
		}

		/** The first eight bytes. Enough to catch a change and short enough to quote in a sentence. */
		private static String hex(MessageDigest digest) {
			StringBuilder out = new StringBuilder();
			byte[] hash = digest.digest();

			for (int i = 0; i < 8; i++) {
				out.append(String.format("%02x", hash[i]));
			}

			return out.toString();
		}

		/**
		 * Where a run leaves its digest. Named for the world so that two worlds cannot overwrite each
		 * other's, which is the same mistake as citing one as the other.
		 */
		private static Path path() {
			String override = System.getenv("DWARFCRAFT_ARTIFACT_CENSUS_DIGEST");

			if (override != null) {
				return Path.of(override);
			}

			return Path.of("build", "artifact-census", "0x" + Long.toHexString(WORLD_SEED) + "-"
					+ SHAPE.size().getSerializedName() + "-" + SHAPE.density().getSerializedName()
					+ "-" + FOUNDED_THROUGH + "y.digest");
		}
	}

	/** A written digest: where it is, and what it says, twice. */
	private record Written(Path path, String world, String run) {
	}

	/** What this founding's copy log holds, and what an older build would have made of it. */
	private static final class Copying {
		private int acts;
		private int namedNoObject;
		private int signed;

		/**
		 * The distinct (work, site, year) triples. <b>This is the pre-AR11 install key</b>: an
		 * anonymous event carried no object then, so two acts of copying one work at one site in one
		 * year were byte-identical and the second was skipped as a re-commit.
		 */
		private final Set<String> distinctActs = new HashSet<>();

		/**
		 * The same triples with the object each act named. <b>This is today's install key</b>, and the
		 * two sets differing by anything is the whole of what AR11's dedupe change did.
		 */
		private final Set<String> distinctRows = new HashSet<>();

		private void read(List<CopyEvent> copies) {
			for (CopyEvent copy : copies) {
				acts++;
				namedNoObject += copy.object().isEmpty() ? 1 : 0;
				signed += copy.scribe().isPresent() ? 1 : 0;

				String act = copy.work().display() + '@' + copy.site().display() + '@' + copy.year();
				distinctActs.add(act);
				distinctRows.add(act + '@' + copy.object().map(Object::toString).orElse("nothing"));
			}
		}

		/** How many acts a pre-AR11 install would have swallowed as duplicates of another. */
		private int collapsedThen() {
			return acts - distinctActs.size();
		}

		/** And how many this build's install still would — an act with nothing to tell it apart. */
		private int identicalActs() {
			return acts - distinctRows.size();
		}
	}

	/** The ledger, counted. */
	private static final class Ledger {
		private int objects;
		private int destroyed;
		private int untitled;
		private int moves;
		private int moved;
		private int mostMoves;
		private int claimed;
		private int claimsHeld;

		private final Map<WorkId, Integer> perWork = new LinkedHashMap<>();
		private final Map<String, Integer> byPlace = new TreeMap<>();
		private final Map<String, Integer> byMover = new TreeMap<>();
		private final Map<String, Integer> byClaimKind = new TreeMap<>();

		/** The belief snapshot against the truth, which is the whole of §6.1 as a number. */
		private int neverWrittenDown;
		private int snapshotIsRight;
		private int snapshotNamesAnotherSite;
		private int snapshotOfSomethingCarried;
		private int snapshotOfSomethingLost;
		private final List<Integer> lag = new ArrayList<>();

		private void believed(ArtifactRecord record) {
			Optional<Census> snapshot = record.census();

			if (snapshot.isEmpty()) {
				neverWrittenDown++;
				return;
			}

			lag.add(FOUNDED_THROUGH - snapshot.get().year());
			SiteId said = snapshot.get().site();

			switch (record.where()) {
				case Whereabouts.AtSite at -> {
					if (at.site().equals(said)) {
						snapshotIsRight++;
					} else {
						snapshotNamesAnotherSite++;
					}
				}
				case Whereabouts.Carried ignored -> snapshotOfSomethingCarried++;
				case Whereabouts.Nowhere ignored -> snapshotOfSomethingLost++;
			}
		}
	}

	/** One census. */
	private record Measured(int civilizedRegions, long foundingMillis,
			Map<Identifier, Integer> byOccasion, int worksComposed, int movesApplied,
			int movesAlreadyApplied, Copying copying, CensusPass.Report snapshot, Ledger ledger,
			Written digest) {
		/** What the triggers add up to, which the ledger's own size has to agree with (§9.1). */
		private int minted() {
			return byOccasion.values().stream().mapToInt(Integer::intValue).sum();
		}
	}

	private static void report(Measured measured) throws IOException {
		Ledger ledger = measured.ledger();
		Copying copying = measured.copying();
		StringBuilder out = new StringBuilder("artifact census\n");

		// The world, first and unabbreviated. Every number below is a number about this world only,
		// and a citation that does not carry these three cannot be compared with another run's.
		out.append("  seed              0x").append(Long.toHexString(WORLD_SEED)).append('\n');
		out.append("  dials             ").append(SHAPE).append(", ").append(FOUNDED_THROUGH)
				.append(" years, ").append(measured.civilizedRegions())
				.append(" civilized regions\n");
		out.append("  founding          ").append(measured.foundingMillis()).append(" ms\n");
		out.append("  works composed    ").append(measured.worksComposed()).append('\n');

		out.append("  named objects     ").append(ledger.objects).append(" (")
				.append(measured.minted()).append(" minted, ")
				.append(ledger.untitled).append(" of them untitled)\n");
		out.append("  by trigger        (the occasion the mint stamped, never what the object turned "
				+ "out to be, §9.1)\n");

		measured.byOccasion().forEach((occasion, count) -> out.append("    ")
				.append(occasion).append(' ').append(count).append(" (")
				.append(percent(count, ledger.objects)).append(")\n"));

		out.append("  objects per work  ");
		Map<Integer, Integer> histogram = new TreeMap<>();
		ledger.perWork.values().forEach(count -> histogram.merge(count, 1, Integer::sum));

		if (histogram.isEmpty()) {
			out.append("none");
		} else {
			histogram.forEach((objects, works) ->
					out.append(' ').append(objects).append(':').append(works));
		}

		out.append("  (works with n objects; every one above 1 is a work that was copied, §8.1)\n");

		out.append("  where they ended  \n");
		ledger.byPlace.forEach((where, count) -> out.append("    ").append(where).append(' ')
				.append(count).append(" (").append(percent(count, ledger.objects)).append(")\n"));

		out.append("  destroyed         ").append(ledger.destroyed)
				.append(" (nothing in a founding destroys an object today, §7.1)\n");

		out.append("  moves             ").append(ledger.moves).append(" rows (")
				.append(measured.movesApplied()).append(" applied, ")
				.append(measured.movesAlreadyApplied())
				.append(" recognised as already recorded) over ")
				.append(ledger.moved).append(" objects (")
				.append(percent(ledger.moved, ledger.objects))
				.append(" of them ever moved); most for one object: ").append(ledger.mostMoves)
				.append('\n');
		out.append("  by mover          (read off the row's shape; nothing stores a cause, §5.4)\n");

		if (ledger.byMover.isEmpty()) {
			out.append("    nothing moved\n");
		} else {
			ledger.byMover.forEach((mover, count) -> out.append("    ").append(mover).append(' ')
					.append(count).append(" (").append(percent(count, ledger.moves)).append(")\n"));
		}

		out.append("  claimed           ").append(ledger.claimed).append(" of ").append(ledger.objects)
				.append(" objects (").append(ledger.claimsHeld).append(" claims still held)\n");
		out.append("  by claim type     ");

		if (ledger.byClaimKind.isEmpty()) {
			out.append("none — nothing in the shipped source files a claim of any type, so AR5's "
					+ "doors\n                    have still never been called by anything that ships "
					+ "(§12). This is\n                    a measured zero rather than an absent "
					+ "measurement\n");
		} else {
			ledger.byClaimKind.forEach((kind, count) ->
					out.append(' ').append(kind).append(':').append(count));
			out.append('\n');
		}

		out.append("  the world's map   (§6.1: written once when the founding ends, and accurate "
				+ "on the first day of play)\n");
		out.append("    the pass said   ").append(measured.snapshot()).append('\n');
		out.append("    written down    ").append(ledger.objects - ledger.neverWrittenDown)
				.append(" of ").append(ledger.objects).append(" (")
				.append(percent(ledger.objects - ledger.neverWrittenDown, ledger.objects))
				.append("); ").append(ledger.neverWrittenDown)
				.append(" were never at a site the world could name\n");
		out.append("    still right     ").append(ledger.snapshotIsRight)
				.append(" — the object is at the site the snapshot names\n");
		out.append("    another site    ").append(ledger.snapshotNamesAnotherSite)
				.append(" — it moved between sites and nobody wrote the move down\n");
		out.append("    on a person     ").append(ledger.snapshotOfSomethingCarried)
				.append(" — the snapshot names where it was last seen, which is not where it is\n");
		out.append("    lost            ").append(ledger.snapshotOfSomethingLost)
				.append(" — the snapshot names a place it is no longer in and nor is anyone\n");

		List<Integer> lag = new ArrayList<>(ledger.lag);
		lag.sort(null);

		if (!lag.isEmpty()) {
			out.append("    how stale       min ").append(lag.getFirst()).append("  median ")
					.append(lag.get(lag.size() / 2)).append("  max ").append(lag.getLast())
					.append(" years behind the last year of the founding (§6.5: the year is the "
							+ "event's, not the writing's)\n");
		}

		// AR11's first number: what both clocks minting actually cost.
		out.append("  copying           ").append(copying.acts).append(" acts, ")
				.append(copying.identicalActs()).append(" of them identical to another in every "
						+ "field the log has\n");
		out.append("    named no object ").append(copying.namedNoObject)
				.append(" (a pass with no register to name one out of, §1.0.1); signed by a "
						+ "scribe: ").append(copying.signed).append('\n');
		out.append("    cost of AR11    ").append(measured.byOccasion()
						.getOrDefault(CopyMint.OCCASION, 0))
				.append(" of ").append(ledger.objects).append(" named objects (")
				.append(percent(measured.byOccasion().getOrDefault(CopyMint.OCCASION, 0),
						ledger.objects))
				.append(") are copies — the number AR11 committed to on an estimate\n");

		// AR11's second: the pre-AR11 world, reconstructed and labelled as such.
		int compositions = measured.byOccasion().getOrDefault(WorldgenProxyMint.OCCASION, 0);
		out.append("  against pre-AR11  (RECONSTRUCTED from this run, not measured on that build — "
				+ "it is not\n                     in the tree to found a world with)\n");
		out.append("    objects then    ").append(compositions).append(", now ").append(ledger.objects)
				.append(" — copying minted nothing, so the ledger was the composition half alone\n");
		out.append("    copy rows then  ").append(copying.distinctActs.size()).append(", now ")
				.append(copying.acts).append(" — ").append(copying.collapsedThen())
				.append(" acts shared a (work, site, year) with another and would have "
						+ "collapsed at install\n");
		out.append("    and the ids     every composition proxy's ordinal moved: copying draws from "
				+ "the region's\n                    artifact counter during the pass and composition "
				+ "draws from it at the freeze,\n                    so the same manuscript has a "
				+ "different id in the two worlds. Diff the digest\n                    without its "
				+ "last field, or read a whole world as rewritten\n");

		Written digest = measured.digest();
		out.append("  digest            ").append(digest.path().toAbsolutePath()).append('\n');
		out.append("    world           ").append(digest.world())
				.append(" (the lines without their ids: what a build change would move)\n");
		out.append("    run             ").append(digest.run())
				.append(" (the lines whole: what founding this world twice must reproduce)\n");

		String text = out.toString();
		LOGGER.info("{}", text);

		String path = System.getenv("DWARFCRAFT_ARTIFACT_CENSUS_OUT");

		if (path != null) {
			Files.writeString(Path.of(path), text);
		}

		// The three things that fail. Everything above is reported.
		assertTrue(ledger.objects > 0, "this world named no objects at all, so every number above is "
				+ "a zero that would read as a finding");
		assertEquals(measured.minted(), ledger.objects,
			"this founding minted " + measured.minted() + " objects by trigger and the ledger holds "
					+ ledger.objects + "; the breakdown has to account for every named object or the "
					+ "census reports a total it cannot say the cause of (§9.1)");
		assertEquals(0, (int) ledger.byMover.getOrDefault("unaccounted", 0),
			"this founding wrote moves whose shape Movers no longer explains, so the census reports a "
					+ "move total it cannot break down; the mover classification and Movers' producers "
					+ "have to move together");
	}

	private static String percent(long count, long total) {
		return total == 0 ? "n/a" : String.format("%.1f%%", 100.0 * count / total);
	}
}
