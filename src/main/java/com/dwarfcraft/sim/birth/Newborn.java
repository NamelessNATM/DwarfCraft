package com.dwarfcraft.sim.birth;

import com.dwarfcraft.sim.figure.Descent;
import com.dwarfcraft.sim.figure.FigureDraft;
import com.dwarfcraft.sim.figure.Relations;
import com.dwarfcraft.sim.gene.Genes;
import com.dwarfcraft.sim.gene.Genome;
import com.dwarfcraft.sim.id.EntityId;
import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.SiteId;
import com.dwarfcraft.sim.name.Name;
import com.dwarfcraft.sim.quota.ActorDrafts;
import com.dwarfcraft.sim.race.Race;
import com.dwarfcraft.sim.race.Races;

import net.minecraft.resources.Identifier;

import java.util.Objects;
import java.util.Optional;

/**
 * What a birth actually does (§5): one draft, complete, from two parents and nothing else.
 *
 * <p><b>The newborn is a full figure immediately.</b> There is no abstract child, no pending
 * person, and nothing to promote from — this returns the same {@link FigureDraft} shape every other
 * producer in the mod returns, and {@link BirthMint} records it unchanged. An intermediate state
 * would be a second kind of person for every reader downstream to know about, for the sake of a
 * transition nothing in this design has.
 *
 * <p><b>It writes the descent and nothing else.</b> Who the child was born to is a pair of links
 * and is not on the record at all (§5.2), so the one write here is into the {@link Relations} the
 * caller's own tier owns — a worker's scratch book during a region catch-up, the world's link store
 * at global scope. Taking that surface rather than returning the parents beside the draft is what
 * makes the lineage impossible to forget to record: there is no shape of this call that mints a
 * child with no parents.
 *
 * <p>Nothing else is written, resolved or loaded. The caller supplies who the parents are, because
 * only the caller's tier knows where to find them (§S7.4).
 *
 * <h2>Copied from the mother, and the fields that are not there to copy</h2>
 *
 * <p>DF moves race, civilisation id and population id as one block from whichever parent the
 * simulation is currently stepping; §5 makes it the mother, always. Of those three, one is a field
 * here:
 *
 * <ul>
 * <li><b>Race</b> is copied, and is also the child's own gene pool: {@link Genome} is mixed against
 *     the traits <em>their</em> people declares, not either parent's (§6).
 * <li><b>Population id</b> is {@link Mother#home} together with the race, because that pair is what
 *     a statistical pool is keyed by here (§S3.4). A child of this settlement belongs to this
 *     settlement, which is also what makes them a resident next year and their own children a
 *     candidate pool the year after (§4.2).
 * <li><b>Civilisation id</b> is {@link Mother#entity}, copied into the child's affiliation slot
 *     (V5.1a). It used to be the one of the three with nowhere to go; the slot arrived with T3.1
 *     and the founding writes it, so a birth that dropped it was minting people who belonged to
 *     nothing in a world whose only other producers of people both write one. <b>The copy is a tie
 *     and not a capability</b>, which is why it is admitted where a personality and an attribute
 *     are refused below: it says whose child this is, and confers nothing that could be bred for.
 * </ul>

 * <p><b>The mother's, always, and only the one slot.</b> The father is an id and a genome and there
 * is nothing else on him to read (§5.1), so there is no arrangement of this call that copies an
 * affiliation from the wrong parent. And a figure carries one primary entity rather than a link
 * list, so a child born to a founder inherits the civilization she belongs to and not the
 * government of the site she was founded at — the second membership the founding writes has no
 * carrier that crosses a tier boundary. That is a shortfall with a re-arming condition rather than
 * a decision: the day a figure record carries its whole tie list, a birth copies the list.

 * <p><b>No worship link, and that is a decision.</b> A god is drawn per figure and never per
 * civilization (§59.7) — which is what makes one settlement's faith heterogeneous from year 0 —
 * so a child inheriting its mother's god would be the one thing that rule exists to prevent, and a
 * child drawing its own would make a birth a consumer of randomness the year it happens. A newborn
 * worships nobody until something that converts people exists.
 *
 * <p><b>Cultural identity is the chain §5 describes with its last link unwired, and the first two
 * links have nowhere to read from.</b> The chain is the mother's culture, then the father's, then
 * the mother adopting her own figure id as one. Nothing here carries a culture: cultures are keyed
 * by civilisation ({@link com.dwarfcraft.sim.ethics.Cultures}) and no figure names a civilisation,
 * so there is no maternal culture to prefer and no paternal one to fall back to. The fallback is
 * the link that must stay unwired even once there is: both shipped scopes return no cultures, so
 * self-seeding every founding mother would give the world one culture per lineage — not a
 * bootstrap, but a world where culture means nothing because everyone has their own. A child with
 * no parental culture simply has none, and gains one when a producer of cultures exists.
 *
 * <h2>What is not transferred, and never will be here</h2>
 *
 * <p><b>Personality</b> is not copied because there is nothing to copy: it derives from figure
 * identity at every realisation (§S8.2), so a child has its own the moment it has an id. Family
 * resemblance still arrives — siblings draw from the same race distribution their parents drew
 * from, so they cluster without a shared draw (§5.1).
 *
 * <p><b>No skill profile is allocated.</b> DF's newborn leaves birth with a null slot filled lazily
 * on the first grant, and a figure here has no skills at all yet; allocating an empty something is
 * how a lazy slot becomes a field every figure carries. Neither this nor the personality is an
 * omission to be corrected later.
 *
 * <p><b>Attributes are not read from either parent.</b> Inheritable capability is the trap §5.1
 * names: the moment a stat passes down, breeding the best soldiers becomes a dominant strategy with
 * nothing to do with the fiction. Appearance is the whole of what is heritable, which is why
 * {@link Father} carries a genome and nothing else — a copy from the father is not refused here, it
 * is unbuildable.
 */
public final class Newborn {
	private Newborn() {
	}

	/**
	 * The child of {@code mother} and {@code father}, born in {@code year}.
	 *
	 * <p>{@code id} and {@code name} come from the tier doing the birth, for the reason they do at
	 * every other producer: an id is allocated against a region (§S2.1) and a name is composed
	 * against a lexicon the caller holds (§S10.3). Everything else is a copy from the mother, a mix
	 * of the two, or absent on purpose.
	 *
	 * @throws IllegalStateException if the mother is of a people {@code races} has no entry for —
	 *     the child's traits are that people's table, and rolling against a guess would hand a
	 *     lineage a face because a pack removed a file
	 * @throws IllegalArgumentException if the child is one of its own parents
	 */
	public static FigureDraft of(FigureId id, Name name, Mother mother, Father father, Races races,
			Relations links, int year) {
		Objects.requireNonNull(id, "id");
		Objects.requireNonNull(name, "name");
		Objects.requireNonNull(mother, "mother");
		Objects.requireNonNull(father, "father");
		Objects.requireNonNull(races, "races");
		Objects.requireNonNull(links, "links");

		if (id.equals(mother.figure()) || id.equals(father.figure())) {
			throw new IllegalArgumentException("figure " + id.display() + " was born as their own "
					+ "parent in year " + year + "; the child's id was allocated from a parent's "
					+ "rather than against the region");
		}

		Race people = races.get(mother.race()).orElseThrow(() -> new IllegalStateException(
				"a child is being born to " + mother.figure().display() + ", who is of "
						+ mother.race() + " — not a loaded people. The child's genes are mixed "
						+ "against the traits that people declares and cannot be guessed"));

		// Mixed once, here, and stored on the record (§D3). The child's id is what the draws are
		// keyed by, so this birth answers the same way whether it happens on a worker mid-catch-up
		// or at global scope, and answers it again identically if the pass is replayed.
		Genome genes = Genes.mix(id, people.traits(), mother.genes(), father.genes());

		// The whole record of descent (§5.2). Two links, dated to the birth, and no field on the
		// person: the same fact renders as "gave birth to", "sired" and "was born to" depending on
		// which end of it is being read, and there is no second copy to disagree with them.
		Descent.record(links, id, mother.figure(), father.figure(), year);

		FigureDraft child = FigureDraft.living(id, name, mother.race(), year, ActorDrafts.UNEXPLAINED,
				mother.home(), genes);

		// DF's one surviving copy of the three (§5): who she belongs to is who the child belongs to.
		// Written here rather than by the door, so that a birth with no affiliation to copy and a
		// birth into a civilization are one call with one shape — and the door reads the draft.
		return mother.entity().map(child::withPrimaryEntity).orElse(child);
	}

	/**
	 * The parent everything is copied from (§5): who she is, what people she is of, where she lives,
	 * and what she looks like.
	 *
	 * <p>Assembled by the caller out of whatever it holds — a record at global scope, a draft in a
	 * region's scratch buffer — which is the one thing about a birth that differs between the tiers.
	 *
	 * <p><b>{@code entity} is a membership and not a capability</b> (V5.1a). It is the affiliation
	 * slot the founding writes and the vacancy pass writes, read off her by whichever book the
	 * caller's tier holds, and it descends because belonging to a polity is exactly what is
	 * inherited when a dynasty has an heir — the member gate refuses every candidate without one
	 * (§6.2), so before this component the heir arm could gather children and seat none of them.
	 */
	public record Mother(FigureId figure, Identifier race, Optional<SiteId> home,
			Optional<EntityId> entity, Genome genes) {
		public Mother {
			Objects.requireNonNull(figure, "figure");
			Objects.requireNonNull(race, "race");
			Objects.requireNonNull(home, "home");
			Objects.requireNonNull(entity, "entity");
			Objects.requireNonNull(genes, "genes");
		}
	}

	/**
	 * The parent only appearance comes from (§5.1): an id, so the child can name him, and a genome,
	 * so half the mix is his.
	 *
	 * <p><b>The missing components are the design.</b> There is no race here to copy in preference
	 * to the mother's, no home to place the child at, and no capability of any kind — a birth that
	 * read one could not be written, rather than being written and reviewed.
	 *
	 * <p><b>And the genome is a snapshot</b> (§4.3): it was taken at the conception and travels with
	 * the booking, so a father who has since died, moved or been evicted still fathers the child he
	 * conceived. Nothing here resolves him.
	 */
	public record Father(FigureId figure, Genome genes) {
		public Father {
			Objects.requireNonNull(figure, "figure");
			Objects.requireNonNull(genes, "genes");
		}
	}
}
