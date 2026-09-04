package com.dwarfcraft.sim.birth;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.figure.FigureDraft;
import com.dwarfcraft.sim.harness.SourceScan;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.lang.reflect.Method;
import java.lang.reflect.RecordComponent;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * §5's three absences, as a build failure rather than a rule: the birth path reads no parent
 * personality, no parent skills and no parent attributes, allocates no skill profile, and produces
 * a person with no intermediate state to be promoted from.
 *
 * <p>Reading the source is crude and is the point — it sees what a person reading the diff would,
 * and cannot be satisfied by an indirection. Comments and string literals are stripped first
 * ({@link SourceScan#code}), so the paragraphs in {@link Newborn} explaining why a birth transfers
 * no personality do not read as one transferring it.
 *
 * <p><b>The absences are cheap to reintroduce and expensive to notice.</b> Every one of them is a
 * plausible-looking line: a child that inherits its mother's disposition, an empty skill table
 * "so callers do not have to null-check", a newborn record that fills in later. Each would be a
 * quiet reversal of a decision §5 and §5.1 argue at length, several systems away from whatever
 * eventually reads it.
 */
class BirthProcedureScanTest {
	private static final Path PROCEDURE =
			Path.of("src/main/java/com/dwarfcraft/sim/birth/Newborn.java");

	/**
	 * <b>Nothing inheritable but appearance (§5.1).</b> The moment a stat passes down, the game
	 * acquires dynasty min-maxing and <em>breed the best soldiers</em> as a dominant strategy that
	 * has nothing to do with the fiction — so the guard is on the whole vocabulary, not on a
	 * particular field somebody might add.
	 */
	@Test
	void theBirthPathNamesNoPersonalitySkillOrAttribute() {
		for (String forbidden : List.of("Personalit", "Skill", "skill", "Attribute", "attribute")) {
			assertEquals(List.of(), matches(Pattern.compile(forbidden)),
					forbidden + " is named in the birth procedure; §5 transfers none of the three, "
							+ "and §5.1 is why appearance is the only thing that descends");
		}
	}

	/**
	 * And it is not merely that they are unnamed: the two things a birth is handed cannot express
	 * one. A parent arrives as an id, a race, a home, an affiliation and a genome — there is no
	 * handle on either parent that a capability could be read through, so reintroducing inheritance
	 * means widening these records, which fails here.
	 *
	 * <p><b>{@code entity} is the one component added since, and it is admitted because it is a tie
	 * rather than a capability</b> (V5.1a). Belonging to a polity is what an heir inherits; it
	 * confers nothing that could be bred for, and the member gate refuses every candidate without
	 * one (§6.2). The guard's subject is inheritable <em>capability</em>, so the list is widened
	 * deliberately here rather than the assertion being loosened to stop asking.
	 */
	@Test
	void neitherParentIsHandedAnythingACapabilityCouldBeReadFrom() {
		assertEquals(List.of("figure", "race", "home", "entity", "genes"),
				components(Newborn.Mother.class),
				"the mother a birth reads has grown a component; everything §5 copies from her is "
						+ "already here, so a new one is something new descending");

		assertEquals(List.of("figure", "genes"), components(Newborn.Father.class),
				"the father a birth reads has grown a component; he supplies an id so the child can "
						+ "name him and a genome so half the face is his, and copying anything else "
						+ "from him would also be copying from the wrong parent (§5)");
	}

	/**
	 * <b>No skill profile is allocated</b>, which is a stronger statement than the scan above: DF's
	 * newborn leaves birth with a null slot filled lazily on the first grant, and the reflex that
	 * breaks it is allocating an empty table so that nothing downstream has to handle an absence.
	 * A figure here has no skills at all, so there is nothing for a birth to allocate — and this is
	 * what fails if that ever stops being true and a birth is where the field gets its first value.
	 */
	@Test
	void noSkillProfileExistsForABirthToAllocate() {
		List<String> accessors = new ArrayList<>();

		for (Method method : FigureDraft.class.getDeclaredMethods()) {
			String name = method.getName().toLowerCase(java.util.Locale.ROOT);

			if (name.contains("skill") || name.contains("attribute") || name.contains("personalit")) {
				accessors.add(method.getName());
			}
		}

		assertEquals(List.of(), accessors,
				"a figure draft carries skills, attributes or a personality; a birth is the first "
						+ "place that would have to decide what a newborn's are (§5)");
	}

	/**
	 * <b>The newborn is a full figure, with no intermediate state and nothing to promote from.</b>
	 * The procedure returns the same draft every other producer returns, and the door records it
	 * unchanged — so there is no second shape of person for any reader downstream to know about.
	 */
	@Test
	void theProcedureProducesAFinishedDraftAndTheDoorRecordsIt() {
		List<String> produced = new ArrayList<>();

		for (Method method : Newborn.class.getDeclaredMethods()) {
			if (java.lang.reflect.Modifier.isPublic(method.getModifiers())) {
				produced.add(method.getReturnType().getSimpleName());
			}
		}

		assertEquals(List.of("FigureDraft"), produced,
				"the birth procedure produces something that is not a finished draft (§5)");

		assertTrue(read(PROCEDURE).contains("FigureDraft.living("),
				"the birth builds its draft some way other than the living-person factory every "
						+ "other producer uses; a second construction path is where an intermediate "
						+ "state gets in");
	}

	/** Lines of the procedure's code — comments and literals stripped — matching {@code pattern}. */
	private static List<String> matches(Pattern pattern) {
		List<String> found = new ArrayList<>();

		for (String line : SourceScan.code(read(PROCEDURE)).split("\n")) {
			if (pattern.matcher(line).find()) {
				found.add(line.strip());
			}
		}

		return found;
	}

	private static List<String> components(Class<?> record) {
		List<String> names = new ArrayList<>();

		for (RecordComponent component : record.getRecordComponents()) {
			names.add(component.getName());
		}

		return names;
	}

	private static String read(Path path) {
		try {
			return Files.readString(path);
		} catch (IOException failure) {
			throw new UncheckedIOException("cannot read " + path.toAbsolutePath(), failure);
		}
	}
}
