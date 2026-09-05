package com.dwarfcraft.sim.office;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.dwarfcraft.sim.harness.SourceScan;
import com.dwarfcraft.sim.harness.TestPacks;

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
import java.util.stream.Stream;

/**
 * The other half of V5.1 (§6.2, §9): the five gates the list does <b>not</b> run, each with the
 * census that establishes why, so that deliberately-absent and forgotten stay distinguishable.
 *
 * <h2>Two kinds of absence, and they fail differently</h2>
 *
 * <p><b>Three are dead in vanilla</b> — the sex requirement, the creature list and the class list.
 * DF's predicate runs all three; nothing in its raws declares any of them, so the branches are
 * never taken. Building them here would be building three branches no world enters, and the census
 * is over the data: no shipped office declares one, and no field exists for a pack to declare one
 * <em>in</em>.
 *
 * <p><b>Two have no writer here</b> — the ghost bit and the active curse. There are no ghosts and
 * no curses in this tree, and §10.7's standing rule is that a gate reads no field that has no
 * producer. The census is over the code: nothing in {@code src/main/java} knows what either is, so
 * a gate reading one could only ever read a constant.
 *
 * <p>The two censuses are different on purpose. A data absence re-arms when a template declares the
 * token, and the guard that would catch that is this one. A code absence re-arms when a system
 * arrives, and half a system — a field, a flag, a call named for one — is what this catches
 * instead.
 *
 * <p>DF's ninth gate is a caste bit, {@code CAN_LEARN}. We have no castes at all, so it is absent
 * one level further up than these five and is recorded in succession.md §9 rather than guarded
 * here: there is no file it could be declared in to scan.
 */
class TheDeadGatesAreDeclaredNowhereTest {
	private static final Path OFFICES = TestPacks.SHIPPED.resolve("data");

	/** DF's {@code position_sex} / caste-sex requirement. */
	private static final Pattern SEX = Pattern.compile("\"sex|gender", Pattern.CASE_INSENSITIVE);

	/** Its allowed-creature list, and the class list beside it. */
	private static final Pattern CREATURE = Pattern.compile("creature", Pattern.CASE_INSENSITIVE);
	private static final Pattern CLASS = Pattern.compile("\"class", Pattern.CASE_INSENSITIVE);

	private static final Pattern GHOST = Pattern.compile("\\bghosts?\\b", Pattern.CASE_INSENSITIVE);
	private static final Pattern CURSE =
			Pattern.compile("\\bcurses?d?\\b", Pattern.CASE_INSENSITIVE);

	/**
	 * The data census. Scanned as text rather than through the loader, for
	 * {@code NoOfficeDeclaresAnAppointerTest}'s reason: the loader's field whitelist is one of the
	 * things a change could relax, and a guard driven through it would be relaxed by the same edit.
	 */
	@Test
	void noShippedOfficeDeclaresAnyOfTheThreeDeadGates() {
		assertEquals(Set.of(), declaring(SEX),
				"an office template declares a sex requirement. The gate is not built (§6.2) because "
						+ "vanilla declares it nowhere, so this seat's requirement is read by nothing "
						+ "and the office is filled as though it had never been written");
		assertEquals(Set.of(), declaring(CREATURE),
				"an office template declares a creature list, and no gate reads one (§6.2)");
		assertEquals(Set.of(), declaring(CLASS),
				"an office template declares a class list, and no gate reads one (§6.2)");
	}

	/**
	 * And the stronger half of the same census: a pack has nowhere to <em>put</em> one. The gate
	 * list can only be handed what an office declares, so the components of the record are the
	 * whole of what a template author can reach.
	 *
	 * <p><b>{@code byPosition} and {@code hereditary} are here and are not among the five</b> (V4.3,
	 * V6.1). They are the opposite kind of field: each has a reader — the by-position arm, and the
	 * arm switch — and a producer, the template, and an office that leaves either at its default is
	 * answered by the arms rather than ignored by them. A dead gate's field would be the half of a
	 * gate that makes an author think it is read; these two are read.
	 */
	@Test
	void anOfficeHasNoFieldAnyOfThemCouldBeDeclaredIn() {
		Set<String> declared = new TreeSet<>();

		for (RecordComponent component : Office.class.getRecordComponents()) {
			declared.add(component.getName());
		}

		assertEquals(Set.of("id", "precedence", "populationThreshold", "byPosition", "hereditary"),
				declared,
				"the office record has grown a field. The three dead gates are absent because "
						+ "nothing declares them (§9); a field for one is the half of a gate that "
						+ "makes a template author think it is read");
	}

	/** The code census for the ghost bit: no producer, so nothing to read. */
	@Test
	void nothingInTheBuildKnowsWhatAGhostIs() {
		assertEquals(Set.of(), SourceScan.filesMatching(GHOST),
				"the ghost gate is absent because this tree has no ghosts (§9), and it re-arms on a "
						+ "ghost system rather than on a flag. A field or a call named for one is "
						+ "half of the system and the whole of the gate's excuse to exist");
	}

	/** And for the curse check, which is the same absence one system over. */
	@Test
	void nothingInTheBuildKnowsWhatACurseIs() {
		assertEquals(Set.of(), SourceScan.filesMatching(CURSE),
				"the curse gate is absent because nothing here curses anybody (§9). The gate reads "
						+ "no field that has no writer (§10.7)");
	}

	/**
	 * The gate list runs exactly the gates that have producers, and the enum is the list. A gate
	 * added without an input is one that answers the same way for every candidate forever.
	 */
	@Test
	void theListRunsExactlyTheGatesWithSomethingToRead() {
		assertEquals(
				List.of(Gate.STRIPPED_RECORD, Gate.CHILD, Gate.RELIGIOUS_PROFESSION, Gate.MEMBERSHIP,
						Gate.PRECEDENCE, Gate.BY_POSITION),
				List.of(Gate.values()),
				"the gate list has changed shape. Four gates run on every path, the by-position "
						+ "requirement is the one caller's that passes it, and the stripped record is "
						+ "the state in which none of the others can be asked (§6.2, §1.5)");
	}

	/** And the data census has to be looking at the templates, or it passes by looking nowhere. */
	@Test
	void theScanSeesEveryShippedOffice() {
		assertEquals(ShippedOffices.load().size(), officeFiles().size(),
				"the office files this guard scans are not the ones the loader reads; the scan is "
						+ "reading " + OFFICES.toAbsolutePath());
	}

	private static Set<String> declaring(Pattern token) {
		Set<String> declaring = new TreeSet<>();

		for (Path file : officeFiles()) {
			if (token.matcher(read(file)).find()) {
				declaring.add(file.getFileName().toString());
			}
		}

		return declaring;
	}

	private static List<Path> officeFiles() {
		if (!Files.isDirectory(OFFICES)) {
			return List.of();
		}

		try (Stream<Path> files = Files.walk(OFFICES)) {
			return files.filter(path -> path.getParent() != null
					&& path.getParent().getFileName().toString().equals("office"))
					.filter(Files::isRegularFile)
					.toList();
		} catch (IOException failure) {
			throw new UncheckedIOException("cannot walk " + OFFICES.toAbsolutePath(), failure);
		}
	}

	private static String read(Path file) {
		try {
			return Files.readString(file);
		} catch (IOException failure) {
			throw new UncheckedIOException("cannot read " + file.toAbsolutePath(), failure);
		}
	}
}
