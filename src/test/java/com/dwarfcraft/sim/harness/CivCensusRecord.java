package com.dwarfcraft.sim.harness;

import com.dwarfcraft.sim.sizing.CivDensity;
import com.dwarfcraft.sim.sizing.WorldShape;
import com.dwarfcraft.sim.sizing.WorldSize;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Properties;

/**
 * The last civilization-count census: how much world each shape on the menu actually has.
 *
 * <p><b>Why a file and not a constant.</b> The same reason {@link CensusRecord} is one. A number
 * read off a census and written into a fixture as a literal with a javadoc naming its run has one
 * failure mode and this project has watched it fire twice: the world changes, the prose keeps
 * describing the old one, and the literal stays plausible. A number read out of a file that a
 * census run rewrites is either the current census's or it fails to load.
 *
 * <p>This one carries a ladder rather than a rate — one rung per shape the sizing menu offers,
 * ordered by how much world the shape civilizes. {@code CivilizationCount}'s constants are read off
 * that ordering, so the ordering is part of the record and not a presentation choice.
 *
 * <p>The file is checked in because the census that produces it founds every settlement of about
 * 26,000 regions behind an environment variable, and {@code build} has to stay a build.
 *
 * <h2>What stops it going stale anyway</h2>
 *
 * <p>{@link #load()} refuses a record that does not have a rung for every shape the build offers.
 * That is not a general freshness check — nothing short of re-running the census is — but it covers
 * the change that would actually invalidate the derivation: adding a world size or a density adds a
 * rung to the ladder, and the band's shape is a statement about where the rungs are.
 */
public record CivCensusRecord(int seeds, int years, List<Rung> ladder) {
	/** Where the census writes it, relative to the project directory. */
	public static final String PATH = "src/test/resources/dwarfcraft/census/civilizations.properties";

	/** Where a test reads it, which is the same file by way of the test classpath. */
	private static final String RESOURCE = "/dwarfcraft/census/civilizations.properties";

	private static final String REFRESH = "re-run the census: DWARFCRAFT_CIV_CENSUS=1 "
			+ "./gradlew test --tests '*CivilizationCountCensusTest' --rerun";

	public CivCensusRecord {
		ladder = List.copyOf(ladder);
	}

	/**
	 * One shape's measurement, averaged over the census's seeds: the regions it civilized and the
	 * settlements it founded in them.
	 *
	 * @param civilizedRegions what the extent actually held, which is not what the menu's curve
	 *        predicts — the menu sums the thinning chance and a founded world draws against it
	 * @param sites settlements founded before year 1, which is the pool a civilization is placed
	 *        into (§S3.3) and therefore the ceiling on how many can be seated
	 * @param civilizations what the placement loop actually seated at this shape's default dial
	 *        (T3.1) — measured, not predicted, which is what makes {@link #settlementsPerCivilization}
	 *        a measurement rather than the arithmetic §S3.2.1a was careful not to claim
	 */
	public record Rung(WorldShape shape, int civilizedRegions, int sites, int civilizations) {
		public Rung {
			Objects.requireNonNull(shape, "shape");
		}

		/**
		 * How many settlements stand per civilization at this shape. The number §S3.2.1a listed as
		 * unmeasurable, and the one T5.1 reads when it decides whether the cap moves.
		 */
		public double settlementsPerCivilization() {
			return civilizations == 0 ? 0.0 : sites / (double) civilizations;
		}
	}

	/** The checked-in record, refused if the build offers a shape it has no rung for. */
	public static CivCensusRecord load() {
		Properties properties = new Properties();

		try (InputStream in = CivCensusRecord.class.getResourceAsStream(RESOURCE)) {
			if (in == null) {
				throw new IllegalStateException("no civilization census at " + PATH + "; " + REFRESH);
			}

			properties.load(in);
		} catch (IOException e) {
			throw new UncheckedIOException("could not read the civilization census at " + PATH, e);
		}

		List<Rung> ladder = new ArrayList<>();

		for (String entry : text(properties, "ladder").split(",")) {
			String shape = entry.trim();

			if (shape.isBlank()) {
				continue;
			}

			ladder.add(new Rung(parse(shape),
					count(properties, shape + ".regions"),
					count(properties, shape + ".sites"),
					count(properties, shape + ".civilizations")));
		}

		CivCensusRecord record = new CivCensusRecord(
				count(properties, "seeds"), count(properties, "years"), ladder);

		for (WorldSize size : WorldSize.values()) {
			for (CivDensity density : CivDensity.values()) {
				WorldShape shape = new WorldShape(size, density);

				if (record.rung(shape).isEmpty()) {
					throw new IllegalStateException("the civilization census has no rung for " + shape
							+ ", so the build offers a world the ladder was never measured over. "
							+ REFRESH);
				}
			}
		}

		return record;
	}

	/** The rung for {@code shape}, if the census measured it. */
	public Optional<Rung> rung(WorldShape shape) {
		return ladder.stream().filter(rung -> rung.shape().equals(shape)).findFirst();
	}

	/** How this record names itself when a number derived from it is reported. */
	public String describe() {
		return "civilization census (" + ladder.size() + " shapes, " + seeds + " seeds, "
				+ years + "y)";
	}

	/** Rewrites the checked-in record with this census's ladder. */
	public void write() throws IOException {
		StringBuilder out = new StringBuilder();
		out.append("# The civilization-count census: how much world each shape on the sizing menu\n");
		out.append("# has, as the ladder CivilizationCount's constants are read off. Rewritten by a\n");
		out.append("# census run; do not hand-edit — re-run the census instead:\n");
		out.append("#\n");
		out.append("#   DWARFCRAFT_CIV_CENSUS=1 ./gradlew test \\\n");
		out.append("#       --tests '*CivilizationCountCensusTest' --rerun\n");
		out.append("#\n");
		out.append("# Rungs are ordered by civilized regions, smallest first: that ordering is what\n");
		out.append("# \"the top two-thirds of the ladder are flat\" is a statement about.\n");
		out.append("seeds=").append(seeds).append('\n');
		out.append("years=").append(years).append('\n');

		List<String> names = new ArrayList<>();

		for (Rung rung : ladder) {
			names.add(rung.shape().toString());
		}

		out.append("ladder=").append(String.join(",", names)).append('\n');

		for (Rung rung : ladder) {
			out.append(rung.shape()).append(".regions=").append(rung.civilizedRegions()).append('\n');
			out.append(rung.shape()).append(".sites=").append(rung.sites()).append('\n');
			out.append(rung.shape()).append(".civilizations=").append(rung.civilizations())
					.append('\n');
		}

		Path record = Path.of(PATH);
		Files.createDirectories(record.getParent());
		Files.writeString(record, out.toString());
	}

	private static WorldShape parse(String name) {
		String[] parts = name.split("/");

		if (parts.length != 2) {
			throw new IllegalStateException("the civilization census names a rung " + name
					+ ", which is not a size/density shape; " + REFRESH);
		}

		WorldSize size = null;
		CivDensity density = null;

		for (WorldSize candidate : WorldSize.values()) {
			if (candidate.getSerializedName().equals(parts[0])) {
				size = candidate;
			}
		}

		for (CivDensity candidate : CivDensity.values()) {
			if (candidate.getSerializedName().equals(parts[1])) {
				density = candidate;
			}
		}

		if (size == null || density == null) {
			throw new IllegalStateException("the civilization census names a rung " + name
					+ " and this build has no such shape; " + REFRESH);
		}

		return new WorldShape(size, density);
	}

	private static String text(Properties properties, String key) {
		String value = properties.getProperty(key);

		if (value == null) {
			throw new IllegalStateException("the civilization census has no " + key + "; " + REFRESH);
		}

		return value.trim();
	}

	private static int count(Properties properties, String key) {
		String value = text(properties, key);

		try {
			return Integer.parseInt(value);
		} catch (NumberFormatException e) {
			throw new IllegalStateException("the civilization census's " + key + " is " + value
					+ ", which is not a count; " + REFRESH, e);
		}
	}
}
