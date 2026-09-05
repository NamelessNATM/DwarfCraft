package com.dwarfcraft.sim.office;

import com.dwarfcraft.sim.id.EntityId;
import com.dwarfcraft.sim.id.FigureId;

import java.util.List;

/**
 * Who belongs to an entity, as the residue cascade's second tier reads it (§7.2).
 *
 * <p>{@link RosterTier}'s pool is built out of this and nothing else, which is what makes the tier
 * a roster walk rather than a world sweep: the pass is handed one entity's people and cannot reach
 * anybody else's. Satisfied in production by {@code WorldHistory#rosterOf}, which derives the list
 * from the entity's own stored records — the property §S3.6.1 asks for, and the reason a worker
 * holding one region can answer it at all.
 *
 * <p><b>It answers with the entity's dead as well as its living, and that is not an oversight in
 * either place.</b> Membership is cumulative and nothing removes from it — an entity's figure list
 * keeps its dead, which is DF's posture and ours — so liveness is the pool builder's test rather
 * than the roster's. A seam that filtered would be a second definition of who belongs to a polity,
 * and the one that answers "is this civilization dissolved" would then be reading a different list
 * from the one that answers "who may hold its offices".
 *
 * <p>The order is the roster's own and has to be stable, because the draw over the pool is uniform
 * over positions: two runs of one world that enumerate a roster differently seat different people
 * from the same seed, and §11's census is what would go red without a line to point at.
 */
@FunctionalInterface
public interface Roster {
	/**
	 * Everybody on {@code entity}'s roster, living and dead, in a stable order.
	 *
	 * <p>Membership is what the list <em>is</em>: the tier asks no membership gate of what comes
	 * back, because a figure that is here is on this entity's roster by construction and one that is
	 * not is unreachable from the tier at all.
	 */
	List<FigureId> membersOf(EntityId entity);
}
