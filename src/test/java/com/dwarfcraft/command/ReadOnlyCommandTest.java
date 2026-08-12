package com.dwarfcraft.command;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * The debug command is read-only, as a build failure rather than as a promise.
 *
 * <p>A command that inspects state is one edit away from a command that repairs it, and a repair
 * path here would be a second door onto stores whose whole design is that they have one — the mint
 * (§S3.2), the population debit (§S3.4), the write-back flush (§S6.3). This reads the package's
 * source and fails on the commit that adds one, the way {@code MintCallSiteTest} does for minting.
 *
 * <p>Reading source text is crude, and that is the point: it sees the call the way a person reading
 * the diff would, and an indirection introduced to satisfy it would be visible as exactly that.
 *
 * <p>Two things are deliberately not banned. {@code computeIfAbsent} on a saved-data store caches an
 * empty instance for a world that has never written that file, which is what every other reader in
 * the mod does and what the integrity check (§S6.5) runs before, and it never marks anything dirty —
 * so nothing reaches disk. And building a {@code FigureLedger} is free: it wraps records that are
 * already resident.
 */
class ReadOnlyCommandTest {
	private static final Path COMMANDS = Path.of("src/main/java/com/dwarfcraft/command");

	/**
	 * Every way the simulation's stores are written to, by the name the write is spelled with. Keyed
	 * by what a hit would mean, so a failure names the invariant rather than the regex.
	 */
	private static final Map<String, Pattern> WRITES = Map.ofEntries(
			Map.entry("mints a figure (§S3.2)", Pattern.compile("\\.mint\\(")),
			Map.entry("builds the mint's capability token (§S3.2)",
					Pattern.compile("ProfessionTaken|ProfessionMint|WorkstationHook")),
			Map.entry("moves a person between population tiers (§S3.4)",
					Pattern.compile("\\.debitPopulation\\(|\\.debit\\(|\\.credit\\(|\\.establish\\(")),
			Map.entry("strips a record to its stub (§S8.3)", Pattern.compile("\\.strip\\(")),
			Map.entry("writes to a ledger", Pattern.compile("\\.hear\\(|\\.copied\\(|\\.destroyed\\(")),
			Map.entry("marks a saved-data file dirty", Pattern.compile("setDirty\\(")),
			Map.entry("advances or writes back a region (§S6.4)",
					Pattern.compile("\\.markSimulated\\(|\\.flush\\(|\\.install\\(|\\.evict\\(")),
			Map.entry("pins or unpins a region seed (§S5.2)", Pattern.compile("\\.pin\\(|\\.unpin\\(")),
			Map.entry("drives the generation pipeline (§S4.5)",
					Pattern.compile("\\.tick\\(|\\.close\\(|RegionDriver\\.forServer\\(")),
			Map.entry("attaches or detaches world state",
					Pattern.compile("setAttached\\(|removeAttached\\(")));

	/**
	 * The one file §2.7 requires to write, and the one call it is allowed to make. Named rather than
	 * exempted: the scan still runs over it for every other write there is, so the removal command
	 * cannot grow a mint, a pin or a flush under cover of being the exception.
	 */
	private static final String WRITES_ONE_THING = "ContentCommand.java";

	/** The one that matters: nothing in the package writes anything, bar the stated removal. */
	@Test
	void noSubcommandMutatesAnyStore() {
		Set<String> offences = new TreeSet<>();

		for (Path source : sources()) {
			String text = read(source);

			for (Map.Entry<String, Pattern> write : WRITES.entrySet()) {
				Matcher matcher = write.getValue().matcher(text);

				if (matcher.find()) {
					offences.add(source.getFileName() + " " + write.getKey()
							+ " — matched '" + matcher.group() + "'");
				}
			}
		}

		assertEquals(Set.of(), offences, "the debug command is read-only");
	}

	/**
	 * <b>The exception, bounded.</b> §2.7 gives an operator one write — removing a content record —
	 * and this is the whole of it: one file, one removal call, and no second way in. A removal
	 * elsewhere in the package would be a second door onto the ledger, which is the shape of mistake
	 * this class exists to catch rather than a lesser version of it.
	 */
	@Test
	void theOnlyWriteIsTheContentRemoval() {
		Pattern removal = Pattern.compile("\\.remove\\(");
		Set<String> removers = new TreeSet<>();

		for (Path source : sources()) {
			if (removal.matcher(read(source)).find()) {
				removers.add(source.getFileName().toString());
			}
		}

		assertEquals(Set.of(WRITES_ONE_THING), removers,
				"a second subcommand removes records; §2.7 asks for one operator door onto the ledger");

		String source = read(COMMANDS.resolve(WRITES_ONE_THING));

		assertEquals(1, count(source, removal), "the removal command removes more than once");
		assertTrue(source.contains("content.remove(work, year)"),
				"the removal no longer goes through the content ledger's own door");
	}

	/** And it is gated a level above the reports, because it deletes a record permanently. */
	@Test
	void theRemovalIsGatedAtAdmin() {
		String source = read(COMMANDS.resolve("DwarfCraftCommand.java"));

		assertTrue(source.contains("Commands.hasPermission(Commands.LEVEL_ADMINS)"),
				"the removal branch is not gated above the reports (§2.7)");
	}

	/**
	 * And it does not acquire a mint by another name. E0 says minting has one door; a
	 * {@code /dwarfcraft mint} beside it would be a second one however carefully it was written.
	 */
	@Test
	void thereIsNoMintSubcommand() {
		for (Path source : sources()) {
			assertTrue(read(source).indexOf("literal(\"mint\"") < 0,
					source.getFileName() + " registers a mint subcommand");
		}
	}

	/** Permission level 2, pinned: a level that reads world state and cannot change it. */
	@Test
	void theCommandIsGatedAtGamemaster() {
		String source = read(COMMANDS.resolve("DwarfCraftCommand.java"));
		assertTrue(source.contains("Commands.hasPermission(Commands.LEVEL_GAMEMASTERS)"),
				"the command root is not gated at permission level 2");
		assertEquals(2, count(source, Pattern.compile("\\.requires\\(")),
				"a subcommand gained or lost a permission of its own; the only branch that carries one "
						+ "is the removal §2.7 asks for, and every report is meant to sit under the root gate");
	}

	/** Every subcommand E0 asks for is registered, so a rename cannot quietly drop one. */
	@Test
	void everySubcommandIsRegistered() {
		String source = read(COMMANDS.resolve("DwarfCraftCommand.java"));
		Set<String> registered = new TreeSet<>();
		Matcher matcher = Pattern.compile("Commands\\.literal\\(\"([a-z]+)\"\\)").matcher(source);

		while (matcher.find()) {
			registered.add(matcher.group(1));
		}

		assertEquals(Set.of("dwarfcraft", "ledger", "region", "figure", "claims", "journal", "calendar",
						"sizing", "content", "remove"),
				registered);
	}

	private static int count(String source, Pattern pattern) {
		Matcher matcher = pattern.matcher(source);
		int found = 0;

		while (matcher.find()) {
			found++;
		}

		return found;
	}

	private static List<Path> sources() {
		try (Stream<Path> files = Files.list(COMMANDS)) {
			return files.filter(path -> path.toString().endsWith(".java")).sorted().toList();
		} catch (IOException failure) {
			throw new UncheckedIOException("cannot list " + COMMANDS.toAbsolutePath(), failure);
		}
	}

	private static String read(Path path) {
		try {
			return Files.readString(path);
		} catch (IOException failure) {
			throw new UncheckedIOException("cannot read " + path.toAbsolutePath(), failure);
		}
	}
}
