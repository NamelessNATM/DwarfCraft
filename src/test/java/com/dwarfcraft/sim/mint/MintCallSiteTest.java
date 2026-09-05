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
	private static final Path BIRTH = MAIN.resolve("com/dwarfcraft/sim/birth");
	private static final Path VACANCY = MAIN.resolve("com/dwarfcraft/sim/vacancy");

	/**
	 * <b>Three doors, named (§A6.4, §7.1).</b> The mint takes a token, each token is built in exactly
	 * one place, and those three places are the whole set of code that can call
	 * {@code FigureLedger.mint} at all — everything else in the mod is in this test's position, able
	 * to name the types and unable to make one.
	 *
	 * <p>§S3.2 originally said one door, and each amendment is deliberate rather than a loophole. A
	 * quota actor is not somebody who took a profession: there is no workstation and no claim. A
	 * newborn is neither — nobody claimed anything and no floor was short. Routing either through
	 * profession-taking would have kept the rule's letter by writing something untrue into the
	 * ledger. What the rule protects is that the ways the world produces people are few, named and
	 * enumerated here — and a fifth one still fails this test.
	 *
	 * <p>The fourth is a civilization's founding ruler (§S3.3.1). They took no workstation, filled no
	 * regional floor and were not born to anybody the world has a record of; they exist because a
	 * civilization was founded and is never headless.
	 *
	 * <p>The fifth is a stranger promoted out of a settlement's anonymous population because a seat
	 * fell empty and nobody already named could take it (§59.6, D4). None of the four above fits: no
	 * role was claimed, no floor was short, nobody was born, and the civilization was founded
	 * centuries earlier.
	 *
	 * <p><b>The fifth door is one file again (V7.5), and that was the deliberate act the pair was
	 * written to require.</b> V7.3 and V7.4 held two names here — F3.2's {@code VacancyPass} and
	 * §7.3's {@code MintTier}, which is that pass's promotion arm reworked so the settlement is drawn
	 * <em>inside</em> the pass rather than resolved before it — with the note that the set goes back
	 * to one on the day a shipped world runs the cascade. It does: {@code CivSuccession} answers a
	 * founded world's {@code Succession#arms} with {@code WorldgenFill}, so {@code MintTier} has a
	 * caller and F3.2's pass has no reader, and it was deleted rather than left standing beside the
	 * tier that replaced it. The set is still written as names rather than relaxed to "anything in
	 * the vacancy package", for the reason it always was.
	 */
	@Test
	void theMintsArgumentsAreBuiltOnlyByTheFiveDoors() {
		assertEquals(
				Set.of("ProfessionMint.java"),
				filesMatching(Pattern.compile("ProfessionTaken\\.of\\(")),
				"something other than the profession-taking trigger can call the mint (§S3.2)");

		assertEquals(
				Set.of("QuotaMint.java"),
				filesMatching(Pattern.compile("QuotaTopUp\\.of\\(")),
				"something other than the quota top-up can call the mint (§A6.4)");

		assertEquals(
				Set.of("QuotaMint.java"),
				filesMatching(Pattern.compile("QuotaTopUp\\.outOfTheWilds\\(")),
				"something other than the quota top-up can mint a figure nobody pays for (§A6.5)");

		assertEquals(
				Set.of("BirthMint.java"),
				filesMatching(Pattern.compile("Birth\\.of\\(")),
				"something other than the birth mint can claim a child was born and mint on it "
						+ "(§7.1)");

		assertEquals(
				Set.of("CivFounder.java"),
				filesMatching(Pattern.compile("CivFounded\\.of\\(")),
				"something other than §S3.3's mint can claim a civilization was founded and mint a "
						+ "ruler on it (§S3.3.1)");

		assertEquals(
				Set.of("MintTier.java"),
				filesMatching(Pattern.compile("Promotion\\.of\\(")),
				"something other than the residue cascade's third tier can claim a seat fell empty "
						+ "and mint a stranger out of a settlement's headcount (§59.6, §7.3)");
	}

	/**
	 * <b>The shape of mint that debits nothing, pinned to the beasts on the quota door (§A6.5).</b> A
	 * body out of the wilds leaves no headcount because it was never in one — and the value of
	 * saying so is exactly the value of this test, because the same call with a civilized draft is a
	 * person the world produced for free. It is the second door's second factory rather than a door
	 * of its own: the event is the same one, a region under its floor, and only who pays differs.
	 *
	 * <p>The birth door debits nothing either (§7.1) and is not pinned here, because there is
	 * nothing to pin: it takes no site, so the free mint is the only mint it can express and a
	 * paying one is not a call somebody could write. What guards it is
	 * {@link #thereAreExactlyFiveDoorsIntoTheMint} — and the single {@code debitPopulation} call
	 * below, which is what makes both free doors free by the same line of code rather than by two
	 * that can drift.
	 */
	@Test
	void nothingButABeastIsMintedWithoutAHeadcountToPayForIt() {
		assertEquals(
				Set.of("LedgerActorMint.java", "RegionCommitter.java"),
				filesMatching(Pattern.compile("\\.rousedFromTheWilds\\(")),
				"something other than the two quota recruiters mints a figure nobody pays for "
						+ "(§A6.5)");

		String ledger = read(MAIN.resolve("com/dwarfcraft/sim/figure/FigureLedger.java"));

		assertEquals(1,
				Pattern.compile("debitPopulation\\(").matcher(ledger).results().count(),
				"the ledger debits a site's population in more than one place; the branch that "
						+ "skips it for a beast is only safe while there is one (§S3.4, §A6.5)");
	}

	/**
	 * And the doors themselves are five. This is the test that fails when a sixth appears: a new
	 * capability type accepted by the mint has to be added here, which is the review that a new way
	 * for the world to produce people deserves. T3.1 added the fourth and F3.2 the fifth, and this
	 * is where both were reviewed.
	 */
	@Test
	void thereAreExactlyFiveDoorsIntoTheMint() {
		String ledger = read(MAIN.resolve("com/dwarfcraft/sim/figure/FigureLedger.java"));
		List<String> accepted = Pattern.compile("public Figure mint\\((\\w+) ").matcher(ledger)
				.results()
				.map(match -> match.group(1))
				.sorted()
				.toList();

		assertEquals(List.of("Birth", "CivFounded", "ProfessionTaken", "Promotion", "QuotaTopUp"),
				accepted,
				"the mint accepts a token that is not one of the five named doors (§A6.4, §7.1, "
						+ "§S3.3.1, §59.6)");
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

	/**
	 * The same review for the third door's package (§7.1). Membership here is minting rights too,
	 * and this package is the one where that is easiest to forget: most of what lives in it is the
	 * sweep and its booking store, which mint nothing and read like ordinary simulation. A file
	 * added beside {@link com.dwarfcraft.sim.birth.Birth} can build the token whatever it was added
	 * for.
	 */
	@Test
	void onlyTheBirthDoorLivesInTheBirthPackage() {
		assertEquals(
				Set.of("Birth.java", "BirthEnrolment.java", "BirthMint.java", "BirthQuota.java",
						"Conception.java", "ConceptionBook.java", "ConceptionQueue.java",
						"ConceptionQueueData.java", "ConceptionQueueStorage.java",
						"Conceptions.java", "Expectant.java", "Midwife.java", "Newborn.java",
						"Pregnancies.java", "Pregnancy.java", "PregnancyBook.java",
						"PregnancyQueue.java", "PregnancyQueueData.java",
						"PregnancyQueueStorage.java"),
				names(BIRTH));
	}

	/**
	 * The same review for the fifth door's package (§59.6). It is the smallest of the five and the
	 * one most likely to grow, because a vacancy pass is where succession, deposition and the claim
	 * work-list will all want to live — and every file added beside {@link
	 * com.dwarfcraft.sim.vacancy.Promotion} can mint a person out of a settlement whatever it was
	 * added for.
	 *
	 * <p>V7.3 is the growth this predicted, and it is the shape the note asked for rather than an
	 * exception to it: {@code MintTier} is §7.3's tier 3, which mints and therefore belongs here for
	 * the reason {@code SeatFill} names — the pass that decides <em>when</em> a seat is filled has no
	 * business being able to mint the person who fills it — and {@code Holdings} is the read surface
	 * it draws a settlement out of, which mints nothing and is exactly the kind of file this list
	 * exists to have somebody look at.
	 *
	 * <p>V7.5 takes two away rather than adding: F3.2's {@code VacancyPass} and the {@code Vacancy}
	 * record it took are deleted, because the cascade it was superseded by is now what a shipped
	 * world runs. Its candidate arm was superseded by V7.2's {@code RosterTier} — a roster walk with
	 * the officeholders out — and its promotion arm by V7.3's {@code MintTier}, which draws the
	 * settlement inside the pass instead of being handed one; {@code Vacancy} named a seat by a civ
	 * and a position, which {@code Opening} names by the seat record itself (§2.1).
	 *
	 * <p>V7.4 added the third and last of the files that remain. {@code WorldgenFill} is the binding of both arms of
	 * {@code SeatFill} — the declared rule, and the cascade's tier 2, tier 3 and tier 4 — and it is
	 * here rather than beside the pass for the same reason {@code MintTier} is: it calls the tier
	 * that mints, so a pass that could construct it in its own package would be a pass with minting
	 * rights. It builds no {@code Promotion} itself, which is the assertion above and the reason
	 * this one is a separate review.
	 */
	@Test
	void onlyTheVacancyDoorLivesInTheVacancyPackage() {
		assertEquals(
				Set.of("Holdings.java", "MintTier.java", "Promotion.java", "WorldgenFill.java"),
				names(VACANCY));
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
