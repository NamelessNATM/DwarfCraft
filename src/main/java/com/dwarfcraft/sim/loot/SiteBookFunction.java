package com.dwarfcraft.sim.loot;

import com.dwarfcraft.registry.ModRegistries;
import com.dwarfcraft.sim.artifact.ArtifactLedgerStorage;
import com.dwarfcraft.sim.id.SiteId;
import com.dwarfcraft.sim.work.Books;
import com.dwarfcraft.sim.work.Books;
import com.dwarfcraft.sim.work.ContentLedgerStorage;
import com.dwarfcraft.sim.work.CopyLedgerStorage;
import com.dwarfcraft.sim.work.WorkCarrier;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.functions.LootItemConditionalFunction;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;

import java.util.List;
import java.util.Optional;

/**
 * Turns a rolled book into a book from the place the container is standing in (§2.4, §S9.4).
 *
 * <p><b>This is the whole of how ordinary copies reach the world.</b> §2.4 gives them no ledger and
 * no placement record: a ruin's chest points at a vanilla loot table, vanilla rolls that table the
 * first time somebody opens it, and this function is what makes the book that comes out be one of
 * <em>that site's</em> books rather than a blank prop. Everything it reads is global and already
 * resident, so an unopened chest holds a table id and a seed and nothing else — the region stays
 * clean, and dropping and re-deriving it hands the same chest the same table, the same seed and
 * therefore the same book (§S6.3).
 *
 * <p><b>Lazy is the point.</b> Realisation writes no items. The work of choosing a book happens at
 * the moment a player opens the chest, on the server thread, from the seed vanilla already stored —
 * which is why a hundred unopened ruins cost a hundred table references rather than a hundred
 * libraries.
 *
 * <h2>The site is a parameter, and its absence is silence</h2>
 *
 * <p>Which place a container belongs to arrives as {@link ModRegistries#LOOT_SITE}, supplied by
 * whatever rolled the table. A context without one produces no book rather than a blank one: a
 * chest that cannot say which ruin it is in has no history to hold, and inventing a book from the
 * world's literature at large would put a monastery's library in a place that never had one. Same
 * refusal for a site that holds nothing — §S1's distinct silence rather than a guess.
 *
 * <p>Read as an optional parameter and not declared as a referenced one, deliberately. Vanilla's
 * chest parameter set is fixed and its container-open path supplies only an origin, so declaring it
 * would make every table carrying this function fail validation at load — and the honest reading is
 * that this function <em>can</em> run without a site and produces nothing when it does.
 */
public class SiteBookFunction extends LootItemConditionalFunction {
	public static final MapCodec<SiteBookFunction> CODEC = RecordCodecBuilder.mapCodec(
			instance -> commonFields(instance).apply(instance, SiteBookFunction::new));

	private SiteBookFunction(List<LootItemCondition> predicates) {
		super(predicates);
	}

	/** For datagen: {@code .apply(SiteBookFunction.siteBook())} on the entry that rolls a book. */
	public static LootItemConditionalFunction.Builder<?> siteBook() {
		return simpleBuilder(SiteBookFunction::new);
	}

	@Override
	public MapCodec<? extends LootItemConditionalFunction> codec() {
		return CODEC;
	}

	/**
	 * The rolled stack, replaced by the site's book — or nothing at all.
	 *
	 * <p>The incoming stack is discarded rather than decorated. What the table names is which item a
	 * book <em>is</em>; the object handed back is projected whole from the carrier, so the cover, the
	 * byline and the carrier component are one derivation rather than a patch applied over a vanilla
	 * default (§2.1).
	 */
	@Override
	protected ItemStack run(ItemStack stack, LootContext context) {
		SiteId site = context.getOptionalParameter(ModRegistries.LOOT_SITE);

		if (site == null) {
			return ItemStack.EMPTY;
		}

		MinecraftServer server = context.getLevel().getServer();

		SiteBooks books = new SiteBooks(
				ContentLedgerStorage.ledger(server),
				CopyLedgerStorage.ledger(server),
				ArtifactLedgerStorage.ledger(server),
				// How long a work runs is what it narrates to (§2.3), so a chest full of books asks
				// the same question a reader does and cannot end up holding a volume three of a
				// work that only ever ran to two.
				Books.pages(server));

		Optional<WorkCarrier> copy = books.copy(site, context.getRandom());

		if (copy.isEmpty()) {
			return ItemStack.EMPTY;
		}

		return Books.projection(server).book(copy.get()).create();
	}
}
