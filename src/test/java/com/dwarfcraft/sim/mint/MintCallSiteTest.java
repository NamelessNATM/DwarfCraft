package com.dwarfcraft.sim.mint;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * §S3.3 as a build failure: the call sites of the mint and of its trigger, pinned by name.
 *
 * <p>The compiler already makes minting impossible outside {@code com.dwarfcraft.sim.profession} —
 * {@link com.dwarfcraft.sim.profession.ProfessionTaken} cannot be built anywhere else. What the
 * compiler cannot say is what that package itself contains, or who calls into it. This reads the
 * source and says both. A trade handler that starts minting, a combat system that calls the
 * trigger, a second mixin routed into the hook, or a helper class quietly added next to the trigger
 * so it can mint too — each of them fails here, on the commit that introduces it, rather than in
 * review.
 *
 * <p>Reading source text is crude, and that is the point: it sees the call site the way a person
 * reading the diff would, and cannot be satisfied by an indirection.
 */
class MintCallSiteTest {
	private static final Path MAIN = Path.of("src/main/java");
	private static final Path TRIGGER = MAIN.resolve("com/dwarfcraft/sim/profession");
	private static final Path QUOTA = MAIN.resolve("com/dwarfcraft/sim/quota");

	/**
	 * <b>Two doors, named (§A6.4).</b> The mint takes a token, each token is built in exactly one
	 * place, and those two places are the whole set of code that can call {@code FigureLedger.mint}
	 * at all — everything else in the mod is in this test's position, able to name the types and
	 * unable to make one.
	 *
	 * <p>§S3.2 originally said one door, and the amendment is deliberate rather than a loophole. A
	 * quota actor is not somebody who took a profession: there is no workstation and no claim, so
	 * routing them through profession-taking would have kept the rule's letter by writing something
	 * untrue into the ledger. What the rule protects is that the ways the world produces people are
	 * few, named and enumerated here — and a third one still fails this test.
	 */
	@Test
	void theMintsArgumentsAreBuiltOnlyByTheTwoDoors() {
		assertEquals(
				Set.of("ProfessionMint.java"),
				filesMatching(Pattern.compile("ProfessionTaken\\.of\\(")),
				"something other than the profession-taking trigger can call the mint (§S3.2)");

		assertEquals(
				Set.of("QuotaMint.java"),
				filesMatching(Pattern.compile("QuotaTopUp\\.of\\(")),
				"something other than the quota top-up can call the mint (§A6.4)");
	}

	/**
	 * And the doors themselves are two. This is the test that fails when a third appears: a new
	 * capability type accepted by the mint has to be added here, which is the review that a new way
	 * for the world to produce people deserves.
	 */
	@Test
	void thereAreExactlyTwoDoorsIntoTheMint() {
		String ledger = read(MAIN.resolve("com/dwarfcraft/sim/figure/FigureLedger.java"));
		List<String> accepted = Pattern.compile("public Figure mint\\((\\w+) ").matcher(ledger)
				.results()
				.map(match -> match.group(1))
				.sorted()
				.toList();

		assertEquals(List.of("ProfessionTaken", "QuotaTopUp"), accepted,
				"the mint accepts a token that is not one of the two named doors (§A6.4)");
	}

	/** Each door is called from the places that own its trigger, and from nowhere else. */
	@Test
	void theQuotaDoorIsCalledOnlyByTheRecruiter() {
		assertEquals(
				Set.of("LedgerActorMint.java"),
				filesMatching(Pattern.compile("\\.toppedUp\\(")),
				"something other than the quota recruiter mints a quota actor (§A6.4)");
	}

	/** And inside the ledger, the record itself is built once: straight after the debit (§S3.4). */
	@Test
	void theFigureFactoryIsCalledOnlyByTheLedgersMint() {
		assertEquals(
				Set.of("FigureLedger.java"),
				filesMatching(Pattern.compile("Figure\\.mint\\(")),
				"a figure is built somewhere other than the ledger's mint");
	}

	/**
	 * The trigger. Two callers, and they are the same event at two distances (§S3.2): a villager
	 * claiming a workstation now, and a person who claimed one before the player arrived, arriving
	 * with the region that remembers it.
	 */
	@Test
	void theTriggerIsCalledOnlyByAWorkstationClaimAndItsGenerationTwin() {
		assertEquals(
				Set.of("RegionCommitter.java", "WorkstationHook.java"),
				filesMatching(Pattern.compile("\\.professionTaken\\(")),
				"something other than a workstation claim mints a figure (§S3.3)");
	}

	/**
	 * The live hook. Exactly one mixin reaches it — encounter, trade, combat and proximity have no
	 * route into the trigger because they have no route into this method.
	 */
	@Test
	void theLiveHookIsEnteredFromOneMixinOnly() {
		assertEquals(
				Set.of("VillagerMixin.java"),
				filesMatching(Pattern.compile("WorkstationHook\\.onVillagerDataSet\\(")),
				"a second call site reaches the live mint trigger");
	}

	/**
	 * And that mixin hooks one method. {@code setVillagerData} is the only thing vanilla calls when
	 * a profession is assigned; injecting anywhere else — a trade, a hurt, a tick — would put the
	 * trigger behind an event §S3.3 says must not mint.
	 */
	@Test
	void thatMixinHooksProfessionAssignmentOnly() {
		String source = read(MAIN.resolve("com/dwarfcraft/mixin/VillagerMixin.java"));
		List<String> targets = Pattern.compile("method\\s*=\\s*\"([^\"]+)\"").matcher(source)
				.results()
				.map(match -> match.group(1))
				.toList();

		assertEquals(List.of("setVillagerData"), targets);
	}

	/**
	 * Membership of the trigger package is minting rights, because anything inside it can build the
	 * token the mint demands. The package therefore holds the trigger and its parts, and this list
	 * is the review that adding to it deserves — a new file here is not a refactor, it is a new way
	 * for the world to produce people.
	 */
	@Test
	void onlyTheTriggerLivesInTheTriggerPackage() {
		assertEquals(
				Set.of("ClaimantResolver.java", "ProfessionChange.java", "ProfessionMint.java",
						"ProfessionTaken.java", "WorkstationHook.java"),
				names(TRIGGER));
	}

	/**
	 * The same review for the second door's package. Membership here is minting rights too — a file
	 * added beside {@link com.dwarfcraft.sim.quota.QuotaTopUp} can build the token, so this list is
	 * what makes adding one a decision rather than a refactor.
	 */
	@Test
	void onlyTheQuotaDoorLivesInTheQuotaPackage() {
		assertEquals(
				Set.of("ActorDrafts.java", "ActorMint.java", "ActorQuota.java",
						"LedgerActorMint.java", "QuotaMint.java", "QuotaTopUp.java", "Quotas.java"),
				names(QUOTA));
	}

	/** Every {@code .java} under {@code src/main/java} whose text matches, by file name. */
	private static Set<String> filesMatching(Pattern pattern) {
		Set<String> matched = new TreeSet<>();

		try (Stream<Path> sources = Files.walk(MAIN)) {
			sources.filter(path -> path.toString().endsWith(".java"))
					.filter(path -> pattern.matcher(read(path)).find())
					.forEach(path -> matched.add(path.getFileName().toString()));
		} catch (IOException failure) {
			throw new UncheckedIOException("cannot read " + MAIN.toAbsolutePath(), failure);
		}

		assertTrue(!matched.isEmpty(), "nothing matched " + pattern + "; the scan is looking in the "
				+ "wrong place and would pass however many call sites existed");
		return matched;
	}

	private static Set<String> names(Path directory) {
		try (Stream<Path> files = Files.list(directory)) {
			Set<String> found = new TreeSet<>();
			files.forEach(path -> found.add(path.getFileName().toString()));
			return found;
		} catch (IOException failure) {
			throw new UncheckedIOException("cannot list " + directory.toAbsolutePath(), failure);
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
