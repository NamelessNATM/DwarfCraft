package com.dwarfcraft.sim.harness;

import com.dwarfcraft.sim.figure.Counters;
import com.dwarfcraft.sim.figure.LinkKind;
import com.dwarfcraft.sim.figure.ShippedCounters;

import net.minecraft.resources.Identifier;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.TreeSet;

/**
 * The last founding census, as the numbers another fixture multiplies by.
 *
 * <p><b>Why a file and not a constant.</b> A rate read off a census used to be written into the
 * fixture that needed it as a literal, with a javadoc naming the run it came from. That shape has
 * one failure mode and it fired twice: the world changed, the javadoc kept describing the old one,
 * and the literal stayed plausible — a bonds-per-figure ratio survived births landing and then the
 * notability cut widening (F2), each of which moved it by tens of percent. Prose cannot be re-run.
 *
 * <p>So the census writes what it counted, the fixture reads it, and the two cannot describe
 * different worlds. The file is checked in because the census that produces it is minutes of work
 * behind an environment variable and {@code build} has to stay a build.
 *
 * <h2>What stops it going stale anyway</h2>
 *
 * <p>A checked-in file is still a snapshot, so {@link #load()} refuses one taken under a different
 * counter registry than the build ships (§S8.1). That is not a general freshness check — nothing
 * short of re-running the census is — but it covers the change that actually caused this: the cut
 * selects figures on exactly those ids, so adding, removing or renaming one changes how many
 * figures a save holds. F2 was that change, and this would have failed the build on it.
 *
 * <p>Everything else the record is wrong about degrades honestly instead: the counts stay the
 * counts of a named run at a named seed, and every consumer says which run its number came from.
 */
public record CensusRecord(
		String seed,
		String dials,
		int years,
		int civilizedRegions,
		int sites,
		int figuresSimulated,
		int figuresRecorded,
		int figuresLiving,
		int figuresCivilized,
		int figuresBeasts,
		int recordedCivilized,
		int recordedBeasts,
		int bonds,
		int bondedFigures,
		int socialBonds,
		int sociallyBondedFigures,
		int parentageBonds,
		int descendedFigures,
		Map<LinkKind, Integer> bondKinds,
		Set<Identifier> traces) {

	/** Where the census writes it, relative to the project directory. */
	public static final String PATH = "src/test/resources/dwarfcraft/census/founding.properties";

	/** Where a test reads it, which is the same file by way of the test classpath. */
	private static final String RESOURCE = "/dwarfcraft/census/founding.properties";

	private static final String REFRESH =
			"re-run the census: DWARFCRAFT_CENSUS=1 ./gradlew test --tests '*FoundingCensusTest'";

	/**
	 * The checked-in record, refused if it was taken under a different counter registry than this
	 * build ships.
	 *
	 * @throws IllegalStateException if the record is missing, malformed, or describes a world whose
	 *     notability cut selected on a different set of traces than the current one
	 */
	public static CensusRecord load() {
		return load(ShippedCounters.load());
	}

	/** The record checked against {@code counters} rather than the shipped ones. */
	public static CensusRecord load(Counters counters) {
		Properties properties = new Properties();

		try (InputStream in = CensusRecord.class.getResourceAsStream(RESOURCE)) {
			if (in == null) {
				throw new IllegalStateException("no census record at " + PATH + "; " + REFRESH);
			}

			properties.load(in);
		} catch (IOException e) {
			throw new UncheckedIOException("could not read the census record at " + PATH, e);
		}

		CensusRecord record = new CensusRecord(
				text(properties, "seed"),
				text(properties, "dials"),
				count(properties, "years"),
				count(properties, "regions.civilized"),
				count(properties, "sites"),
				count(properties, "figures.simulated"),
				count(properties, "figures.recorded"),
				count(properties, "figures.living"),
				count(properties, "figures.civilized"),
				count(properties, "figures.beasts"),
				count(properties, "figures.recorded.civilized"),
				count(properties, "figures.recorded.beasts"),
				count(properties, "bonds"),
				count(properties, "bonds.figures"),
				count(properties, "bonds.social"),
				count(properties, "bonds.social.figures"),
				count(properties, "bonds.parentage"),
				count(properties, "bonds.parentage.figures"),
				kinds(properties),
				traces(properties));

		Set<Identifier> declared = new LinkedHashSet<>(counters.ids());

		if (!declared.equals(record.traces())) {
			throw new IllegalStateException("the census record was taken under the traces "
					+ sorted(record.traces()) + " and this build declares " + sorted(declared)
					+ "; the notability cut selects on exactly those ids (§S8.1), so every count in "
					+ "the record is a count of a different population. " + REFRESH);
		}

		return record;
	}

	/**
	 * The share of a settlement's own accumulation — its recruits and its children — that reaches
	 * the ledger. The rest are simulated, die unremembered and are never written (§S7.4).
	 *
	 * <p>The denominator to watch: a per-figure byte or heap cost is measured over figures that
	 * were <em>recorded</em>, so anything multiplying it by a simulated population is off by this.
	 * There is deliberately no blended share to reach for instead.
	 *
	 * <p>Separate from the beasts' share for the same reason the two population rates are separate:
	 * they scale with different things, and they survive the cut at wildly different rates. Blending
	 * them is only the truth at the density that has one site to a region.
	 */
	public double recordedShareCivilized() {
		return recordedCivilized / (double) figuresCivilized;
	}

	/** The share of a region's beasts that reaches the ledger. */
	public double recordedShareBeasts() {
		return recordedBeasts / (double) figuresBeasts;
	}

	/** Figures a civilized region leaves in the ledger, over the census's whole extent. */
	public double recordedFiguresPerRegion() {
		return figuresRecorded / (double) civilizedRegions;
	}

	/** Figures a settlement's own accumulation contributes per year — recruits plus children. */
	public double civilizedPerSiteYear() {
		return figuresCivilized / (double) sites / years;
	}

	/** Bodies a region accumulates per year out of the wilds, which scale with regions not sites. */
	public double beastsPerRegionYear() {
		return figuresBeasts / (double) civilizedRegions / years;
	}

	/**
	 * Friendships, rivalries and marriages per recorded figure — the links written one at a time
	 * through {@code Relations#relate}.
	 */
	public double socialBondsPerRecordedFigure() {
		return socialBonds / (double) figuresRecorded;
	}

	/**
	 * Parentage rows per recorded figure — the links written two at a time through
	 * {@code Descent#record}, one mother and one father per child.
	 */
	public double parentageRowsPerRecordedFigure() {
		return parentageBonds / (double) figuresRecorded;
	}

	/**
	 * Endpoint slots per socially bonded figure: how concentrated the social web is. Most of a
	 * region's cast is in no friendship at all and the ones who are are in several, and spreading a
	 * fixture's links evenly instead would hand gzip a different set of repeated ids.
	 */
	public double linksPerSociallyBondedFigure() {
		return 2.0 * socialBonds / sociallyBondedFigures;
	}

	/**
	 * The kinds a link store actually holds, in the counts the census found, excluding descent —
	 * the ones a fixture writes through {@code Relations#relate}, in the proportions to write them.
	 *
	 * <p>Ordered by count, commonest first, so a fixture drawing a kind per link walks a stable
	 * list rather than whatever order a map iterated in.
	 */
	public List<LinkKind> socialKindsByCount() {
		List<LinkKind> kinds = new ArrayList<>();

		for (Map.Entry<LinkKind, Integer> kind : bondKinds.entrySet()) {
			if (!kind.getKey().parental()) {
				kinds.add(kind.getKey());
			}
		}

		Comparator<LinkKind> commonestFirst = Comparator
				.<LinkKind>comparingInt(bondKinds::get).reversed()
				.thenComparing(LinkKind::getSerializedName);
		kinds.sort(commonestFirst);
		return List.copyOf(kinds);
	}

	/** How many links of {@code kind} the census counted. */
	public int bondsOfKind(LinkKind kind) {
		return bondKinds.getOrDefault(kind, 0);
	}

	/** How this record names itself when a number derived from it is reported. */
	public String describe() {
		return "census " + seed + " " + dials + " " + years + "y (" + figuresSimulated
				+ " simulated, " + figuresRecorded + " recorded)";
	}

	private static String text(Properties properties, String key) {
		String value = properties.getProperty(key);

		if (value == null) {
			throw new IllegalStateException("the census record has no " + key + "; " + REFRESH);
		}

		return value.trim();
	}

	private static int count(Properties properties, String key) {
		String value = text(properties, key);

		try {
			return Integer.parseInt(value);
		} catch (NumberFormatException e) {
			throw new IllegalStateException("the census record's " + key + " is " + value
					+ ", which is not a count; " + REFRESH, e);
		}
	}

	private static Map<LinkKind, Integer> kinds(Properties properties) {
		Map<LinkKind, Integer> kinds = new LinkedHashMap<>();

		for (String entry : text(properties, "bonds.kinds").split(",")) {
			if (entry.isBlank()) {
				continue;
			}

			String[] parts = entry.trim().split(":");

			if (parts.length != 2) {
				throw new IllegalStateException("the census record's bond mix holds " + entry
						+ ", which is not a kind and a count; " + REFRESH);
			}

			kinds.put(kind(parts[0]), Integer.parseInt(parts[1]));
		}

		return Map.copyOf(kinds);
	}

	private static LinkKind kind(String name) {
		for (LinkKind kind : LinkKind.values()) {
			if (kind.getSerializedName().equals(name)) {
				return kind;
			}
		}

		throw new IllegalStateException("the census record holds the link kind " + name
				+ ", which this build no longer declares; " + REFRESH);
	}

	private static Set<Identifier> traces(Properties properties) {
		Set<Identifier> traces = new LinkedHashSet<>();

		for (String trace : text(properties, "traces").split(",")) {
			if (!trace.isBlank()) {
				traces.add(Identifier.parse(trace.trim()));
			}
		}

		return Set.copyOf(traces);
	}

	private static String sorted(Set<Identifier> traces) {
		Set<String> names = new TreeSet<>();

		for (Identifier trace : traces) {
			names.add(trace.toString());
		}

		return names.toString();
	}
}
