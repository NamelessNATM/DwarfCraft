package com.dwarfcraft.sim.office;

import java.util.Locale;

/**
 * Which gate refused a candidate a seat (§6.2, §1.5).
 *
 * <p><b>A reason rather than a boolean</b>, for {@link com.dwarfcraft.sim.marriage.Ineligibility}'s
 * reason and for one more of its own. The first is legibility: a seat that stays empty for three
 * hundred years is invisible unless something can say what stopped every candidate, and "she is
 * nine" and "he is already the king" are not the same finding about the office templates.
 *
 * <p>The second is §7.4's trap, and it is why the gates are named rather than counted. <b>The
 * precedence rejection and the pool filter that refuses anyone holding an office agree on every
 * case this tree can currently produce</b>, and they are not the same rule — one says "only move
 * up" and the other says "one seat each". A predicate answering {@code false} cannot be asserted
 * against its own producer, so the two would be tested by one fixture, and the day a pool admitted
 * an officeholder the gate list would be found to have been agreeing by accident.
 *
 * <p>Nothing branches on which one. The arms ask whether the candidate passed; this exists to be
 * printed and to be asserted on.
 */
public enum Gate {
	/**
	 * The candidate's record is a stub, so the gates below it read fields that are no longer there
	 * (§S8.3).
	 *
	 * <p><b>Not one of DF's gates.</b> DF's predicate reads a struct that always exists; a tombstone
	 * is a state it has no counterpart for, and the question "may this person hold office" has to
	 * have an answer for it anyway. It is a refusal rather than a pass because the gates a stub
	 * cannot answer are the ones that keep children and priests out of thrones, and crowning
	 * somebody on the grounds that nothing is known about them is the failure this list exists to
	 * prevent.
	 *
	 * <p>Unreachable today: the shape exists and nothing strips a figure into it (§S8.4).
	 */
	STRIPPED_RECORD("stripped_record"),

	/**
	 * Below their people's {@link com.dwarfcraft.sim.race.Race#adultAge}. DF refuses the child and
	 * baby professions here; we have neither, and childhood is an age against the same threshold the
	 * marriage gate reads, so nothing can disagree about the boundary year.
	 */
	CHILD("child"),

	/**
	 * A religious profession, and the entity is not a religion
	 * ({@link com.dwarfcraft.sim.profession.ReligiousProfessions}).
	 */
	RELIGIOUS_PROFESSION("religious_profession"),

	/**
	 * No {@link com.dwarfcraft.sim.history.EntityLinkKind#MEMBER} link to the entity whose seat this
	 * is. A stranger cannot be promoted into a polity's office by its own succession pass; the door
	 * strangers come through is tier 3, which mints them <em>with</em> the membership (§7.3).
	 */
	MEMBERSHIP("membership"),

	/**
	 * Already holds an office of this entity at or above the target's rank, so taking the seat would
	 * not be moving up (§7.4).
	 */
	PRECEDENCE("precedence"),

	/**
	 * The office's by-position source names offices and the candidate holds none of them.
	 *
	 * <p>The only gate that is not asked on every path: the argument is absent in the heir arm and
	 * in both residue tiers, and the by-position arm is the one caller that passes it (§1.5). It is
	 * also the gate every shipped office refuses everybody at, because no template names a source —
	 * which is DF's behaviour for 24 of its 30 offices and not a gap (§6).
	 */
	BY_POSITION("by_position");

	private final String key;

	Gate(String key) {
		this.key = key;
	}

	/** For command output and debug screens (legibility). */
	public String translationKey() {
		return "dwarfcraft.gate." + key;
	}

	@Override
	public String toString() {
		return key.toLowerCase(Locale.ROOT);
	}
}
