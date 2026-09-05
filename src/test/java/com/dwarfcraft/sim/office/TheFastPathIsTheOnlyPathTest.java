package com.dwarfcraft.sim.office;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import com.dwarfcraft.sim.harness.SourceScan;
import com.dwarfcraft.sim.history.EntityLinkKind;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.lang.reflect.RecordComponent;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;

/**
 * The other half of V7.2 (§7.2, §9): what tier 2 does <b>not</b> have, each with the census that
 * establishes why, so that deliberately-absent and forgotten stay distinguishable.
 *
 * <h2>The slow path, and why its absence is a claim about the fast one</h2>
 *
 * <p>DF's pool builder has two paths. It takes the fast one whenever the office's four
 * allowed/rejected creature and class lists are all empty, and <b>the fast path never calls the
 * eligibility predicate</b> (§1.4). Vanilla declares none of those four anywhere, so every real
 * world takes the fast path and the slow one is a branch nothing enters — which makes "the predicate
 * is not called here" the shape of the shipped tier rather than a corner of it, and is what §2.4
 * corrected: the nine-gate list runs on the arms and on tier 1, and nowhere else.
 *
 * <p>So this file asserts the negative directly. A tier that quietly started running
 * {@link CandidateGates} would pass every behavioural criterion in
 * {@code TheRosterPoolIsTheLivingWhoHoldNothingTest} — the two agree on every case this tree can
 * produce except the one that file separates — and would have made §7.4's accident into the
 * mechanism.
 *
 * <h2>And the exclusion that has nothing to read</h2>
 *
 * <p>DF's pool also drops anybody holding a mercenary, slave or prisoner link to the entity. There
 * is no such link here: {@link EntityLinkKind} ships member and worship because those are the two
 * the founding writes. That is a code absence rather than a data one — it re-arms when a link kind
 * arrives, not when a template declares a token — and the census is over both the enum and the
 * build, because half a system is a field or a call named for one.
 *
 * <p>The ghost bit and the active curse are absent one level further out and are guarded by
 * {@code TheDeadGatesAreDeclaredNowhereTest}, which owns the code census for both. They are listed
 * in §7.2 as having no counterpart because the pool would read them too; nothing is repeated here,
 * because two guards over one scan are two things to keep in step.
 */
class TheFastPathIsTheOnlyPathTest {
	private static final Path TIER = Path.of("src/main/java/com/dwarfcraft/sim/office/RosterTier.java");

	/**
	 * DF's allowed and rejected creature and class lists — the four the fast path turns on.
	 *
	 * <p>Matched as a list rather than as a word, because both words have honest vanilla meanings in
	 * this tree: {@code MobCategory.CREATURE} is a spawn category and a class is a class. What has no
	 * meaning here is an <em>allowed</em> or <em>rejected</em> one of either, which is the shape all
	 * four of DF's declarations take.
	 */
	private static final Pattern LIST = Pattern.compile(
			"(allowed|rejected|permitted|forbidden)[_A-Za-z]*(creature|class)",
			Pattern.CASE_INSENSITIVE);

	private static final Pattern EXCLUDED_LINK =
			Pattern.compile("\\bmercenar|\\bslaves?\\b|\\bprisoner", Pattern.CASE_INSENSITIVE);

	/**
	 * <b>The tier calls no predicate, which is the whole of "the fast path is the only path".</b>
	 * Asserted on the source rather than on behaviour, because a pool that ran the gate list would
	 * answer identically for every world this tree can build: the gates it would add — membership,
	 * precedence — are a fact the roster already carries and a rule the pool already overshoots.
	 */
	@Test
	void theTierRunsNoEligibilityPredicate() {
		String code = SourceScan.code(read(TIER));

		assertFalse(code.contains("CandidateGates.refusal"),
				"tier 2 calls the eligibility predicate. DF's fast path does not (§1.4), the four "
						+ "lists that would select the slow path are declared nowhere, and a tier "
						+ "that ran the gate list would make §7.4's coincidence load-bearing");
		assertFalse(code.contains("CandidateGates.admits"),
				"tier 2 calls the eligibility predicate through its boolean entry point (§1.4)");
	}

	/**
	 * And what it <em>does</em> share with the gate list is a definition rather than a gate. Two
	 * readings of what a religion is would admit a priest on one path and refuse them on the other
	 * for the same seat, so the word has one owner and the filter is duplicated on purpose.
	 */
	@Test
	void theOneThingItSharesWithTheGateListIsWhatAReligionIs() {
		assertEquals(true, SourceScan.code(read(TIER)).contains("CandidateGates.isReligion"),
				"the tier has grown its own answer to what a religion is. The filter is its own "
						+ "(§7.2); the definition under it is the gate list's, and a fork crowns a "
						+ "priest on one path and refuses them on the other");
	}

	/**
	 * <b>A pack has nowhere to declare any of the four lists</b>, so the slow path has no way of
	 * becoming reachable without an edit to the record. The office's components are the whole of what
	 * a template author can reach — the gate list is handed nothing else — which is the same census
	 * {@code TheDeadGatesAreDeclaredNowhereTest} makes for the three dead gates, read here for what
	 * it says about the tier: the day one of these fields exists, the slow path is owed.
	 */
	@Test
	void anOfficeHasNoFieldTheFourListsCouldBeDeclaredIn() {
		Set<String> declared = new TreeSet<>();

		for (RecordComponent component : Office.class.getRecordComponents()) {
			declared.add(component.getName());
		}

		assertEquals(Set.of("id", "precedence", "populationThreshold", "byPosition", "hereditary"),
				declared,
				"the office record has grown a field. If it is a creature or class list, the fast "
						+ "path is no longer the only path and tier 2 owes the slow one — the branch "
						+ "that calls the eligibility predicate per candidate (§1.4, §9)");
	}

	/** And nothing in the build names one, so the slow path is absent rather than half-built. */
	@Test
	void nothingInTheBuildKnowsWhatACreatureOrClassListIs() {
		assertEquals(Set.of(), SourceScan.filesMatching(LIST),
				"something in the build names an allowed or rejected creature or class list. The "
						+ "fast path is the only path because those four are empty in every world "
						+ "(§7.2); a field for one is half of the branch that selects the path this "
						+ "tier does not have");
	}

	/**
	 * <b>The mercenary, slave and prisoner exclusions have no link to read.</b> Two kinds are
	 * shipped, because two are written; a kind nothing mints is a case every reader handles to say
	 * nothing about, and the pool would be one of those readers.
	 */
	@Test
	void thereIsNoMercenarySlaveOrPrisonerLinkToExclude() {
		assertEquals(List.of(EntityLinkKind.MEMBER, EntityLinkKind.DEITY),
				List.of(EntityLinkKind.values()),
				"a link kind has been added. If it is a mercenary, slave or prisoner tie, tier 2's "
						+ "pool owes the exclusion that drops anybody holding one to this entity — "
						+ "which is the re-arming condition §7.2 records for it");
		assertEquals(Set.of(), SourceScan.filesMatching(EXCLUDED_LINK),
				"something in the build knows what a mercenary, a slave or a prisoner is. The "
						+ "exclusion is absent because the tie has no writer (§10.7), and it re-arms "
						+ "on the system rather than on the word");
	}

	/** The source census has to be looking at the tier, or it passes by reading nothing. */
	@Test
	void theScanSeesTheTier() {
		assertEquals(true, SourceScan.code(read(TIER)).contains("class RosterTier"),
				"the guard above is reading " + TIER.toAbsolutePath() + ", which is not the tier");
	}

	private static String read(Path file) {
		try {
			return Files.readString(file);
		} catch (IOException failure) {
			throw new UncheckedIOException("cannot read " + file.toAbsolutePath(), failure);
		}
	}
}
