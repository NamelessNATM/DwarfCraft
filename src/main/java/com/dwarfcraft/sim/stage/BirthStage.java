package com.dwarfcraft.sim.stage;

import com.dwarfcraft.sim.birth.Midwife;
import com.dwarfcraft.sim.birth.Newborn;
import com.dwarfcraft.sim.birth.Pregnancies;
import com.dwarfcraft.sim.birth.Pregnancy;
import com.dwarfcraft.sim.figure.FigureBook;
import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.worklist.Resident;
import com.dwarfcraft.sim.worklist.WorkList;
import com.dwarfcraft.sim.worklist.WorkListKey;
import com.dwarfcraft.sim.worklist.WorkListKeys;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * A year of children being born (§4.3, §5): the third and last of the three hops, and the one that
 * calls {@link Newborn}.
 *
 * <p><b>What is re-validated here is the mother, and only the mother.</b> Every hop re-runs the
 * eligibility test rather than trusting the one before it — but by this hop the couple is no longer
 * the subject. The pregnancy is hers: she must be alive and living at a settlement this scope can
 * see, which is exactly what being on the {@code resident} list means, and that is the whole of the
 * test. Re-running the enrolment would ask whether she is still married, still co-located and still
 * matched to a living husband, and would refuse a child to every woman widowed inside her own
 * pregnancy — which is the case §4.3 built the gene snapshot to serve rather than to lose.
 *
 * <p><b>So the father is never resolved.</b> His genes travelled with the row (§4.3), and nothing
 * here looks him up, asks whether he is alive, or reads a field off him. A father who died, moved or
 * was paged out between the conception and the birth still fathers his child, and the code cannot
 * express doing otherwise — {@link Newborn.Father} carries an id and a genome and there is nothing
 * else on it to read.
 *
 * <p><b>Rows are selected by scope, never skipped by failure</b>, on the same terms as the two
 * drains before it. Both ends are required in scope even though only one of them is asked anything:
 * a child is minted with a {@link com.dwarfcraft.sim.figure.LinkKind#FATHER} link, and the commit
 * stage refuses a lineage whose parent is neither committed alongside nor already recorded (§S7.5).
 * A row this scope cannot see both ends of belongs to the scope that can, and is left for it — which
 * is what makes a pregnancy survive its couple's region being evicted.
 *
 * <p><b>A pregnancy is spent whether or not it becomes a child.</b> A selected row is dropped before
 * anything is decided about it, so a mother who died in the gap leaves the queue here and is never
 * retried.
 *
 * <p><b>The mother's affiliation is read here and the father's is not read anywhere</b> (V5.1a).
 * It comes off the same book the genome does, in the same probe-per-birth shape, and it is what
 * puts the child on its mother's polity's roster — without it every heir the succession arm gathers
 * fails the member gate (§6.2). The father supplies an id and a genome and there is nothing else on
 * him to read, so a child cannot be born into its father's civilization even by mistake.
 *
 * <p><b>Nothing here decides who the child is.</b> {@link Newborn} decides that from the parents and
 * {@link Midwife} decides where the record lands, because an id is allocated against a region and a
 * name is composed against a lexicon the tier holds. This stage decides only that a birth happens.
 */
public final class BirthStage implements Stage {
	public static final String NAME = "birth";

	/** The list this stage steps, which is what makes it get built (§A3). */
	public static List<WorkListKey<?>> consumes() {
		return List.of(WorkListKeys.RESIDENT);
	}

	@Override
	public String name() {
		return NAME;
	}

	@Override
	public StagePhase phase() {
		return StagePhase.STEP;
	}

	@Override
	public void run(StageContext context) {
		Pregnancies pregnancies = context.scope().pregnancies();
		List<Pregnancy> owed = pregnancies.dueBy(context.year());

		if (owed.isEmpty()) {
			return;
		}

		Set<FigureId> inScope = new HashSet<>(context.scope().figures());
		WorkList<Resident> residents = context.lists().get(WorkListKeys.RESIDENT);
		Map<FigureId, Resident> byFigure = new HashMap<>();

		for (Resident resident : residents.members()) {
			byFigure.put(resident.life().figure(), resident);
		}

		Midwife midwife = context.scope().midwife();
		FigureBook book = context.scope().book();
		int year = context.year();

		for (Pregnancy pregnancy : owed) {
			if (!inScope.contains(pregnancy.mother()) || !inScope.contains(pregnancy.father())) {
				continue;
			}

			pregnancies.drop(pregnancy.mother());

			Resident mother = byFigure.get(pregnancy.mother());

			if (mother == null) {
				continue;
			}

			FigureBook.Life life = mother.life();

			midwife.deliver(
					new Newborn.Mother(life.figure(), life.race(), Optional.of(mother.home()),
							book.primaryEntity(life.figure()), book.genes(life.figure())),
					new Newborn.Father(pregnancy.father(), pregnancy.fatherGenes()),
					year,
					context.random());
		}
	}
}
