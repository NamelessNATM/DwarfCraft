package com.dwarfcraft.sim.work;

import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.journal.Acquisition;
import com.dwarfcraft.sim.journal.JournalData;
import com.dwarfcraft.sim.knowledge.KnowledgeGrant;
import com.dwarfcraft.sim.knowledge.KnowledgePoolData;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * What happens when somebody reads something (§2.5). The one door, for every reader and both clocks.
 *
 * <p><b>Nothing is unlocked here and nothing can be.</b> Reading grants beliefs, not capabilities:
 * no recipe, no map marker, no advancement, no quest state. That is a design rule rather than an
 * omission — vanilla teaches by doing, and a book that opened a recipe would make the wrong verb
 * the reward for reading. {@code ReadingUnlocksNothingTest} is the structural half of it, and it
 * scans this class along with everything the reading path can reach.
 *
 * <p>Three things happen, and they are independent:
 *
 * <ul>
 *   <li><b>The reader learns what the work's granting references teach.</b> Always — the form has no
 *       say in it, and a letter teaches exactly as much as a treatise carrying the same reference.
 *   <li><b>The journal records where they learned it.</b> Always, for the same reason: what a
 *       reader can remember about the source of a fact may not depend on a decision about canon.
 *   <li><b>The readership is bookkept, if the form says so.</b> That is the only thing a form
 *       decides about reading (§2.5).
 *   <li><b>The reader is enrolled, on the same condition.</b> Somebody who has read published
 *       literature is somebody the world has heard of, whether or not the book taught them
 *       anything — so they compose (§2.4). One condition, not two: the form's single say decides
 *       both halves of the bookkeeping, and a reader admitted to writing by a work with no reading
 *       public would be admitted by a letter nobody else can cite.
 * </ul>
 *
 * <p><b>Reading is the one thing that enrols.</b> DF keeps {@code known_written_contents} inside the
 * knowledge profile, so being recorded as a reader and having a record are the same act and the
 * profile exists before any flag is looked at. Splitting readership into {@link ReadershipData} lost
 * that relation, and this is where it is put back: enrolment is an event — you read something — and
 * not a policy about who deserves a row.
 *
 * <p><b>Payload before bookkeeping, and never the other way round.</b> A reader who learns
 * something the world does not write down is fine; a readership recorded for a reader who was never
 * taught would be the canon layer counting people who read nothing.
 *
 * <p><b>The journal is not the readership table and is not derived from it (§2.5).</b> Readership
 * answers whether a work is well known and is gated on the form; the journal answers where a fact
 * came from and is gated on nothing. Reading the second out of the first would let a decision about
 * canon silently decide whether a reader can remember their source — a letter would teach and leave
 * no trace of having taught, and a fact held with no source attached is the oracle failure arriving
 * through the back door, because a source and a date are the whole of what §2.6 asks a player to
 * weigh a claim by.
 *
 * <p><b>The reader is a figure, never a player object.</b> A player reads as their historical
 * figure (§1.4, §2.7), which is what makes a player and an NPC the same reader to everything
 * downstream — the same discipline that makes a player's scribe and a region's the same act.
 *
 * <p>Server thread only, and the stores are handed in rather than fetched: the annual pass runs
 * against its own scope, and a static reach for the server would put a live lookup inside
 * generation.
 */
public final class Reading {
	private Reading() {
	}

	/**
	 * Reads {@code work} as {@code reader}: grants what its references teach, journals where it came
	 * from, then records the readership if {@code work}'s form is bookkept.
	 *
	 * <p>Idempotent by construction. Grants are an OR into the pool, readership is a set and the
	 * journal absorbs an entry it already holds, so reading the same book a second time teaches
	 * nothing, records nothing, and marks nothing dirty.
	 *
	 * @param forms the loaded taxonomy, consulted for one bit and one bit only. A form the table has
	 *     no entry for — a pack removed it after the work was written — is bookkept: the work is
	 *     still something somebody read, and the alternative is a datapack edit quietly deleting a
	 *     civilization's canon (§2.1 — a form is a reference, resolved at use, and never repaired)
	 * @param journal where the reader's source is written down. A work that teaches nothing makes no
	 *     entry: the journal records claims, and a source that asserted nothing has none to record
	 */
	public static void read(FigureId reader, WrittenContent work, ContentForms forms,
			KnowledgePoolData pools, ReadershipData readership, JournalData journal) {
		Objects.requireNonNull(reader, "reader");
		Objects.requireNonNull(work, "work");
		Objects.requireNonNull(forms, "forms");
		Objects.requireNonNull(pools, "pools");
		Objects.requireNonNull(readership, "readership");
		Objects.requireNonNull(journal, "journal");

		List<KnowledgeGrant> learned = new ArrayList<>();

		for (ContentReference ref : work.refs()) {
			// taught(), not grant(): the role gate is what decides whether a payload counts, and
			// asking for it here rather than testing the role is what keeps the rule in one place.
			Optional<KnowledgeGrant> taught = ref.taught();

			if (taught.isPresent()) {
				pools.grant(reader, taught.get());
				learned.add(taught.get());
			}
		}

		if (!learned.isEmpty()) {
			// composedYear, never the year this call happens in. The entry carries the date of what
			// is being asserted — here, the date on the title page a player weighs recency by (§2.6)
			// — and the year the reader picked the book up is not stored anywhere (§S12.4).
			journal.record(new Acquisition.Taught(reader, work.id(), work.composedYear(), learned));
		}

		if (bookkeepsReadership(work, forms)) {
			// enrol before recording readership, and unconditionally on the payload: a work that
			// taught nothing still leaves its reader with a record, which is what makes them
			// composable (§2.4). Never clobbers, so the grants above survive it.
			pools.enroll(reader);
			readership.record(reader, work.id());
		}
	}

	/**
	 * Whether the world writes down that this work was read. The form's one say, and it is read
	 * here rather than stored on the work: a pack that decides letters are published literature
	 * changes the form file, and every letter ever written follows.
	 */
	private static boolean bookkeepsReadership(WrittenContent work, ContentForms forms) {
		return forms.form(work.form()).map(ContentForm::bookkeepsReadership).orElse(true);
	}
}
