package com.dwarfcraft.sim.work;

import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.knowledge.KnowledgePool;
import com.dwarfcraft.sim.value.ValueProfile;
import com.dwarfcraft.sim.value.ValueType;
import com.dwarfcraft.sim.value.Values;

import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * §2.4's values agenda: for 11 of the 26 forms, an even coin adds the author's strongest value.
 *
 * <p>Four steps, in this order, and each of them can end it:
 *
 * <ol>
 * <li><b>The form's row.</b> A form outside §2.4's 11 never carries an agenda, and it is asked first
 * because it is one of the two that are not about the author — a form that does not argue should not
 * consume a draw deciding whether this author would have.
 * <li><b>A scholar.</b> An author who has studied nothing never argues (C4c). Asked before the coin,
 * as DF asks it, so that somebody with nothing to argue from does not consume one.
 * <li><b>An even coin.</b> Adopted at face value: half the works in an arguing form argue. It is what
 * keeps a form from being a tell, so that finding an essay does not tell you it has an axe to grind.
 * <li><b>Best-of-three on absolute strength.</b> Three uniform draws over the values the author holds
 * of their own, keeping the largest {@code |strength|}.
 * </ol>
 *
 * <h2>Why a scholar, and why only that much of it</h2>
 *
 * <p>DF derives one boolean per value from the author's knowledge and runs its tournament over those
 * alone, so <em>what</em> somebody argues is bounded by what they studied. That derivation — which
 * knowledge admits which value — has never been read out of the binary, and inventing a pairing here
 * would be wrong data in every generated world rather than a landmine waiting for a real pool, the
 * same failure {@code FormCandidates.BY_FACET} was emptied over.
 *
 * <p>What survives the missing census is its boundary: under <em>any</em> pairing, an author who
 * holds no knowledge admits no values and cannot argue. That half is mapping-independent, so it is
 * adopted here in full, and the filtering half stays visibly open (§2.9, C4c) rather than guessed at.
 * The gap that remains is that a scholar argues over their whole profile instead of the part their
 * studies admit — an author arguing too widely, never an author arguing who should not.
 *
 * <h2>Why absolute, and why three</h2>
 *
 * <p><b>Absolute</b>, because a value someone despises is as much a thing to write a book about as
 * one they revere: {@link com.dwarfcraft.sim.value.ValueStrength}'s scale is signed and runs through
 * indifference at zero, so the far ends are the convictions and the middle is the shrug. The
 * reference records the type and not the strength, so a work arguing <em>against</em> tradition and
 * one arguing for it are the same reference — what separates them is the author, which is where the
 * strength stayed.
 *
 * <p><b>Three</b>, because one draw would be uniform over everything the author holds and would make
 * a figure's mild positions as likely to be argued as their fierce ones, while a straight maximum
 * would make every work by one author argue the same value forever. Best-of-three biases toward
 * conviction and leaves the tail reachable: an author writes mostly about what they care most about,
 * and occasionally about something else.
 *
 * <p>The three draws are always taken once the author has anything to draw from, including when they
 * hold exactly one value and the answer cannot vary. Skipping them for a one-value author would make
 * the stream's position depend on how many values a figure happens to hold, and two regenerations of
 * one region would then disagree about everything composed after them (§S7.7).
 *
 * <h2>Determinism</h2>
 *
 * <p>The candidate list is built by walking {@link Values#ids()}, which is sorted, and keeping what
 * the profile covers — never by iterating the profile, whose backing map has no ordering contract.
 * Ties go to the earliest draw, so the same author on the same stream argues the same value in every
 * process.
 */
public final class ValueAgenda implements Agendas {
	/** How many candidates are drawn before the strongest of them is kept (§2.4). */
	public static final int DRAWS = 3;

	private final ContentForms forms;
	private final Values values;
	private final Profiles profiles;
	private final Forms.Records records;

	ValueAgenda(ContentForms forms, Values values, Profiles profiles, Forms.Records records) {
		this.forms = Objects.requireNonNull(forms, "forms");
		this.values = Objects.requireNonNull(values, "values");
		this.profiles = Objects.requireNonNull(profiles, "profiles");
		this.records = Objects.requireNonNull(records, "records");
	}

	@Override
	public Optional<ContentReference> agenda(FigureId author, Identifier form, RandomSource random) {
		Objects.requireNonNull(author, "author");
		Objects.requireNonNull(form, "form");
		Objects.requireNonNull(random, "random");

		// A form no pack declares argues nothing, the same way an unknown form is bookkept by
		// default elsewhere: the absence of a row is not a row saying yes.
		if (!forms.form(form).map(ContentForm::carriesValuesAgenda).orElse(false)) {
			return Optional.empty();
		}

		// No record and an empty one are one answer here, unlike in Forms, where the first is a
		// refusal: an author the world has never heard of has studied nothing as surely as one who
		// has learned nothing, and neither of them argues. Nothing is refused either way — the work
		// is still written, it just asserts nothing.
		if (records.knowledge(author).map(KnowledgePool::held).map(Map::isEmpty).orElse(true)) {
			return Optional.empty();
		}

		if (!random.nextBoolean()) {
			return Optional.empty();
		}

		Optional<ValueProfile> profile = profiles.profile(author);

		if (profile.isEmpty()) {
			return Optional.empty();
		}

		List<Identifier> held = held(profile.get());

		if (held.isEmpty()) {
			return Optional.empty();
		}

		Identifier strongest = strongest(profile.get(), held, random);

		// Through the loaded type rather than the bare id, so a work cannot argue a value the tables
		// do not declare (§2.1). Present by construction: held() drew the id out of the registry.
		ValueType type = values.type(strongest).orElseThrow(() -> new IllegalStateException(
				strongest + " is covered by a value profile and is not a registered type; §E6's "
						+ "resolution cannot promise never to fail over a dangling reference"));

		// No payload. A work arguing a value asserts the value, not a fact about the world, and
		// there is no knowledge flag for duty to grant (§2.5).
		return Optional.of(new ContentReference(ReferenceTarget.of(type), ReferenceRole.VALUE_AGENDA));
	}

	/** What the author holds of their own, in registry order. Sorted, so the draw is reproducible. */
	private List<Identifier> held(ValueProfile profile) {
		List<Identifier> held = new ArrayList<>();

		for (Identifier type : values.ids()) {
			if (profile.covers(type)) {
				held.add(type);
			}
		}

		return held;
	}

	/**
	 * {@link #DRAWS} uniform draws over {@code held}, keeping the one the author holds most
	 * strongly in either direction. Ties keep the earlier draw, which is what makes the walk
	 * order-stable rather than merely order-dependent.
	 */
	private Identifier strongest(ValueProfile profile, List<Identifier> held, RandomSource random) {
		Identifier best = null;
		int strongest = 0;

		for (int draw = 0; draw < DRAWS; draw++) {
			Identifier candidate = held.get(random.nextInt(held.size()));
			int strength = profile.strength(candidate).orElseThrow();

			if (best == null || Math.abs(strength) > Math.abs(strongest)) {
				best = candidate;
				strongest = strength;
			}
		}

		return best;
	}

	@Override
	public String toString() {
		return "Agendas[" + forms.all().stream().filter(ContentForm::carriesValuesAgenda).count()
				+ " of " + forms.size() + " forms argue, over " + values.size() + " values]";
	}
}
