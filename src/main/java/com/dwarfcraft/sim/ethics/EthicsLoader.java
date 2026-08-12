package com.dwarfcraft.sim.ethics;

import com.dwarfcraft.DwarfCraft;
import com.dwarfcraft.sim.value.ValueBand;
import com.dwarfcraft.sim.value.ValueBands;
import com.dwarfcraft.sim.value.ValueProse;
import com.dwarfcraft.sim.value.ValueType;
import com.dwarfcraft.sim.value.Values;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;

import net.fabricmc.fabric.api.resource.v1.ResourceLoader;

import net.minecraft.resources.FileToIdConverter;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.util.profiling.InactiveProfiler;
import net.minecraft.util.profiling.ProfilerFiller;

import java.io.BufferedReader;
import java.io.IOException;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

/**
 * Loads the registries of §E1 and §E8 — {@code dwarfcraft/ethic_trigger},
 * {@code dwarfcraft/ethic_stance}, {@code dwarfcraft/value_type}, {@code dwarfcraft/value_band} and
 * {@code dwarfcraft/value_prose} — into the {@link Ethics}, {@link Values} and {@link ValueProse}
 * tables.
 *
 * <p>One listener for all of them, not one each, because the checks these registries need are checks
 * <em>between</em> them: an id may not be both an act and an abstraction (§E1.2), and a prose file
 * must name a value type that exists and bands that tile the scale (§E8). Separate listeners have no
 * ordering between them and no shared view, so those checks would have to run somewhere later,
 * against tables already handed out — which is the version of the check that cannot fail the load.
 * Values are otherwise untouched by this class's ethics half, and nothing downstream reads one table
 * through the other (§E1).
 *
 * <p>Malformed content hard-fails the reload naming the file and the token, per §E7. That includes
 * a field the entry does not declare: silently ignoring {@code formal_sanctions} for
 * {@code formal_sanction} would hand crime a stance that quietly stopped being a formal sanction,
 * which is exactly the class of failure "no silent default" is aimed at. Files are read directly
 * rather than through {@code SimpleJsonResourceReloadListener}, whose contract is to log a bad file
 * and continue.
 */
public final class EthicsLoader extends SimplePreparableReloadListener<EthicsLoader.Tables> {
	public static final Identifier LISTENER_ID = DwarfCraft.id("ethics");

	private static final FileToIdConverter TRIGGERS =
			FileToIdConverter.json("dwarfcraft/ethic_trigger");
	private static final FileToIdConverter STANCES =
			FileToIdConverter.json("dwarfcraft/ethic_stance");
	private static final FileToIdConverter VALUE_TYPES =
			FileToIdConverter.json("dwarfcraft/value_type");
	private static final FileToIdConverter VALUE_BANDS =
			FileToIdConverter.json("dwarfcraft/value_band");
	private static final FileToIdConverter VALUE_PROSE =
			FileToIdConverter.json("dwarfcraft/value_prose");

	/** What one file may say. A trigger and a value type are a name; the rest have a body. */
	private static final Set<String> NO_FIELDS = Set.of();
	private static final Set<String> STANCE_FIELDS = Set.of("position", "formal_sanction");
	private static final Set<String> BAND_FIELDS = Set.of("min", "max");
	private static final Set<String> PROSE_FIELDS = Set.of("bands");

	/** Every table from one reload. They travel together only as far as the swap below. */
	public record Tables(Ethics ethics, Values values, ValueBands bands, ValueProse prose) {
	}

	/**
	 * Datapack content, not world data, so it hangs off the listener. Written on the reload thread
	 * and read by simulation on the main thread; the reference swap is atomic and what it points at
	 * is immutable.
	 */
	private volatile Tables tables;

	EthicsLoader() {
	}

	/**
	 * Whether any pack in {@code resources} declares {@code token} as an act or an abstraction.
	 *
	 * <p>For the loaders of the other registries §E1.2's key space reaches into — knowledge flags
	 * are the third thing a work can point at as a bare token (§2.1) and are loaded by a listener
	 * with no ordering against this one, so the check has to be against the files rather than
	 * against a table that may not exist yet. Triggers and value types only: stances and bands share
	 * the key space but are not tokens anything points at.
	 */
	public static boolean declaresTopic(ResourceManager resources, Identifier token) {
		return resources.getResource(TRIGGERS.idToFile(token)).isPresent()
				|| resources.getResource(VALUE_TYPES.idToFile(token)).isPresent();
	}

	/** Registers the loader and returns it. Call once, from mod init. */
	public static EthicsLoader register() {
		EthicsLoader loader = new EthicsLoader();
		ResourceLoader.get(PackType.SERVER_DATA).registerReloadListener(LISTENER_ID, loader);
		return loader;
	}

	/**
	 * The ethics from the most recent reload.
	 *
	 * @throws IllegalStateException before the first datapack load. There is no legal empty value
	 *         here (see {@link Ethics}), so returning one would turn a lifecycle bug into a world
	 *         where nothing is a crime.
	 */
	public Ethics ethics() {
		return loaded().ethics();
	}

	/** The value types from the most recent reload. Throws before the first load, as above. */
	public Values values() {
		return loaded().values();
	}

	/** The strength bands from the most recent reload. Throws before the first load, as above. */
	public ValueBands bands() {
		return loaded().bands();
	}

	/** The prose bank from the most recent reload. Throws before the first load, as above. */
	public ValueProse prose() {
		return loaded().prose();
	}

	/**
	 * Runs both halves of a reload against {@code resources} on the calling thread. Package-private
	 * so tests drive the exact prepare/apply pair the server runs rather than parsing the files down
	 * a second path.
	 */
	Tables reloadFrom(ResourceManager resources) {
		ProfilerFiller profiler = InactiveProfiler.INSTANCE;
		apply(prepare(resources, profiler), resources, profiler);
		return loaded();
	}

	@Override
	protected Tables prepare(ResourceManager resources, ProfilerFiller profiler) {
		// One map across all three registries: §E1.2's key spaces are disjoint, so a second
		// declaration of an id is a clash no matter which directory it came from.
		Map<Identifier, String> declaredIn = new HashMap<>();

		Map<Identifier, EthicTrigger> triggers =
				read(resources, TRIGGERS, NO_FIELDS, EthicTrigger::codec, declaredIn);
		Map<Identifier, EthicStance> stances =
				read(resources, STANCES, STANCE_FIELDS, EthicStance::codec, declaredIn);
		Map<Identifier, ValueType> valueTypes =
				read(resources, VALUE_TYPES, NO_FIELDS, ValueType::codec, declaredIn);
		Map<Identifier, ValueBand> valueBands =
				read(resources, VALUE_BANDS, BAND_FIELDS, ValueBand::codec, declaredIn);

		// Prose is keyed by the value type it describes, so its ids are value type ids by design and
		// deliberately do not enter the shared key space above — a fresh map, not declaredIn.
		Map<Identifier, Map<Identifier, String>> prose = read(resources, VALUE_PROSE, PROSE_FIELDS,
				id -> ValueProse.entryCodec(), new HashMap<>());

		Values values = Values.of(valueTypes);
		ValueBands bands = ValueBands.of(valueBands);

		return new Tables(Ethics.of(triggers, stances), values, bands,
				ValueProse.of(values, bands, prose));
	}

	@Override
	protected void apply(Tables loaded, ResourceManager resources, ProfilerFiller profiler) {
		tables = loaded;
		DwarfCraft.LOGGER.info(
				"Loaded {} ethic triggers, {} stances, {} value types and prose for {} of them",
				loaded.ethics().triggerCount(), loaded.ethics().stanceCount(),
				loaded.values().size(), loaded.prose().size());
	}

	@Override
	public String getName() {
		return LISTENER_ID.toString();
	}

	private Tables loaded() {
		Tables current = tables;

		if (current == null) {
			throw new IllegalStateException("ethics read before the first datapack reload");
		}

		return current;
	}

	/**
	 * Every file under {@code files}, parsed strictly. {@code declaredIn} carries the ids already
	 * claimed by an earlier registry so that a clash can name both sources; it is updated in place.
	 */
	private static <T> Map<Identifier, T> read(ResourceManager resources, FileToIdConverter files,
			Set<String> fields, Function<Identifier, Codec<T>> codec,
			Map<Identifier, String> declaredIn) {
		Map<Identifier, T> loaded = new LinkedHashMap<>();

		files.listMatchingResources(resources).forEach((file, resource) -> {
			Identifier id = files.fileToId(file);
			String source = file + " (pack " + resource.sourcePackId() + ")";
			String clash = declaredIn.putIfAbsent(id, source);

			if (clash != null) {
				throw new IllegalStateException(id + " is declared twice: " + clash + " and " + source
						+ ". Ethic triggers, stances, value types and bands share one key space and "
						+ "are disjoint within it (§E1.2)");
			}

			loaded.put(id, parse(file, resource, fields, codec.apply(id)));
		});

		return loaded;
	}

	private static <T> T parse(Identifier file, Resource resource, Set<String> fields,
			Codec<T> codec) {
		JsonObject json = readObject(file, resource);

		for (String key : json.keySet()) {
			if (!fields.contains(key)) {
				throw new IllegalStateException(file + " declares unknown field '" + key
						+ "'; this entry accepts " + (fields.isEmpty() ? "no fields" : fields));
			}
		}

		return codec.parse(JsonOps.INSTANCE, json)
				.getOrThrow(message -> new IllegalStateException(file + ": " + message));
	}

	private static JsonObject readObject(Identifier file, Resource resource) {
		try (BufferedReader reader = resource.openAsReader()) {
			JsonElement json = JsonParser.parseReader(reader);

			if (!json.isJsonObject()) {
				throw new IllegalStateException(file + " is not a JSON object");
			}

			return json.getAsJsonObject();
		} catch (IOException | JsonParseException e) {
			throw new IllegalStateException("failed to read " + file, e);
		}
	}
}
