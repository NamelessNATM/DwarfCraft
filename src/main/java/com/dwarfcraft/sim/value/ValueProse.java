package com.dwarfcraft.sim.value;

import com.mojang.serialization.Codec;

import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Strength bands to template sentences: the one confirmed consumption of a value (§E4, §E8).
 *
 * <p><b>This class is the only thing in the mod that calls {@link ValueResolution#of}</b>, and
 * {@code ValueProseTest} reads the source to say so. That test looks paranoid because the rule it
 * guards is a negative: DF does not confirm that values gate labour priority, dialogue, combat or
 * trade, so §E4 forbids building those hooks — not as a flag, not behind a config. A ban on code
 * nobody has written yet decays into a comment unless something fails when it is broken. The scan is
 * what fails.
 *
 * <p>A strength in the silent band yields {@link Optional#empty()}, never a placeholder sentence.
 * "This dwarf has no particular feeling about martial prowess" is a line no conversation should ever
 * produce — a figure indifferent to something simply does not bring it up, and a bank that says so
 * out loud would make every figure sound identical on the 30-odd types they do not care about.
 *
 * <p>The bank is keyed by value type and band, and a type with no bank is silent at every strength.
 * That is content, not structure (§E9.2): a pack curating the taxonomy down drops prose files, and
 * the types it keeps still speak. What a pack may not do is half-describe a type — a bank missing
 * one of its bands is a load failure, because the silence it produces is indistinguishable from
 * indifference at exactly the strengths its author cared most about.
 *
 * <p>Templates are plain sentences rather than translation keys. The bank is datapack-extensible, so
 * a key here would resolve against a lang file the pack that added the type does not own; a pack
 * translating DwarfCraft translates its own prose files. {@link #SUBJECT} is the only substitution,
 * and any other braced token fails the load rather than reaching a player verbatim (§E7).
 */
public final class ValueProse {
	/** The one substitution a template may use: who the sentence is about. */
	public static final String SUBJECT = "{name}";

	/** Any braced token, so that a misspelt {@code {nmae}} is caught rather than rendered. */
	private static final Pattern TOKEN = Pattern.compile("\\{[^}]*}");

	private final ValueBands bands;
	private final Map<Identifier, Map<Identifier, String>> bank;

	private ValueProse(ValueBands bands, Map<Identifier, Map<Identifier, String>> bank) {
		this.bands = bands;
		this.bank = bank;
	}

	/**
	 * The codec for one prose file: band id to template. The value type is the filename, never the
	 * body, as everywhere else in these registries.
	 */
	public static Codec<Map<Identifier, String>> entryCodec() {
		return Codec.unboundedMap(Identifier.CODEC, Codec.STRING).fieldOf("bands").codec();
	}

	/**
	 * The bank over {@code entries}, or an exception naming the file's own words. Every check that
	 * could otherwise surface as a missing sentence happens here, where a bad entry is still
	 * attributable to the pack that supplied it.
	 */
	public static ValueProse of(Values values, ValueBands bands,
			Map<Identifier, Map<Identifier, String>> entries) {
		Objects.requireNonNull(values, "values");
		Objects.requireNonNull(bands, "bands");
		Objects.requireNonNull(entries, "entries");

		Map<Identifier, Map<Identifier, String>> bank = new LinkedHashMap<>(entries.size());

		for (Identifier type : sorted(entries.keySet())) {
			if (values.type(type).isEmpty()) {
				throw new IllegalArgumentException("value prose for " + type + ", which is not a "
						+ "registered value type; prose is keyed by the abstraction it describes "
						+ "(§E1.2)");
			}

			bank.put(type, describe(type, bands, entries.get(type)));
		}

		return new ValueProse(bands, Map.copyOf(bank));
	}

	/** A bank that says nothing, for a pack that ships no prose files. */
	public static ValueProse empty(ValueBands bands) {
		return new ValueProse(Objects.requireNonNull(bands, "bands"), Map.of());
	}

	/**
	 * What {@code subject} would be said to care about {@code type}, or empty when they care too
	 * little for it to be worth a sentence.
	 *
	 * <p>The walk this reads is §E6's: it takes the strength the chain currently resolves to, not
	 * one flattened at mint, so a figure whose culture drifted describes their culture's present
	 * position.
	 */
	public Optional<String> sentence(ValueChain chain, Identifier type, String subject) {
		Objects.requireNonNull(chain, "chain");
		Objects.requireNonNull(type, "type");
		Objects.requireNonNull(subject, "subject");

		ValueBand band = bands.band(ValueResolution.of(chain, type).strength());

		if (band.isSilent()) {
			return Optional.empty();
		}

		return Optional.ofNullable(bank.getOrDefault(type, Map.of()).get(band.id()))
				.map(template -> template.replace(SUBJECT, subject));
	}

	/**
	 * Everything {@code subject} would be said to care about, in the value table's order. Usually a
	 * handful of sentences out of 30-odd types, which is what a sparse chain and a silent middle
	 * band are for.
	 */
	public List<String> forFigure(ValueChain chain, String subject) {
		Objects.requireNonNull(chain, "chain");

		List<String> said = new ArrayList<>();

		for (Identifier type : chain.values().ids()) {
			sentence(chain, type, subject).ifPresent(said::add);
		}

		return List.copyOf(said);
	}

	public ValueBands bands() {
		return bands;
	}

	/** How many value types have prose. Not every registered type need have any (§E9.2). */
	public int size() {
		return bank.size();
	}

	/** One template as written, unsubstituted. For the command output that shows a bank. */
	public Optional<String> template(Identifier type, Identifier band) {
		return Optional.ofNullable(bank.getOrDefault(type, Map.of()).get(band));
	}

	/** One type's bank, checked against the bands it must cover and the tokens it may use. */
	private static Map<Identifier, String> describe(Identifier type, ValueBands bands,
			Map<Identifier, String> templates) {
		Map<Identifier, String> checked = new LinkedHashMap<>(templates.size());

		for (Identifier band : sorted(templates.keySet())) {
			ValueBand declared = bands.band(band).orElseThrow(() -> new IllegalArgumentException(
					type + "'s prose names band " + band + ", which is not loaded"));

			if (declared.isSilent()) {
				throw new IllegalArgumentException(type + "'s prose declares " + declared
						+ ", the band holding indifference; a figure who does not care says nothing "
						+ "rather than saying so (§E8)");
			}

			checked.put(band, require(type, band, templates.get(band)));
		}

		for (Identifier band : bands.spoken()) {
			if (!checked.containsKey(band)) {
				throw new IllegalArgumentException(type + "'s prose has nothing to say at band "
						+ band + "; a half-described type is silent exactly where it matters most "
						+ "and reads as indifference (§E7)");
			}
		}

		return Map.copyOf(checked);
	}

	private static String require(Identifier type, Identifier band, String template) {
		if (template.isBlank()) {
			throw new IllegalArgumentException(type + "'s " + band + " template is blank; a type "
					+ "that should say nothing at a band is a type whose bands are cut wrong");
		}

		Matcher tokens = TOKEN.matcher(template);
		boolean named = false;

		while (tokens.find()) {
			if (!tokens.group().equals(SUBJECT)) {
				throw new IllegalArgumentException(type + "'s " + band + " template uses unknown "
						+ "token '" + tokens.group() + "'; the only substitution is " + SUBJECT);
			}

			named = true;
		}

		if (!named) {
			throw new IllegalArgumentException(type + "'s " + band + " template never says who it "
					+ "is about; every template carries " + SUBJECT);
		}

		return template;
	}

	/** Iteration order drives the messages above; a hash order would name a different file. */
	private static List<Identifier> sorted(Iterable<Identifier> ids) {
		List<Identifier> list = new ArrayList<>();
		ids.forEach(list::add);
		list.sort(null);
		return list;
	}
}
