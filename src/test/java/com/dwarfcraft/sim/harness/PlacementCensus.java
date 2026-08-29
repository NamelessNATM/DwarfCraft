package com.dwarfcraft.sim.harness;

import com.dwarfcraft.sim.region.RegionPos;
import com.dwarfcraft.sim.sizing.CivDensity;
import com.dwarfcraft.sim.sizing.WorldShape;
import com.dwarfcraft.sim.sizing.WorldSize;

import net.minecraft.resources.Identifier;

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
import java.util.UUID;

/**
 * The placement census: what each of a fixed set of worlds was founded as, written down (F5.1).
 *
 * <p>This is the baseline D2 is checked against, and it exists because of what D2 decided. Civ
 * placement draws every civilization out of <b>one shared stream</b> whose per-civilization prefix
 * is terrain-dependent and unbounded, so a change anywhere under the tile selector moves what every
 * later civilization draws. That is the bond-drift defect class exactly — <b>pairings move without
 * counts moving</b> — and no test asserting totals can see it. So placement is verified by
 * whole-run comparison against this file and never by counts.
 *
 * <h2>What is in it, and why exactly this</h2>
 *
 * <p>Per world, an ordered list of {@code (civ template, race, site key, site type, site position,
 * founder figure keys in mint order)}. Not every field of every record, and not a subset chosen for
 * stability. The rule that picks the set: <b>a field belongs here if a change to it would be a
 * change to the world's history.</b> Who founded what, where it stands, and which figures came out
 * in which order all qualify.
 *
 * <p>Derived indexes do not, because they are recomputable from what is already here and including
 * them only creates a second thing to update. Fields written by later systems do not either: a
 * census that moves whenever an unrelated entry lands is one people learn to regenerate on sight,
 * which is worse than having none.
 *
 * <p><b>The position is here and the design's tuple did not name it.</b> The tuple names the site
 * key, which in DF is where a site is; ours is {@code SiteId.ofWorld(seed, ordinal)} — a pure
 * function of the world seed and a dense ordinal, so it is the same uuid whatever the founding
 * does with it, and a census carrying only that would be blind to the one thing D2 is about. Where
 * a civilization was seated is the field the granularity rule names first, so it is written down
 * next to the key rather than instead of it: the key says which record, the position says what the
 * founding decided.
 *
 * <h2>Regenerating it is a changelog line</h2>
 *
 * <p>The file is checked in and is rewritten only by a census run behind an environment variable.
 * <b>A red census is a finding until somebody writes down which mechanic moved and why</b>, and the
 * writing-down is the changelog entry that lands beside the regenerated file. A build that
 * regenerates on sight has a fixture rather than a census.
 */
public record PlacementCensus(List<World> worlds) {
	/** Where the census writes it, relative to the project directory. */
	public static final String PATH = "src/test/resources/dwarfcraft/census/placement.properties";

	/** Where a test reads it, which is the same file by way of the test classpath. */
	private static final String RESOURCE = "/dwarfcraft/census/placement.properties";

	public static final String REFRESH = "if the move was deliberate, re-run the census and say in the "
			+ "changelog which mechanic moved: DWARFCRAFT_PLACEMENT_CENSUS=1 ./gradlew test "
			+ "--tests '*PlacementCensusTest' --rerun";

	/** Separates a seating's fields on its line, and never occurs inside one of them. */
	private static final String FIELD = "|";

	public PlacementCensus {
		worlds = List.copyOf(worlds);
	}

	/**
	 * One founded world's placement, in the order the founding placed it.
	 *
	 * <p>The seed and the shape are the two inputs a founding is a function of, so they are the
	 * world's name here: a census whose worlds were numbered would say nothing about which world
	 * moved.
	 *
	 * @param seatings one per civilization the founding seated, ordinal order. A world that seated
	 *        nothing has an empty list and is still a row — the founding that seats nothing is a
	 *        result and not a missing measurement
	 */
	public record World(WorldShape shape, long seed, List<Seating> seatings) {
		public World {
			Objects.requireNonNull(shape, "shape");
			seatings = List.copyOf(seatings);
		}

		/** How this world is named in the file, and in a finding about it. */
		public String key() {
			return shape + "@" + Long.toHexString(seed);
		}
	}

	/**
	 * What one civilization was founded as: the pair that was drawn, the settlement it secured, and
	 * everybody it named.
	 *
	 * @param founders the roster in mint order — the officeholder, then the cohort (§59.6 before
	 *        §59.7). The order is the mechanism and not a presentation choice, so it is compared as
	 *        an ordered list
	 */
	public record Seating(Identifier template, Identifier race, UUID site, Identifier siteType,
			RegionPos position, List<UUID> founders) {
		public Seating {
			Objects.requireNonNull(template, "template");
			Objects.requireNonNull(race, "race");
			Objects.requireNonNull(site, "site");
			Objects.requireNonNull(siteType, "siteType");
			Objects.requireNonNull(position, "position");
			founders = List.copyOf(founders);
		}

		/** This seating as its line in the file. */
		String line() {
			List<String> keys = new ArrayList<>(founders.size());

			for (UUID founder : founders) {
				keys.add(founder.toString());
			}

			return String.join(FIELD, template.toString(), race.toString(), site.toString(),
					siteType.toString(), position.x() + "," + position.z(), String.join(",", keys));
		}

		/** What a finding says this seating is, short enough to sit beside the one it is not. */
		public String describe() {
			return template + " of " + race + " at " + position.x() + "," + position.z() + " ("
					+ siteType + ", " + founders.size() + " named)";
		}
	}

	/** The checked-in census. */
	public static PlacementCensus load() {
		Properties properties = new Properties();

		try (InputStream in = PlacementCensus.class.getResourceAsStream(RESOURCE)) {
			if (in == null) {
				throw new IllegalStateException("no placement census at " + PATH + "; " + REFRESH);
			}

			properties.load(in);
		} catch (IOException e) {
			throw new UncheckedIOException("could not read the placement census at " + PATH, e);
		}

		List<World> worlds = new ArrayList<>();

		for (String name : text(properties, "worlds").split(",")) {
			String key = name.trim();

			if (!key.isBlank()) {
				worlds.add(world(properties, key));
			}
		}

		return new PlacementCensus(worlds);
	}

	/** The row for {@code shape} at {@code seed}, if the census was taken over that world. */
	public Optional<World> world(WorldShape shape, long seed) {
		for (World world : worlds) {
			if (world.shape().equals(shape) && world.seed() == seed) {
				return Optional.of(world);
			}
		}

		return Optional.empty();
	}

	/** How this census names itself when a finding is reported against it. */
	public String describe() {
		int seated = 0;

		for (World world : worlds) {
			seated += world.seatings().size();
		}

		return "placement census (" + worlds.size() + " worlds, " + seated + " civilizations)";
	}

	/** Rewrites the checked-in census with this one. */
	public void write() throws IOException {
		StringBuilder out = new StringBuilder();
		out.append("# The placement census: what each of these worlds was founded as, as the\n");
		out.append("# baseline a whole-run comparison is made against (F5.1, D2). Civ placement\n");
		out.append("# shares one RNG stream behind a terrain-dependent prefix, so pairings move\n");
		out.append("# without counts moving and no test asserting totals can see it.\n");
		out.append("#\n");
		out.append("# One line per civilization, in the order the founding seated them:\n");
		out.append("#\n");
		out.append("#   template|race|site key|site type|region x,z|founder keys in mint order\n");
		out.append("#\n");
		out.append("# Do not hand-edit, and do not regenerate to make a build green. A red census\n");
		out.append("# is a finding until somebody writes down which mechanic moved; regenerating\n");
		out.append("# it is a changelog line:\n");
		out.append("#\n");
		out.append("#   DWARFCRAFT_PLACEMENT_CENSUS=1 ./gradlew test \\\n");
		out.append("#       --tests '*PlacementCensusTest' --rerun\n");

		List<String> names = new ArrayList<>();

		for (World world : worlds) {
			names.add(world.key());
		}

		out.append("worlds=").append(String.join(",", names)).append('\n');

		for (World world : worlds) {
			out.append('\n');
			out.append(world.key()).append(".civilizations=").append(world.seatings().size())
					.append('\n');

			for (int ordinal = 0; ordinal < world.seatings().size(); ordinal++) {
				out.append(world.key()).append('.').append(ordinal).append('=')
						.append(world.seatings().get(ordinal).line()).append('\n');
			}
		}

		Path record = Path.of(PATH);
		Files.createDirectories(record.getParent());
		Files.writeString(record, out.toString());
	}

	private static World world(Properties properties, String key) {
		int index = key.indexOf('@');

		if (index < 0) {
			throw new IllegalStateException("the placement census names a world " + key
					+ ", which is not a shape and a seed; " + REFRESH);
		}

		WorldShape shape = shape(key.substring(0, index), key);
		long seed = Long.parseUnsignedLong(key.substring(index + 1), 16);
		int seated = count(properties, key + ".civilizations");
		List<Seating> seatings = new ArrayList<>(seated);

		for (int ordinal = 0; ordinal < seated; ordinal++) {
			seatings.add(seating(text(properties, key + "." + ordinal), key));
		}

		return new World(shape, seed, seatings);
	}

	private static Seating seating(String line, String world) {
		String[] fields = line.split("\\" + FIELD, -1);

		if (fields.length != 6) {
			throw new IllegalStateException("the placement census's " + world + " holds a seating of "
					+ fields.length + " fields: " + line + ". " + REFRESH);
		}

		String[] position = fields[4].split(",");

		if (position.length != 2) {
			throw new IllegalStateException("the placement census's " + world + " seats a "
					+ "civilization at " + fields[4] + ", which is not a region; " + REFRESH);
		}

		List<UUID> founders = new ArrayList<>();

		for (String founder : fields[5].split(",")) {
			if (!founder.isBlank()) {
				founders.add(UUID.fromString(founder.trim()));
			}
		}

		return new Seating(Identifier.parse(fields[0]), Identifier.parse(fields[1]),
				UUID.fromString(fields[2]), Identifier.parse(fields[3]),
				new RegionPos(Integer.parseInt(position[0].trim()), Integer.parseInt(position[1].trim())),
				founders);
	}

	private static WorldShape shape(String name, String world) {
		String[] parts = name.split("/");

		if (parts.length != 2) {
			throw new IllegalStateException("the placement census names the world " + world
					+ ", whose " + name + " is not a size/density shape; " + REFRESH);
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
			throw new IllegalStateException("the placement census names the world " + world
					+ " and this build has no such shape; " + REFRESH);
		}

		return new WorldShape(size, density);
	}

	private static String text(Properties properties, String key) {
		String value = properties.getProperty(key);

		if (value == null) {
			throw new IllegalStateException("the placement census has no " + key + "; " + REFRESH);
		}

		return value.trim();
	}

	private static int count(Properties properties, String key) {
		String value = text(properties, key);

		try {
			return Integer.parseInt(value);
		} catch (NumberFormatException e) {
			throw new IllegalStateException("the placement census's " + key + " is " + value
					+ ", which is not a count; " + REFRESH, e);
		}
	}
}
