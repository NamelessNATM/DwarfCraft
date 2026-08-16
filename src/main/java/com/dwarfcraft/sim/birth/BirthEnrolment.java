package com.dwarfcraft.sim.birth;

import com.dwarfcraft.sim.figure.LinkKind;
import com.dwarfcraft.sim.figure.Relations;
import com.dwarfcraft.sim.figure.Relationship;
import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.race.Race;
import com.dwarfcraft.sim.race.Races;
import com.dwarfcraft.sim.sex.Sex;
import com.dwarfcraft.sim.sex.Sexes;
import com.dwarfcraft.sim.worklist.Resident;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * Whether a resident enrols in their site's candidate pool this year (§4.2). The birth path's
 * equivalent of {@link com.dwarfcraft.sim.marriage.MarriageGate}, and deliberately not that gate.
 *
 * <p>Pure: it reads the resident, this year's spouse index, this year's residents and the peoples'
 * declared data, and writes nothing.
 *
 * <p><b>This is not Entry 18's five-condition guard.</b> That guard — same site, race, opposite sex,
 * spouse link, ready-to-breed flag — was read off a figure-stepping routine whose only caller
 * iterates the beast work-list. It is the beast reproduction path (§4). Building it here would have
 * given us monsters breeding correctly and nobody else.
 *
 * <h2>What is checked, and what is deliberately not</h2>
 *
 * <p><b>No race check.</b> The marriage gate already made one, and asking again would be the same
 * rule in two places that can drift.
 *
 * <p><b>No orientation check, and no opposite-sex rule.</b> A same-sex couple never enrols because
 * of who the two of them are, not because a case was written for them.
 *
 * <p><b>Co-location is checked here</b> rather than in any gate, which is why the marriage gate
 * compares no location at all (§3.2): a couple may marry across sites, and only a couple living
 * together has children.
 *
 * <p><b>Nothing checks whether she is already booked.</b> A pending booking reserves nobody, exactly
 * as a pending match does (§3.1) — the store is keyed by mother, so a second draw naming her keeps
 * the first record, and a pool filtered on who was already promised would be a reservation system
 * nobody asked for.
 */
public final class BirthEnrolment {
	private BirthEnrolment() {
	}

	/**
	 * Who is married to whom this year, from one walk of the store.
	 *
	 * <p>One walk and not a probe per resident, for the reason
	 * {@link com.dwarfcraft.sim.marriage.SingleListProducer} walks it once: the scratch tier answers
	 * {@code of(figure)} by scanning every link it holds, so asking it per resident per year would
	 * cost residents × links in a pass that runs for three centuries.
	 *
	 * <p>Only {@link LinkKind#SPOUSE}. A {@link LinkKind#DECEASED_SPOUSE} is a marriage that has
	 * ended (§3.4), and a widow who conceived by her dead husband would be the sweep reading the
	 * link kind and not the marriage.
	 */
	public static Map<FigureId, FigureId> spouses(Relations links) {
		Objects.requireNonNull(links, "links");
		Map<FigureId, FigureId> spouses = new HashMap<>();

		for (Relationship bond : links.all()) {
			if (bond.kind() != LinkKind.SPOUSE) {
				continue;
			}

			spouses.put(bond.from(), bond.to());
			spouses.put(bond.to(), bond.from());
		}

		return spouses;
	}

	/**
	 * {@code resident} as a pool candidate, or an absence if they do not enrol.
	 *
	 * @param resident somebody on this year's {@code resident} list, which is what makes them alive
	 *     and resident at a site in scope
	 * @param spouses this year's spouse index, from {@link #spouses}
	 * @param residents this year's residents by figure — how a husband is resolved, and what makes
	 *     "he is alive and lives at the same site" one lookup rather than three
	 * @param races the peoples both of them are of, for the two sexes this derives
	 * @throws IllegalStateException if either figure is of a people {@code races} has no entry for.
	 *     Their sex is drawn against that people's declared distribution, and guessing it would
	 *     enrol whoever a pack happened to remove
	 */
	public static Optional<Expectant> enrol(Resident resident, Map<FigureId, FigureId> spouses,
			Map<FigureId, Resident> residents, Races races) {
		Objects.requireNonNull(resident, "resident");
		Objects.requireNonNull(spouses, "spouses");
		Objects.requireNonNull(residents, "residents");
		Objects.requireNonNull(races, "races");

		FigureId husband = spouses.get(resident.life().figure());

		if (husband == null) {
			return Optional.empty();
		}

		// The husband resolves out of the same list she is on, which answers three of the four
		// conditions at once: he is on it because he is alive and lives at a site this scope can
		// see, and an absence is a spouse who is dead, evicted, or living somewhere else entirely.
		Resident spouse = residents.get(husband);

		if (spouse == null || !spouse.home().equals(resident.home())) {
			return Optional.empty();
		}

		// Sex is derived, so it costs a digest per candidate per year and is asked after the cheap
		// conditions have already refused most of them.
		if (sexOf(resident, races) != Sex.FEMALE || sexOf(spouse, races) != Sex.MALE) {
			// §4.2 states this half as "the spouse is alive and male", on the reading that a
			// same-sex couple then never enrols. That is true of two women and false of two men —
			// one of them would enrol as a mother — so the condition is stated as the pair it
			// actually is. It is still not an opposite-sex rule: nothing here reads an orientation,
			// and nothing branches on the couple being same-sex.
			return Optional.empty();
		}

		return Optional.of(new Expectant(resident.home(), resident.life(), husband));
	}

	private static Sex sexOf(Resident resident, Races races) {
		Optional<Race> people = races.get(resident.life().race());

		if (people.isEmpty()) {
			throw new IllegalStateException("figure " + resident.life().figure().display() + " is of "
					+ resident.life().race() + ", which no loaded people declares; their sex is drawn "
					+ "against that people's distribution and cannot be guessed");
		}

		return Sexes.derive(resident.life().figure(), people.get().sex());
	}
}
