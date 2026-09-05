package com.dwarfcraft.sim.harness;

import net.minecraft.resources.Identifier;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Properties;
import java.util.UUID;

/**
 * The succession census: every seat the shipped world tier fills in three hundred years, written
 * down (V10.1, §11).
 *
 * <p>This is the baseline the succession pass is checked against, and it exists for the reason
 * {@link PlacementCensus} exists: <b>the pass shares one stream per entity per year</b> and §4.1's
 * seat order decides which seat spends the first draw, so getting the sort direction wrong moves
 * every draw in the pass without changing any count. That is the bond-drift class exactly, and §10
 * names this file as what catches it. Counts cannot: the same nine civilizations fill the same
 * thirty-six seats with different people in a world whose arms have quietly moved.
 *
 * <h2>What is in a row, and why exactly this</h2>
 *
 * <p>§11 asks for {@code (year, entity, office, seat index, arm taken, incoming figure)} and nothing
 * derived, and that is the first six fields. Nothing in a row is computed from another row or from
 * another field of the same one: the arm is what answered, the figure is who came back, and both are
 * read at the moment the fill happens.
 *
 * <p>Three fields sit beside them. <b>The gate that refused on the heir arm</b>, because an empty
 * heir search is three different worlds — no children, dead children, or children reached and
 * refused — and the arm returns the same emptiness for all of them; a run in which every heir starts
 * failing the membership gate is a change to the world and is invisible without it. <b>The tier 2
 * pool size</b>, because a mint out of an empty pool and a mint out of a pool that refused everybody
 * are different findings that produce the identical row otherwise. <b>The draws that fill spent</b>,
 * because §10's parity is the property the shared stream makes fragile and a per-fill count is where
 * a moved draw first shows: a world where every pick has one candidate must show zeroes all the way
 * down.
 *
 * <p>None of the three is a fold over the others. What is <em>not</em> here is anything that is: the
 * arm shares, the fill totals per office, and the mint count are all recomputable from the rows, and
 * a census carrying them would be a second thing to update and a second thing to disagree.
 *
 * <h2>The three totals that are not folds</h2>
 *
 * <p>{@link Totals} carries what the rows cannot say. A seat offered to the cascade and left empty
 * writes no row at all (§7.5), so the offers, the ones that stayed vacant, and the seats standing
 * held at the end are facts the rows are silent about — and they are the numbers §11 asks for. The
 * per-settlement drain is the other: {@link #drain()} is the pools' own withdrawal counter, which
 * counts the founding's ten as well as every promotion, so it is a read of the world rather than a
 * sum of these rows and it is what gives the drain a denominator.
 *
 * <h2>Regenerating it is a changelog line</h2>
 *
 * <p>The file is checked in and is rewritten only by a census run behind an environment variable.
 * <b>A red census is a finding until somebody writes down which mechanic moved and why</b>, and the
 * writing-down is the changelog entry that lands beside the regenerated file. A build that
 * regenerates on sight has a fixture rather than a census.
 */
public record SuccessionCensus(String shape, long seed, int years, int civilizations, Totals totals,
		List<Fill> fills, Map<UUID, Drain> drain) {
	/** Where the census writes it, relative to the project directory. */
	public static final String PATH = "src/test/resources/dwarfcraft/census/succession.properties";

	/** Where a test reads it, which is the same file by way of the test classpath. */
	private static final String RESOURCE = "/dwarfcraft/census/succession.properties";

	public static final String REFRESH = "if the move was deliberate, re-run the census and say in "
			+ "the changelog which mechanic moved: DWARFCRAFT_SUCCESSION_CENSUS=1 ./gradlew test "
			+ "--tests '*SuccessionCensusTest' --rerun";

	/** Separates a row's fields on its line, and never occurs inside one of them. */
	private static final String FIELD = "|";

	public SuccessionCensus {
		Objects.requireNonNull(shape, "shape");
		Objects.requireNonNull(totals, "totals");
		fills = List.copyOf(fills);
		drain = Map.copyOf(drain);
	}

	/** Which of the four things that can seat somebody did (§6, §7). */
	public enum Arm {
		/** The heir arm: a descendant of the person who left the seat (§6, §1.6). */
		HEIR,

		/** The by-position arm, which every shipped office refuses everybody at (§1.2, §1.5). */
		BY_POSITION,

		/** Tier 2: somebody already on the entity's roster (§7.2). */
		TIER_2,

		/** Tier 3: a stranger minted out of a settlement, with the debit that pays for them (§7.3). */
		TIER_3;

		public String key() {
			return name().toLowerCase(Locale.ROOT);
		}

		static Arm of(String key, String where) {
			for (Arm arm : values()) {
				if (arm.key().equals(key)) {
					return arm;
				}
			}

			throw new IllegalStateException("the succession census's " + where + " was filled by "
					+ key + ", which is not an arm this build has; " + REFRESH);
		}
	}

	/**
	 * One seat filled.
	 *
	 * @param entity whose seat it was. A uuid rather than an id because the world tier steps
	 *        civilizations and nothing else — {@code CivSuccession} answers for a {@code CivId} and
	 *        for no other kind — so the census writes the one kind down and the day a government
	 *        store lands, the row builder is what refuses rather than this file quietly holding two
	 *        kinds under one column
	 * @param gate what the heir arm's walk met: {@code n/a} when the declared rule did not take that
	 *        arm, {@code -} when it gathered somebody, {@code no_children} when the walk reached
	 *        nobody at all, and otherwise the gates that refused, tallied
	 * @param pool the tier 2 pool as it stood at this fill, or {@code -1} on a seat the declared rule
	 *        answered — where there was no cascade and therefore no pool, which is a different
	 *        statement from a pool of zero
	 * @param draws what the arms spent reaching this answer (§10.1). Zero is the ordinary number: a
	 *        single candidate never reaches the generator
	 */
	public record Fill(int year, UUID entity, Identifier office, int index, Arm arm, UUID figure,
			String gate, int pool, long draws) {
		public Fill {
			Objects.requireNonNull(entity, "entity");
			Objects.requireNonNull(office, "office");
			Objects.requireNonNull(arm, "arm");
			Objects.requireNonNull(figure, "figure");
			Objects.requireNonNull(gate, "gate");
		}

		/** This fill as its line in the file. */
		String line() {
			return String.join(FIELD, Integer.toString(year), entity.toString(), office.toString(),
					Integer.toString(index), arm.key(), figure.toString(), gate,
					Integer.toString(pool), Long.toString(draws));
		}

		/** What a finding says this fill is, short enough to sit beside the one it is not. */
		public String describe() {
			return "year " + year + ", " + office + "#" + index + " of " + entity + " to "
					+ figure + " by " + arm.key() + " (heir gate " + gate + ", tier 2 pool "
					+ (pool < 0 ? "-" : pool) + ", " + draws + (draws == 1 ? " draw)" : " draws)");
		}

		/**
		 * Field by field, what moved between the censused fill and this one — the whole point of a
		 * whole-run comparison being worth reading.
		 *
		 * <p>Every field, not the first: a seat that moved to a different person in a different year
		 * by a different arm is one event and reporting a third of it sends the reader back to the
		 * file.
		 */
		public String against(Fill was) {
			List<String> moved = new ArrayList<>();

			moved.add(field("year", was.year, year));
			moved.add(field("entity", was.entity, entity));
			moved.add(field("office", was.office, office));
			moved.add(field("seat", was.index, index));
			moved.add(field("arm", was.arm.key(), arm.key()));
			moved.add(field("figure", was.figure, figure));
			moved.add(field("heir gate", was.gate, gate));
			moved.add(field("tier 2 pool", was.pool, pool));
			moved.add(field("draws", was.draws, draws));
			moved.removeIf(Objects::isNull);

			return String.join(", ", moved);
		}

		private static String field(String name, Object was, Object is) {
			return Objects.equals(was, is) ? null : name + " " + was + " → " + is;
		}
	}

	/**
	 * What the rows cannot say, because a seat nobody took writes no row (§7.5).
	 *
	 * @param seats every seat the entities hold at the close of the run, held and vacant
	 * @param held how many of them somebody is sitting in
	 * @param offers how many times an arm was offered a seat at all, over the whole run
	 * @param vacated how many of those offers came back with nobody — tier 4, stated as a number
	 * @param draws what the arms spent across the run (§10). The parity measurement
	 */
	public record Totals(int seats, int held, int offers, int vacated, long draws) {
		String line() {
			return String.join(FIELD, Integer.toString(seats), Integer.toString(held),
					Integer.toString(offers), Integer.toString(vacated), Long.toString(draws));
		}

		/** Field by field, what moved. Empty when nothing did. */
		public String against(Totals was) {
			List<String> moved = new ArrayList<>();

			moved.add(Fill.field("seats", was.seats, seats));
			moved.add(Fill.field("held", was.held, held));
			moved.add(Fill.field("offers", was.offers, offers));
			moved.add(Fill.field("left vacant", was.vacated, vacated));
			moved.add(Fill.field("draws", was.draws, draws));
			moved.removeIf(Objects::isNull);

			return String.join(", ", moved);
		}
	}

	/**
	 * What one settlement has paid and what it was established with (§7.3, §11).
	 *
	 * <p>Both are read off the pools rather than counted here: {@code withdrawn} includes the
	 * founding's own ten as well as every promotion, so it is a check on the rows rather than a fold
	 * over them, and {@code established} is the denominator that says whether a drain of ninety-four
	 * is a settlement working or a settlement finished.
	 */
	public record Drain(int withdrawn, int established) {
		String line() {
			return withdrawn + "," + established;
		}
	}

	/** The checked-in census. */
	public static SuccessionCensus load() {
		Properties properties = new Properties();

		try (InputStream in = SuccessionCensus.class.getResourceAsStream(RESOURCE)) {
			if (in == null) {
				throw new IllegalStateException("no succession census at " + PATH + "; " + REFRESH);
			}

			properties.load(in);
		} catch (IOException e) {
			throw new UncheckedIOException("could not read the succession census at " + PATH, e);
		}

		int count = count(properties, "fills");
		List<Fill> fills = new ArrayList<>(count);

		for (int ordinal = 0; ordinal < count; ordinal++) {
			fills.add(fill(text(properties, "fill." + ordinal), ordinal));
		}

		Map<UUID, Drain> drain = new LinkedHashMap<>();

		for (String name : text(properties, "sites").split(",")) {
			String site = name.trim();

			if (!site.isBlank()) {
				drain.put(UUID.fromString(site), drain(text(properties, "site." + site), site));
			}
		}

		return new SuccessionCensus(text(properties, "shape"),
				Long.parseUnsignedLong(text(properties, "seed"), 16), count(properties, "years"),
				count(properties, "civilizations"), totals(text(properties, "totals")), fills, drain);
	}

	/** The dials this census was taken at, as one string, so a run at other ones says so first. */
	public String dials() {
		return shape + "@" + Long.toHexString(seed) + " over " + years + " years";
	}

	/** How this census names itself when a finding is reported against it. */
	public String describe() {
		return "succession census (" + years + " years, " + civilizations + " civilizations, "
				+ fills.size() + " fills, " + drain.size() + " settlements)";
	}

	/** Rewrites the checked-in census with this one. */
	public void write() throws IOException {
		StringBuilder out = new StringBuilder();
		out.append("# The succession census: every seat the shipped world tier fills in three\n");
		out.append("# hundred years, as the baseline a whole-run comparison is made against\n");
		out.append("# (V10.1, §11). The pass shares one stream per entity per year and §4.1's seat\n");
		out.append("# order decides which seat spends the first draw, so a wrong sort direction\n");
		out.append("# moves every draw without moving any count and no test asserting totals can\n");
		out.append("# see it.\n");
		out.append("#\n");
		out.append("# One line per seat filled, in the order the passes filled them:\n");
		out.append("#\n");
		out.append("#   year|entity|office|seat index|arm|figure|heir gate|tier 2 pool|draws\n");
		out.append("#\n");
		out.append("# The arm is which of the four answered. The heir gate is what the heir arm's\n");
		out.append("# walk met — n/a if that arm was not taken, - if it gathered somebody,\n");
		out.append("# no_children if it reached nobody, else the gates that refused. The tier 2\n");
		out.append("# pool is -1 where the declared rule answered and there was no cascade.\n");
		out.append("#\n");
		out.append("# Do not hand-edit, and do not regenerate to make a build green. A red census\n");
		out.append("# is a finding until somebody writes down which mechanic moved; regenerating\n");
		out.append("# it is a changelog line:\n");
		out.append("#\n");
		out.append("#   DWARFCRAFT_SUCCESSION_CENSUS=1 ./gradlew test \\\n");
		out.append("#       --tests '*SuccessionCensusTest' --rerun\n");
		out.append('\n');
		out.append("shape=").append(shape).append('\n');
		out.append("seed=").append(Long.toHexString(seed)).append('\n');
		out.append("years=").append(years).append('\n');
		out.append("civilizations=").append(civilizations).append('\n');
		out.append('\n');
		out.append("# seats|held|offers|left vacant|draws — what a row cannot say, because a seat\n");
		out.append("# nobody took writes no row (§7.5).\n");
		out.append("totals=").append(totals.line()).append('\n');
		out.append('\n');
		out.append("# withdrawn,established per settlement: the pools' own counter, which holds the\n");
		out.append("# founding's ten as well as every promotion (§7.3).\n");

		List<String> sites = new ArrayList<>();

		for (Map.Entry<UUID, Drain> site : ordered(drain).entrySet()) {
			sites.add(site.getKey().toString());
		}

		out.append("sites=").append(String.join(",", sites)).append('\n');

		for (Map.Entry<UUID, Drain> site : ordered(drain).entrySet()) {
			out.append("site.").append(site.getKey()).append('=').append(site.getValue().line())
					.append('\n');
		}

		out.append('\n');
		out.append("fills=").append(fills.size()).append('\n');

		for (int ordinal = 0; ordinal < fills.size(); ordinal++) {
			out.append("fill.").append(ordinal).append('=').append(fills.get(ordinal).line())
					.append('\n');
		}

		Path record = Path.of(PATH);
		Files.createDirectories(record.getParent());
		Files.writeString(record, out.toString());
	}

	/**
	 * The settlements in a stable order, so a regeneration diffs against the last one.
	 *
	 * <p>By the id as it is written rather than by {@link UUID#compareTo}, which orders on signed
	 * halves and puts {@code bce2…} before {@code 016c…}: the file is read by people, and an order
	 * nothing in it explains reads as no order at all.
	 */
	public static Map<UUID, Drain> ordered(Map<UUID, Drain> drain) {
		List<UUID> sites = new ArrayList<>(drain.keySet());
		sites.sort((one, other) -> one.toString().compareTo(other.toString()));

		Map<UUID, Drain> sorted = new LinkedHashMap<>();

		for (UUID site : sites) {
			sorted.put(site, drain.get(site));
		}

		return sorted;
	}

	private static Fill fill(String line, int ordinal) {
		String[] fields = line.split("\\" + FIELD, -1);

		if (fields.length != 9) {
			throw new IllegalStateException("the succession census's fill " + ordinal + " holds "
					+ fields.length + " fields: " + line + ". " + REFRESH);
		}

		String where = "fill " + ordinal;

		return new Fill(number(fields[0], where), UUID.fromString(fields[1]),
				Identifier.parse(fields[2]), number(fields[3], where), Arm.of(fields[4], where),
				UUID.fromString(fields[5]), fields[6], number(fields[7], where),
				number(fields[8], where));
	}

	private static Totals totals(String line) {
		String[] fields = line.split("\\" + FIELD, -1);

		if (fields.length != 5) {
			throw new IllegalStateException("the succession census's totals hold " + fields.length
					+ " fields: " + line + ". " + REFRESH);
		}

		return new Totals(number(fields[0], "totals"), number(fields[1], "totals"),
				number(fields[2], "totals"), number(fields[3], "totals"),
				number(fields[4], "totals"));
	}

	private static Drain drain(String line, String site) {
		String[] fields = line.split(",", -1);

		if (fields.length != 2) {
			throw new IllegalStateException("the succession census's settlement " + site + " holds "
					+ line + ", which is not a withdrawal and an establishment; " + REFRESH);
		}

		return new Drain(number(fields[0], "site " + site), number(fields[1], "site " + site));
	}

	private static String text(Properties properties, String key) {
		String value = properties.getProperty(key);

		if (value == null) {
			throw new IllegalStateException("the succession census has no " + key + "; " + REFRESH);
		}

		return value.trim();
	}

	private static int count(Properties properties, String key) {
		return number(text(properties, key), key);
	}

	private static int number(String value, String where) {
		try {
			return Integer.parseInt(value.trim());
		} catch (NumberFormatException e) {
			throw new IllegalStateException("the succession census's " + where + " holds " + value
					+ ", which is not a number; " + REFRESH, e);
		}
	}
}
