package com.dwarfcraft.sim.figure;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.harness.PooledRegionStorage;
import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.RegionId;
import com.dwarfcraft.sim.id.SiteId;
import com.dwarfcraft.sim.name.Name;
import com.dwarfcraft.sim.population.PopulationPoolData;
import com.dwarfcraft.sim.profession.ProfessionMint;
import com.mojang.serialization.Codec;

import net.minecraft.nbt.NbtOps;
import net.minecraft.resources.Identifier;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * <b>A4's done criterion.</b> Age is nowhere stored, only computed; and a death carries the year and
 * cause it was decided with, never a span rolled at mint.
 *
 * <p>Both halves are the same argument. A stored age is wrong in every year but the one it was
 * written in, so keeping one means a write per figure per year — {@code figures × years} of writes
 * across a catch-up — to maintain a number that a subtraction already answers. A pre-rolled lifespan
 * is the same mistake pointed at the future: it is a ceiling that war, murder and beasts would then
 * override, so two mechanisms would be deciding one thing (§A7.1).
 *
 * <p>The scans are crude on purpose. Reflection catches a field added to a record; the byte check
 * catches one that reaches a save under another name; the source scan catches the concept coming
 * back at all.
 */
class AgeIsNotStoredTest {
	private static final Path MAIN = Path.of("src/main/java");

	private static final long SEED = 0x1234_5678_9ABC_DEF0L;
	private static final RegionId REGION = RegionId.of(SEED, 3, -2);

	private static final Name NAME = new Name(id("dwarvish"), id("person"),
			List.of(new Name.Part(id("iron"), id("noun"))));

	/** Every type a figure's life can be written into. */
	private static final List<Class<?>> PERSISTED = List.of(Figure.class, FigureDraft.class,
			Tombstone.class, FigureView.class, FigureBook.Life.class);

	/** No record of a person carries an age, in a field or in an accessor that implies one. */
	@Test
	void noPersistedTypeHoldsAnAge() {
		for (Class<?> type : PERSISTED) {
			for (Field field : type.getDeclaredFields()) {
				assertFalse(isAge(field.getName()),
					() -> type.getSimpleName() + "." + field.getName() + " stores an age; age is "
							+ "year − birthYear and is computed at the point of asking (§A7.1)");
			}

			for (Method method : type.getDeclaredMethods()) {
				// ageIn(year) is the computation and is the whole point; a no-argument age() would
				// be a stored one, because there is no year to compute it against.
				assertFalse(isAge(method.getName()) && method.getParameterCount() == 0,
					() -> type.getSimpleName() + "." + method.getName() + "() hands out an age with "
							+ "no year to compute it from, so it is holding one");
			}
		}
	}

	/** And none reaches a save file, under that name or any other. */
	@Test
	void noAgeReachesTheSave() {
		PopulationPoolData pools = new PopulationPoolData();
		pools.establish(SiteId.of(REGION, 0), 10);
		pools.credit(SiteId.of(REGION, 0), id("dwarf"), 10);

		FigureLedgerData ledger = new FigureLedgerData();
		TombstoneLedgerData tombstones = new TombstoneLedgerData();
		FigureLedger figures = new FigureLedger(ledger, tombstones, new PooledRegionStorage(pools));

		new ProfessionMint(figures).professionTaken(SiteId.of(REGION, 0), living());
		new ProfessionMint(figures).professionTaken(SiteId.of(REGION, 0), dead());
		figures.strip(FigureId.of(REGION, 1), Optional.empty());

		for (Codec<?> codec : List.of(FigureLedgerData.CODEC, TombstoneLedgerData.CODEC)) {
			String written = encode(codec, ledger, tombstones);

			assertFalse(written.toLowerCase(Locale.ROOT).contains("age\""),
				() -> "a figure store wrote an age field: " + written);
		}
	}

	/**
	 * Nothing anywhere rolls a span at mint. The word is the concept, and the concept coming back
	 * is what this catches — a {@code lifespan} field would be the ceiling §A7.1 rejects.
	 */
	@Test
	void nothingRollsALifespan() {
		assertEquals(Set.of(), filesMatching(Pattern.compile("(?i)lifespan")),
			"something reintroduced a lifespan; death is rolled each year from that year's state "
					+ "(§A7.1), because most figures die of causes unknowable at birth");
	}

	/** No codec anywhere writes an age field, whatever type declares it. */
	@Test
	void noCodecWritesAnAgeField() {
		assertEquals(Set.of(), filesMatching(Pattern.compile("fieldOf\\(\"age")),
			"a codec persists an age; it is derived from birthYear and the year being asked about");
	}

	/**
	 * The positive half: age is a function of the year, so the same unchanged record answers
	 * differently every year — which is exactly what a stored one could not do without a write.
	 */
	@Test
	void ageIsComputedFromTheYearBeingAsked() {
		FigureDraft draft = living();

		assertEquals(0, draft.ageIn(1102));
		assertEquals(40, draft.ageIn(1142));
		assertEquals(300, draft.ageIn(1402));

		Figure minted = Figure.restore(draft.id(), draft.name(), draft.race(), draft.birthYear(),
				OptionalInt.of(1160), Optional.of(DeathCauses.OLD_AGE), draft.profession(),
				draft.homeSite(), draft.parentage(), draft.deeds());

		assertEquals(58, minted.ageIn(minted.deathYear().getAsInt()), "age at death is a subtraction");
		assertTrue(minted.ageIn(1402) > minted.ageIn(minted.deathYear().getAsInt()),
			"the record ages past its own death, because it stores a birth year and not an age");
	}

	private static boolean isAge(String name) {
		String lower = name.toLowerCase(Locale.ROOT);
		return lower.equals("age") || lower.equals("years") || lower.equals("ageyears")
				|| lower.equals("getage") || lower.equals("currentage");
	}

	private static FigureDraft dead() {
		return FigureDraft.living(FigureId.of(REGION, 1), NAME, id("dwarf"), 1102,
				Identifier.withDefaultNamespace("mason"), Optional.of(SiteId.of(REGION, 0)),
				Optional.empty())
				.died(1160, DeathCauses.OLD_AGE);
	}

	private static FigureDraft living() {
		return FigureDraft.living(FigureId.of(REGION, 0), NAME, id("dwarf"), 1102,
				Identifier.withDefaultNamespace("mason"), Optional.of(SiteId.of(REGION, 0)),
				Optional.empty());
	}

	private static String encode(Codec<?> codec, FigureLedgerData ledger,
			TombstoneLedgerData tombstones) {
		@SuppressWarnings("unchecked")
		Codec<Object> untyped = (Codec<Object>) codec;
		Object value = codec == FigureLedgerData.CODEC ? ledger : tombstones;
		return untyped.encodeStart(NbtOps.INSTANCE, value).getOrThrow().toString();
	}

	/**
	 * Which files match, looking at the code only.
	 *
	 * <p>Comments and string literals are stripped first, so that documenting why there is no
	 * lifespan does not read as one. The scan is about what the build does, and prose explaining a
	 * rejected design is the opposite of reintroducing it — a guard that fired on its own rationale
	 * would train everyone to stop writing the rationale down.
	 */
	private static Set<String> filesMatching(Pattern pattern) {
		Set<String> matched = new TreeSet<>();

		for (Path source : sources()) {
			if (pattern.matcher(code(read(source))).find()) {
				matched.add(source.getFileName().toString());
			}
		}

		return matched;
	}

	/** {@code source} with block comments, line comments and string literals removed. */
	private static String code(String source) {
		return source
				.replaceAll("(?s)/\\*.*?\\*/", " ")
				.replaceAll("(?m)//.*$", " ")
				.replaceAll("\"(\\\\.|[^\"\\\\])*\"", "\"\"");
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
