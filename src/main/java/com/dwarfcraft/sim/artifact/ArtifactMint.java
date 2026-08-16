package com.dwarfcraft.sim.artifact;

import com.dwarfcraft.registry.ModRegistries;
import com.dwarfcraft.sim.id.ArtifactId;
import com.dwarfcraft.sim.title.TitleTuple;
import com.dwarfcraft.sim.work.WorkCarrier;

import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.ItemStack;

import java.util.Objects;
import java.util.Optional;

/**
 * The one door: something happened that deserved a name, and this is where an object gets one
 * (Artifacts §1).
 *
 * <p>Three things exist together — a flag on the item, a reference from the item to its record, and
 * the record — and they are minted here in one operation. <b>Nothing else anywhere writes the
 * flag</b>, which is asserted by {@code OneMintingDoorTest} rather than left to review: a second
 * writer would produce items claiming a name no record backs, and every read of one would resolve
 * to a well-formed absence and report nothing.
 *
 * <p><b>The flag and the reference are one component.</b> {@link ModRegistries#ARTIFACT} holds the
 * id; its presence is §1's one bit and its value is §1's reference. Two components would admit a
 * flagged stack with no id — a state §1 forbids and something would then have to check for — and
 * the type refuses it instead.
 *
 * <p><b>Nothing is promoted.</b> This takes no quality, reads no skill and weighs nothing about the
 * object: naming is a consequence of an event and never a property of the thing named (§1.1). A
 * caller that wanted to name the best sword in a hoard would have to decide that itself, and the
 * absence of any input here for it is deliberate — nothing in this system ever recomputes artifact
 * status from what an object is like, so there is no sweep and no ordering problem between an
 * object's history and its status.
 *
 * <p>Static and stateless, like {@link WorldgenProxyMint}: allocating the id is the caller's and
 * minting is this class's, which is the same split the region pipeline uses everywhere (§S3.4).
 *
 * <p><b>Live only.</b> It takes an {@link ItemStack}, so it runs on the server thread with a world
 * loaded — a stack cannot be built before one is. Worldgen names things through
 * {@link WorldgenProxyMint}, which mints a record and no item because there is no item yet: what a
 * generation pass produces is placed as a template when its region is realised.
 */
public final class ArtifactMint {
	private ArtifactMint() {
	}

	/**
	 * Names {@code stack}: it becomes an artifact, and the world gains a record of it.
	 *
	 * <p><b>The record is entered first and the item flagged second, and the order is
	 * load-bearing.</b> {@link ArtifactLedger#installRecord} refuses a duplicate by throwing, so a refusal
	 * here leaves an ordinary unflagged item; flagging first would leave a stack pointing at a record
	 * that was never entered, which is exactly the state §1 says never exists.
	 *
	 * <p><b>What the record names is read off the stack rather than passed in</b>, so the one thing
	 * that knows what the object is stays the one thing that says it. A book carries its works as a
	 * component and is named as a text — which makes asking where it is an artifact question, the
	 * same as for any other named object. Everything else is named by what it is, as a bare id.
	 *
	 * <p><b>The name is still optional here, and that is about texts only.</b> A form drawing from no
	 * text set ships untitled by design (§2.2) and a letter that becomes famous is an untitled
	 * artifact — so the mint cannot demand one without contradicting the layer above it. Nothing else
	 * may be absent: an object that is not a text takes its name from {@link ArtifactNames}, which
	 * has no empty case.
	 *
	 * <p><b>A stack of more than one is refused rather than split.</b> An artifact is one object, and
	 * naming a stack of eight would flag all eight and record one — every read would then resolve
	 * eight items to a single record, and splitting the stack here would silently hand the caller
	 * back something other than what it passed in.
	 *
	 * <p><b>It stamps a creation event, and the event names nobody.</b> §7.4: history is authored and
	 * the present is witnessed, so the founding records who made a thing and play records that it
	 * happened and when. That is a property of this door rather than of its callers — it takes a year
	 * and no figure, so there is no argument here through which a live path could attribute one, and
	 * the year is required because an event with no date is not an event.
	 *
	 * @return the record just entered, for a caller that wants to narrate what it did
	 * @throws IllegalArgumentException if the stack is empty or holds more than one item
	 * @throws IllegalStateException if the stack is already named — status is a latch (§11.2), so a
	 *     second naming is a bug in the caller and never a re-mint
	 */
	public static ArtifactRecord name(ItemStack stack, ArtifactId id, Optional<TitleTuple> title,
			Whereabouts where, int year, ArtifactLedger ledger) {
		Objects.requireNonNull(stack, "stack");
		Objects.requireNonNull(id, "id");
		Objects.requireNonNull(title, "title");
		Objects.requireNonNull(where, "where");
		Objects.requireNonNull(ledger, "ledger");

		if (stack.isEmpty()) {
			throw new IllegalArgumentException("nothing to name: an artifact is an item something "
					+ "happened to, and there is no item here (§1)");
		}

		if (stack.getCount() != 1) {
			throw new IllegalArgumentException("cannot name a stack of " + stack.getCount() + " "
					+ stack.getItem() + "; an artifact is one object, and flagging the stack would "
					+ "point every item in it at one record (§1)");
		}

		if (stack.has(ModRegistries.ARTIFACT)) {
			throw new IllegalStateException("this item is already " + stack.get(ModRegistries.ARTIFACT)
					+ " and cannot be named " + id.display() + "; artifact status is a latch, set once "
					+ "and never cleared while the item lives (§11.2)");
		}

		ArtifactRecord record = ArtifactRecord.unclaimed(id, named(stack), title,
				Creation.inPlay(year), where);

		ledger.installRecord(record);
		stack.set(ModRegistries.ARTIFACT, id);

		return record;
	}

	/**
	 * <b>Inheritance is cut</b> (Artifacts §8.3): {@code carried} is an input's components on their
	 * way onto a recipe's output, and this is that patch with the name taken out of it.
	 *
	 * <p><b>The mechanic being declined is the one that lets a named object multiply.</b> Vanilla
	 * assembles several kinds of result by applying an input's whole component patch to the recipe's
	 * template — a cloned book, a duplicated banner, a dyed shulker box, an upgraded blade — and every
	 * one of those would otherwise hand the output a reference to somebody else's record. For the
	 * cloning recipes the input survives the craft, so the world would end up with two items pointing
	 * at one record and no way to tell which of them the story is about. Everything else in this
	 * system treats naming as something that happens once, for a reason (§1.1).
	 *
	 * <p><b>This is not a clear path, and the distinction is the whole of §11.2.</b> The latch says an
	 * item's status is set once and never cleared <em>while the item lives</em>. Nothing here touches a
	 * living item: the argument is a patch on its way into an object that does not exist yet, and what
	 * comes back is the patch that object is born with. No stack loses a flag anywhere in this mod,
	 * and there is no method that could make one.
	 *
	 * <p><b>Cut for the class, restored at the doors.</b> §8.2's transformations are named again by
	 * {@link #transform} after the fact rather than exempted here, so a recipe that ought to preserve a
	 * name has to be a decision somebody wrote down. The default for anything nobody has decided about
	 * is ordinary, which is the direction that cannot silently multiply a record.
	 */
	public static DataComponentPatch uninherited(DataComponentPatch carried) {
		Objects.requireNonNull(carried, "carried");

		return carried.forget(component -> component == ModRegistries.ARTIFACT);
	}

	/**
	 * Carries a name across a transformation: {@code before} became {@code after}, and it is the same
	 * object (Artifacts §8.2).
	 *
	 * <p><b>Nothing is minted here, which is why this is not a second mint.</b> No id is allocated, no
	 * record is entered and no name is drawn — one slot on an existing record is rewritten and a dated
	 * row is filed beside it. The one thing this shares with {@link #name} is the flag, and it is in
	 * this file for exactly that reason: §1 says one file writes it, and a transformation door
	 * elsewhere would be a second writer whether or not it called itself a mint.
	 *
	 * <p><b>The flag usually arrives before this runs, and writing it anyway is the point.</b> A
	 * smithing transform assembles its result by applying the base stack's whole component patch to
	 * the recipe's template, so vanilla has already copied the reference across by the time the player
	 * takes the item. That is convenient and it is not a guarantee: it is a detail of one recipe type
	 * in one version, and §8.2 is a rule about this mod. Writing it here makes the rule ours, and the
	 * write is idempotent against vanilla's because both write the same id.
	 *
	 * <p><b>A result that already carries a different name is refused rather than overwritten.</b>
	 * That state means a path we do not understand assembled an object out of two named things, and
	 * choosing one of the two would be inventing the answer — {@link #name}'s latch says the same
	 * thing from the other side (§11.2).
	 *
	 * <p><b>An unnamed input is not an error and does most of the traffic.</b> Every ordinary upgrade
	 * in the world comes through here and leaves through this line, which is what makes the caller a
	 * hook rather than a decision: nothing upstream has to work out whether the thing in the slot was
	 * something.
	 *
	 * <p><b>A named input whose record nothing holds throws.</b> §1 says a flagged item with no record
	 * is a state that does not exist, and the honest response to finding one is to say so — the item
	 * cannot be unflagged (there is no clear path, §11.2), so silently carrying it forward would
	 * propagate the corruption into a second object and a fresh row.
	 *
	 * @param before the stack going in, read for its name before the caller consumes it
	 * @param after the stack coming out, flagged with the same reference
	 * @return the record as it now stands, or empty if the object going in was never named
	 * @throws IllegalArgumentException if either stack is empty, or if nothing is recorded under the
	 *     name the input carries
	 * @throws IllegalStateException if the result already carries a different name
	 */
	public static Optional<ArtifactRecord> transform(ItemStack before, ItemStack after, int year,
			ArtifactLedger ledger) {
		Objects.requireNonNull(before, "before");
		Objects.requireNonNull(after, "after");
		Objects.requireNonNull(ledger, "ledger");

		ArtifactId id = before.get(ModRegistries.ARTIFACT);

		if (id == null) {
			return Optional.empty();
		}

		if (after.isEmpty()) {
			throw new IllegalArgumentException("artifact " + id.display() + " was transformed into "
					+ "nothing; an object that ends is destroyed rather than transformed (§7.2, §8.2)");
		}

		ArtifactId carried = after.get(ModRegistries.ARTIFACT);

		if (carried != null && !carried.equals(id)) {
			throw new IllegalStateException("the result of transforming " + id.display() + " already "
					+ "carries " + carried.display() + "; two named objects went into one, and nothing "
					+ "here can say which of them came out (§8.2)");
		}

		// The row is filed against the record first: transform() throws for an object nothing holds,
		// and flagging first would leave the result pointing at a record that was never there (§1).
		ArtifactRecord record = ledger.resolve(id).orElseThrow(
				() -> new IllegalArgumentException("nothing is recorded under " + id.display()
						+ ", but the item being transformed says it is named that; a flagged item with "
						+ "no record is a state that does not exist (§1)"));

		Named form = named(after);

		// The same form again is a repair, a trim or a re-enchant: the object is unchanged, so there
		// is nothing to file. The name still has to reach the result, which is the line below.
		if (!form.equals(record.item())) {
			ledger.transform(Transformation.of(record, form, year));
		}

		after.set(ModRegistries.ARTIFACT, id);

		return ledger.resolve(id);
	}

	/**
	 * What this stack is, for the record: the text it carries, or the item it is.
	 *
	 * <p>The carrier is authoritative where there is one — a book's whole simulation state is its
	 * component (§S9.1), and a record naming {@code minecraft:written_book} would have thrown away
	 * which book. Reaching the item registry is legitimate here and nowhere below: the mint runs with
	 * a world loaded, and what it produces is a bare id the ledger can parse without one.
	 */
	private static Named named(ItemStack stack) {
		WorkCarrier carrier = stack.get(ModRegistries.CARRIED_WORKS);

		if (carrier != null && !carrier.excerpts().isEmpty()) {
			return Named.text(carrier);
		}

		return Named.thing(BuiltInRegistries.ITEM.getKey(stack.getItem()));
	}
}
