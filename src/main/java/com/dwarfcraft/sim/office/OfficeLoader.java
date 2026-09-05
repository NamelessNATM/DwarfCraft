package com.dwarfcraft.sim.office;

import com.dwarfcraft.DwarfCraft;
import com.dwarfcraft.sim.race.CivTemplateLoader;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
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
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/**
 * Loads {@code data/<ns>/dwarfcraft/office/<name>.json} into {@link Offices} (§60, V0.1).
 *
 * <p><b>Malformed hard-fails the reload, naming the file and the token</b>, the discipline every
 * loader in this tree keeps: an office that quietly failed to parse is a seat whose precedence and
 * threshold both vanish, and a seat with no precedence is one the pass sorts wherever it happens to
 * land.
 *
 * <p>Two things fail rather than default:
 *
 * <ul>
 *   <li>a field the entry does not declare. {@code precedance} would leave the codec reporting a
 *       missing {@code precedence}, which names the field that is right rather than the one that is
 *       wrong;
 *   <li><b>the appointer token in particular</b>, which is not in the accepted set and therefore
 *       fails here — see §7.1 and {@code NoOfficeDeclaresAnAppointerTest}. The whitelist is the
 *       mechanism; the scan is what keeps the whitelist from being widened by the same edit that
 *       wanted the field.
 * </ul>
 *
 * <h2>A held token fails differently from a misspelled one, and V7.1 is why</h2>
 *
 * <p>{@code precedance} is a typo and the message that helps is the list of fields an office
 * accepts. The appointer token is not a typo: it is the entry gate of a tier this tree has decided
 * not to build, and a pack author copying a DF raws line has no way to know that the field they
 * wrote routes their office to a cascade tier that does not exist (§7.1). <b>This is the only door
 * that token has</b> — {@link Office} carries no component for it, so no office value in any world
 * can declare one and the entry gate's tier choice has nothing to branch on — which makes this
 * refusal the loud failure §7.1 asks for, one layer earlier than the gate and naming what closes
 * it.
 *
 * <p>So {@link #HELD_FIELDS} is a separate refusal with a separate sentence, and the two are checked
 * in that order. Held and forgotten stay distinguishable at the place a pack author meets them,
 * which is the same rule {@code NothingHeldIsForgottenTest} keeps for the build.
 *
 * <p><b>Nothing here resolves an office against a roster, or a roster against this table.</b>
 * Reload listeners have no ordering between them, so a cross-check would pass or fail by luck; the
 * same seam {@link CivTemplateLoader} keeps with the races it names. What fails here is the token,
 * and the reference fails at the dereference — {@link Offices#get}, where the table is in hand.
 */
public final class OfficeLoader extends SimplePreparableReloadListener<Offices> {
	public static final Identifier LISTENER_ID = DwarfCraft.id("office");

	private static final FileToIdConverter OFFICES = FileToIdConverter.json("dwarfcraft/office");

	/**
	 * What one office file may say. The two numbers are required, and the two succession
	 * declarations default to naming nobody and to false (see {@link Office#codec}); the set is
	 * deliberately short beyond them: an appointer, a superseding office and the three dead gates of
	 * §6.2 are all absent by decision, and each is a field a copied DF raws line would try to write.
	 */
	private static final Set<String> FIELDS =
			Set.of("precedence", "population_threshold", "by_position", "hereditary");

	/**
	 * The fields that are <b>held rather than unknown</b>: a token naming a mechanism this tree has
	 * decided not to build, mapped to the sentence saying which one, why there is no substitute, and
	 * what re-arms it.
	 *
	 * <p>One entry, and it is §7.1's. A field here is not in {@link #FIELDS} and would fail the load
	 * either way; what this changes is the message, and the message is the whole point — the generic
	 * refusal reads as a spelling mistake and invites the pack author to look for the field that is
	 * spelled right, which for this token is the field that does not exist because the tier behind it
	 * does not exist.
	 *
	 * <p>A token leaving this map is the mechanism landing, and the marker test is what makes that a
	 * decision somebody takes rather than a line somebody deletes.
	 */
	private static final Map<String, String> HELD_FIELDS = Map.of("appointer",
			"tier 1 of the residue cascade is not built and is held on an agreement or promise "
					+ "system (succession.md §7.1, §9). The tier draws its candidates out of that "
					+ "officeholder's own revealed promises of office — the seat goes to somebody who "
					+ "was owed it — and this world has no agreements and no promises to read, so "
					+ "there is nothing for the tier to be built out of and no proxy that keeps the "
					+ "mechanic. The cascade's entry gate is an else: an office declaring this is "
					+ "routed to a tier that does not exist, and its seat is filled by nobody, "
					+ "silently, every year for as long as the world runs. Remove the token, or build "
					+ "the agreement system and the tier with it");

	/**
	 * Datapack content, not world state, so it hangs off the listener. Written on the reload thread
	 * and read by simulation on the main thread; the reference swap is atomic and what it points at
	 * is immutable.
	 */
	private volatile Offices offices;

	OfficeLoader() {
	}

	/** Registers the loader and returns it. Call once, from mod init. */
	public static OfficeLoader register() {
		OfficeLoader loader = new OfficeLoader();
		ResourceLoader.get(PackType.SERVER_DATA).registerReloadListener(LISTENER_ID, loader);
		return loader;
	}

	/**
	 * The offices from the most recent reload.
	 *
	 * @throws IllegalStateException before the first datapack load. An empty table here would turn a
	 *         lifecycle bug into a world whose every roster entry dangles, which is a legal state a
	 *         pack can author and must not be reachable by accident.
	 */
	public Offices offices() {
		Offices loaded = offices;

		if (loaded == null) {
			throw new IllegalStateException("offices read before the first datapack reload");
		}

		return loaded;
	}

	/**
	 * Runs both halves of a reload against {@code resources} on the calling thread. Package-private
	 * so tests drive the exact prepare/apply pair the server runs rather than parsing the files down
	 * a second path.
	 */
	Offices reloadFrom(ResourceManager resources) {
		ProfilerFiller profiler = InactiveProfiler.INSTANCE;
		apply(prepare(resources, profiler), resources, profiler);
		return offices();
	}

	@Override
	protected Offices prepare(ResourceManager resources, ProfilerFiller profiler) {
		Map<Identifier, Office> loaded = new LinkedHashMap<>();

		OFFICES.listMatchingResources(resources).forEach((file, resource) -> {
			Identifier id = OFFICES.fileToId(file);
			loaded.put(id, parse(file, resource, id));
		});

		return Offices.of(loaded);
	}

	@Override
	protected void apply(Offices loaded, ResourceManager resources, ProfilerFiller profiler) {
		offices = loaded;

		if (loaded.isEmpty()) {
			DwarfCraft.LOGGER.warn("No offices loaded from data/<ns>/dwarfcraft/office; every roster "
					+ "entry in this world names an office that resolves to nothing");
		} else {
			DwarfCraft.LOGGER.info("Loaded {} offices", loaded.size());
		}
	}

	@Override
	public String getName() {
		return LISTENER_ID.toString();
	}

	private static Office parse(Identifier file, Resource resource, Identifier id) {
		JsonObject json = readObject(file, resource);

		for (String key : json.keySet()) {
			// Held before unknown, because a held token is a field somebody meant to write. The
			// generic message would send them looking for a spelling, and the thing they need to be
			// told is that the tier behind the token is not in this build (§7.1).
			String held = HELD_FIELDS.get(key);

			if (held != null) {
				throw new IllegalStateException(file + " declares '" + key + "', which is held rather "
						+ "than unknown: " + held);
			}

			if (!FIELDS.contains(key)) {
				throw new IllegalStateException(file + " declares unknown field '" + key
						+ "'; an office accepts " + FIELDS);
			}
		}

		try {
			return Office.codec(id).parse(JsonOps.INSTANCE, json)
					.getOrThrow(message -> new IllegalStateException(file + ": " + message));
		} catch (IllegalArgumentException refused) {
			// An office's own invariants fire inside the codec, which knows the numbers but not the
			// file they came from. Rethrown rather than swallowed: a pack author needs the filename.
			throw new IllegalStateException(file + ": " + refused.getMessage(), refused);
		}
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
