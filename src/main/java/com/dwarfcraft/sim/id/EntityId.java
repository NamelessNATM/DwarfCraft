package com.dwarfcraft.sim.id;

/**
 * An id a figure can be affiliated with: the type of §E4's entity tier and of
 * {@code Figure.primaryEntity}.
 *
 * <p><b>The slot is typed on this rather than on {@link CivId}, and that is the whole point of the
 * interface existing.</b> A civilization is the only entity kind the game founds today, so a
 * civ-typed field would compile, persist and read correctly for as long as that stayed true — and
 * would be wrong on the first reassignment, silently, because a religion or a military unit is an
 * affiliation of exactly the same kind and cannot occupy a field named for a civilization. Adding a
 * kind means adding it to the permits clause and to {@link IdKind}; it does not mean touching the
 * figure record, the value resolver, or any save written before it existed.
 *
 * <p>Sealed for the reason {@link SimId} is: this narrows what may be affiliated with, and a slot
 * that accepted a {@link SiteId} or a {@link WorkId} would be a reference into the wrong ledger with
 * no compiler between it and a save.
 *
 * <p><b>A site government is the second kind, and adding it is what the paragraph above predicted
 * would happen.</b> It is a separate entity derived from a civilization rather than a field on the
 * site it governs (§S3.5), it holds the {@code residence} link that makes it that site's owner, and
 * a figure can belong to one. Nothing about the figure record, the link record or any save written
 * before it existed had to move.
 *
 * <p><b>A god is the third, and it is the one that shows the interface was not only about polities.</b>
 * A founder is minted belonging to its civilization, to the government of the site it stands on, and
 * to one of its people's gods, at three different strengths — three entries in one link list, of
 * three kinds, and the slot had to be able to hold all of them before the cohort could be written
 * (§59.7).
 *
 * <p>Not every world-scale id is one of these. A {@link WarId} names something civilizations do
 * rather than something a person belongs to, and nobody's values resolve through a war.
 */
public sealed interface EntityId extends SimId permits CivId, DeityId, GovernmentId {
}
