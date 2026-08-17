package com.dwarfcraft.registry;

import com.dwarfcraft.DwarfCraft;
import com.dwarfcraft.pregen.PreGeneration;
import com.dwarfcraft.sim.id.ArtifactId;
import com.dwarfcraft.sim.id.SimIdCodecs;
import com.dwarfcraft.sim.id.SiteId;
import com.dwarfcraft.sim.loot.SiteBookFunction;
import com.dwarfcraft.sim.region.RegionApproachTracker;
import com.dwarfcraft.sim.region.RegionDriver;
import com.dwarfcraft.sim.sizing.CivDensity;
import com.dwarfcraft.sim.sizing.CivilizationCount;
import com.dwarfcraft.sim.sizing.WorldSize;
import com.dwarfcraft.sim.sizing.WorldSizing;
import com.dwarfcraft.sim.time.WorldAge;
import com.dwarfcraft.sim.work.WorkCarrier;
import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;

import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;

import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.util.context.ContextKey;
import net.minecraft.world.flag.FeatureFlagSet;
import net.minecraft.world.level.gamerules.GameRule;
import net.minecraft.world.level.gamerules.GameRuleCategory;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.gamerules.GameRuleType;
import net.minecraft.world.level.gamerules.GameRuleTypeVisitor;

import java.util.OptionalInt;

/**
 * Single entry point for custom registries (simulation record types, job types, etc.).
 * Nothing registers a registry inline elsewhere — a second registration site is how ids drift
 * between the server and a save.
 */
public final class ModRegistries {
	/** Three centuries, the span every worked example in the design notes runs. */
	public static final int DEFAULT_PRE_HISTORY_YEARS = 300;

	/**
	 * The value {@link #CIVILIZATIONS} holds when nobody has turned it: not a count, but the absence
	 * of one, resolved against the world size at the point of use.
	 */
	public static final int CIVILIZATIONS_DERIVED = -1;

	/**
	 * Which regions someone is near, hung off the overworld (§S4.2).
	 *
	 * <p>Deliberately not persistent: it is derived from where players are standing, so a save that
	 * carried it would restore a stale answer to a question the next scan re-answers for free.
	 */
	public static final AttachmentType<RegionApproachTracker> REGION_APPROACH =
			AttachmentRegistry.createDefaulted(DwarfCraft.id("region_approach"),
					RegionApproachTracker::new);

	/**
	 * The region generation pipeline for the world, hung off the overworld (§S4.5).
	 *
	 * <p>Not persistent, and could not be: it is a worker pool and a resident set. What it produces
	 * is saved through the ledgers and the region write-back store; the machinery that produced it
	 * is rebuilt every time the world opens.
	 */
	public static final AttachmentType<RegionDriver> REGION_PIPELINE =
			AttachmentRegistry.create(DwarfCraft.id("region_pipeline"));

	/**
	 * The founding an operator is running, hung off the overworld (§A13).
	 *
	 * <p>Not persistent, and could not be: it is a worker pool and a cursor through the world's
	 * years. A save that carried it would restore a founding that is not running, and the world's
	 * age — written only by a founding that finished — is already the record of whether one did.
	 */
	public static final AttachmentType<PreGeneration> PRE_GENERATION =
			AttachmentRegistry.create(DwarfCraft.id("pre_generation"));

	/**
	 * What an item says about the works it carries (§S9.1) — the carrier half of the split, and the
	 * only simulation state a book holds.
	 *
	 * <p>Persistent, because it is the item; network-synchronised, because the client has to render
	 * the book it is holding and rendering is all the client does (server-authoritative). Neither
	 * codec carries anything about the work itself: both ends resolve the id against the global
	 * ledger, which is what lets the book outlive the eviction of the region that wrote it.
	 */
	public static final DataComponentType<WorkCarrier> CARRIED_WORKS = Registry.register(
			BuiltInRegistries.DATA_COMPONENT_TYPE,
			DwarfCraft.id("carried_works"),
			DataComponentType.<WorkCarrier>builder()
					.persistent(WorkCarrier.CODEC)
					.networkSynchronized(WorkCarrier.STREAM_CODEC)
					.build());

	/**
	 * That this item is something, and which something (Artifacts §1) — the flag and the reference,
	 * as one component.
	 *
	 * <p><b>Presence is the bit and the value is the pointer.</b> §1 counts them as two of the three
	 * things that exist together, and a boolean beside an id would admit a flagged item with nothing
	 * to resolve — a state §1 forbids, and one every reader would then have to handle. Here it cannot
	 * be written down.
	 *
	 * <p><b>A latch</b> (§11.2): {@link com.dwarfcraft.sim.artifact.ArtifactMint} is the only thing
	 * that writes it, nothing clears it, and it leaves the world only when the item does. It is a
	 * fact rather than a cache, so it has no rebuild path and needs none.
	 *
	 * <p>Persistent, because it is the item. Network-synchronised, because the client renders the
	 * name on the thing in a hand and rendering is all the client does — the id is what it asks the
	 * server about, never what it decides from.
	 */
	public static final DataComponentType<ArtifactId> ARTIFACT = Registry.register(
			BuiltInRegistries.DATA_COMPONENT_TYPE,
			DwarfCraft.id("artifact"),
			DataComponentType.<ArtifactId>builder()
					.persistent(SimIdCodecs.ARTIFACT)
					.networkSynchronized(SimIdCodecs.ARTIFACT_STREAM)
					.build());

	/**
	 * Which place a container's loot belongs to (§2.4), for the roll that fills it.
	 *
	 * <p>A loot context key rather than a registry entry, because vanilla's are keys too: parameters
	 * are named, not registered, and this one travels beside the origin a chest already supplies.
	 * Whoever rolls the table decides what to put in it; a roll that omits it is legal and produces
	 * no book, which is the case {@link com.dwarfcraft.sim.loot.SiteBookFunction} exists to answer
	 * with silence.
	 */
	public static final ContextKey<SiteId> LOOT_SITE = new ContextKey<>(DwarfCraft.id("site"));

	/**
	 * The loot function that fills a ruin's chest out of that ruin's own history (§2.4, §S9.4).
	 *
	 * <p>Registered here so the id exists in exactly one place: the datapack JSON names it, the
	 * loader dispatches on it, and a second naming site is how a shipped table ends up pointing at a
	 * function this build does not have — which vanilla resolves as a load error on the table rather
	 * than as anything a player could read.
	 */
	public static final MapCodec<SiteBookFunction> SITE_BOOK = Registry.register(
			BuiltInRegistries.LOOT_FUNCTION_TYPE,
			DwarfCraft.id("site_book"),
			SiteBookFunction.CODEC);

	/**
	 * How many years of history the world has before anybody plays it (§A9).
	 *
	 * <p><b>A game rule because that is the world-creation surface 26.2 actually has.</b> Rules are
	 * a registry in this version ({@code Registries.GAME_RULE}) and the create-world screen edits
	 * them before the world exists, so a registered rule is a dial on the creation screen without a
	 * client mixin, without a screen of our own, and without a config file the server half would
	 * have to be told about. The alternative surfaces were checked first: world presets do not carry
	 * arbitrary values, and a datapack would put the choice behind the Data Packs button rather than
	 * in front of the player making it.
	 *
	 * <p><b>It is read exactly once, at creation</b>, and written into the world's own record
	 * ({@code WorldAgeStorage}). Changing it afterwards with {@code /gamerule} does nothing, because
	 * every year already written down is dated against the captured value. That is the one place
	 * this diverges from what a game rule normally means, and it is why the rule is an input to
	 * creation rather than the storage of the answer.
	 *
	 * <p>The default is three centuries: enough history that a region entered on the first day has
	 * something to have happened, and the span every worked example in the design notes uses.
	 */
	public static final GameRule<Integer> PRE_HISTORY_YEARS = Registry.register(
			BuiltInRegistries.GAME_RULE,
			DwarfCraft.id("pre_history_years"),
			new GameRule<>(
					GameRuleCategory.MISC,
					GameRuleType.INT,
					IntegerArgumentType.integer(0, WorldAge.MAX_PRE_HISTORY_YEARS),
					GameRuleTypeVisitor::visitInteger,
					Codec.intRange(0, WorldAge.MAX_PRE_HISTORY_YEARS),
					years -> years,
					DEFAULT_PRE_HISTORY_YEARS,
					FeatureFlagSet.of()));

	/**
	 * How far the civilized world goes (§S7.1b), as a {@link WorldSize} ordinal.
	 *
	 * <p><b>An ordinal because game rules in 26.2 are {@code INT} or {@code BOOL} and nothing
	 * else.</b> An enum dial has to travel as a number, and the conversion lives on the enum
	 * ({@link WorldSize#fromRuleValue}) so both ends of it are one file apart. The sizing menu is
	 * what a player actually turns; this is the transport, and it is also the surface a hand-edited
	 * {@code level.dat} or a {@code /gamerule} before first start can reach.
	 *
	 * <p>Read once, at world creation, exactly like {@link #PRE_HISTORY_YEARS}: the extent it
	 * produces is what every region, site and figure is placed against, so a later change is
	 * reported and ignored rather than applied to a world that is already standing.
	 */
	public static final GameRule<Integer> WORLD_SIZE = Registry.register(
			BuiltInRegistries.GAME_RULE,
			DwarfCraft.id("world_size"),
			ordinalRule(WorldSize.values().length, WorldSize.DEFAULT.ruleValue()));

	/**
	 * How full the civilized world is (§S7.1b, §S7.1c), as a {@link CivDensity} ordinal. Same
	 * transport, same read-once discipline, and the dial that actually sets founding cost — sites
	 * bound job sites and job sites bound figures (§S3.6).
	 */
	public static final GameRule<Integer> CIV_DENSITY = Registry.register(
			BuiltInRegistries.GAME_RULE,
			DwarfCraft.id("civ_density"),
			ordinalRule(CivDensity.values().length, CivDensity.DEFAULT.ruleValue()));

	/**
	 * How many civilizations the world founds with (§S3.2.1), or {@link #CIVILIZATIONS_DERIVED} for
	 * whatever the world size implies.
	 *
	 * <p><b>The dial is {@code 0..300} and the rule is one wider.</b> Every count in that range is a
	 * world somebody could ask for — nought civilizations is a legal, and legible, answer — so there
	 * is no value left over to mean "untouched". {@code -1} is not a position on the dial; it is the
	 * absence of one, and it is the default because a size-derived default cannot be written into a
	 * game rule that has to be a constant. A hand-edited {@code level.dat} that sets the size and
	 * nothing else therefore still gets the count that size implies, rather than the count the
	 * <em>default</em> size implies.
	 *
	 * <p>Read once, at world creation, like the three dials above it: the roster is placed before
	 * year 1's first history stage (§S3.3), so a later change is reported and ignored rather than
	 * applied to a world whose civilizations already exist.
	 */
	public static final GameRule<Integer> CIVILIZATIONS = Registry.register(
			BuiltInRegistries.GAME_RULE,
			DwarfCraft.id("civilizations"),
			new GameRule<>(
					GameRuleCategory.MISC,
					GameRuleType.INT,
					IntegerArgumentType.integer(CIVILIZATIONS_DERIVED, CivilizationCount.MAX),
					GameRuleTypeVisitor::visitInteger,
					Codec.intRange(CIVILIZATIONS_DERIVED, CivilizationCount.MAX),
					count -> count,
					CIVILIZATIONS_DERIVED,
					FeatureFlagSet.of()));

	/**
	 * Whether a scribe may copy a work during play (§2.7) — the propagation toggle, on by default.
	 *
	 * <p><b>It governs the forgery feature too, because they are the same mechanism.</b> A player's
	 * work reaches the world only by being copied, so a false account propagating as a genuine
	 * document and an honest one doing it are one code path with one switch. Turning it off leaves
	 * writing alone: a player still composes, the record is still theirs, and nothing carries it
	 * outward.
	 *
	 * <p>Read live, at every copy, unlike the three sizing dials above — this one is an answer to
	 * what a server currently allows rather than an input to how the world was built, so an operator
	 * flipping it takes effect on the next act of copying rather than on the next world.
	 */
	public static final GameRule<Boolean> PROPAGATION = Registry.register(
			BuiltInRegistries.GAME_RULE,
			DwarfCraft.id("propagation"),
			new GameRule<>(
					GameRuleCategory.MISC,
					GameRuleType.BOOL,
					BoolArgumentType.bool(),
					GameRuleTypeVisitor::visitBoolean,
					Codec.BOOL,
					allowed -> allowed ? 1 : 0,
					true,
					FeatureFlagSet.of()));

	private ModRegistries() {
	}

	/** Whether this server lets scribes carry works outward (§2.7). The one read of the toggle. */
	public static boolean propagates(GameRules rules) {
		return rules.get(PROPAGATION);
	}

	/**
	 * The sizing this world is being created with, as the three dials currently read.
	 *
	 * <p>One place assembles it so that no caller has to remember that pre-history is a third dial
	 * living in a rule of its own. Clamps rather than refuses, and hands back what it clamped
	 * ({@link WorldSizing.Result}) — a hand-edited rule is not worth refusing to open a world over,
	 * but it is worth saying out loud.
	 */
	public static WorldSizing.Result sizingFrom(GameRules rules) {
		int civilizations = rules.get(CIVILIZATIONS);

		return WorldSizing.of(
				WorldSize.fromRuleValue(rules.get(WORLD_SIZE)),
				CivDensity.fromRuleValue(rules.get(CIV_DENSITY)),
				rules.get(PRE_HISTORY_YEARS),
				civilizations == CIVILIZATIONS_DERIVED
						? OptionalInt.empty()
						: OptionalInt.of(civilizations));
	}

	/** The rule value a sizing's civilization dial travels as — the inverse of the read above. */
	public static int civilizationsRuleValue(WorldSizing sizing) {
		return sizing.civilizations().orElse(CIVILIZATIONS_DERIVED);
	}

	/** An enum dial carried as an int rule: {@code 0..count-1}, defaulting to {@code defaultValue}. */
	private static GameRule<Integer> ordinalRule(int count, int defaultValue) {
		return new GameRule<>(
				GameRuleCategory.MISC,
				GameRuleType.INT,
				IntegerArgumentType.integer(0, count - 1),
				GameRuleTypeVisitor::visitInteger,
				Codec.intRange(0, count - 1),
				ordinal -> ordinal,
				defaultValue,
				FeatureFlagSet.of());
	}

	public static void init() {
	}
}
