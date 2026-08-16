package com.dwarfcraft.sim.gene;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwarfcraft.sim.figure.Figure;
import com.dwarfcraft.sim.figure.FigureDraft;
import com.dwarfcraft.sim.figure.FigureLedger;
import com.dwarfcraft.sim.figure.FigureLedgerData;
import com.dwarfcraft.sim.figure.FigureView;
import com.dwarfcraft.sim.figure.TombstoneLedgerData;
import com.dwarfcraft.sim.harness.PooledRegionStorage;
import com.dwarfcraft.sim.id.FigureId;
import com.dwarfcraft.sim.id.RegionId;
import com.dwarfcraft.sim.id.SiteId;
import com.dwarfcraft.sim.name.Name;
import com.dwarfcraft.sim.population.PopulationPoolData;
import com.dwarfcraft.sim.profession.ProfessionMint;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.core.UUIDUtil;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.Identifier;

import org.junit.jupiter.api.Test;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Genes are mixed once, at the birth, and stored on the person (§D3).
 *
 * <p>This is the test of the thing that changed. {@link GenesTest} covers the mixer — what a blend
 * of two parents is, what a founder rolls — and none of that moved. What moved is where the answer
 * lives: it used to be re-derived on demand from a walk up the line, and it is now written down.
 * The four claims below are what that has to buy to be worth a save version.
 *
 * <p><b>Nothing here resolves a parent.</b> That is not an omission in the fixtures — it is the
 * property. A child is mixed from two genomes the caller is already holding, and after that the
 * child's face is a field on their own record, so the ancestors can be tombstoned, dropped by the
 * notability cut or sitting in an unloaded region and none of it reaches the answer.
 */
class GeneStorageTest {
	private static final Logger LOG = LoggerFactory.getLogger("dwarfcraft-genes");

	private static final RegionId REGION = RegionId.of(0x5EEDL, 0, 0);
	private static final SiteId ORIGIN = SiteId.of(REGION, 0);
	private static final Identifier DWARF = id("dwarf");
	private static final Identifier MASON = Identifier.withDefaultNamespace("mason");
	private static final Name NAME = new Name(id("dwarvish"), id("person"),
			List.of(new Name.Part(id("iron"), id("noun"))));

	/**
	 * A people that declares traits, which no shipped race does (§D1). Four of them, because the
	 * byte cost below is per trait and a table of one would not show the slope.
	 */
	private static final Traits STONEBEARDS = Traits.of(Map.of(
			id("beard_length"), new Trait(0, 255),
			id("beard_colour"), new Trait(0, 63),
			id("skin_tone"), new Trait(40, 120),
			id("eye_colour"), new Trait(0, 15, Mixing.ALLELE)));

	/** How many figures the byte measurement is taken over. Big enough for gzip to settle. */
	private static final int POPULATION = 2000;

	@Test
	void genesRoundTripThroughASave() {
		FigureId id = FigureId.of(REGION, 1);
		Genome rolled = Genes.roll(id, STONEBEARDS);
		assertEquals(STONEBEARDS.size(), rolled.size(), "a founder rolls every trait their people has");

		FigureLedgerData data = new FigureLedgerData();
		mintInto(data, draft(id, rolled));

		FigureLedgerData reloaded = reload(data);
		Figure loaded = reloaded.entries().getFirst();

		assertEquals(rolled, loaded.genes());

		for (Identifier trait : STONEBEARDS.ids()) {
			Gene gene = loaded.genes().get(trait).orElseThrow();
			assertTrue(gene.within(STONEBEARDS.get(trait).orElseThrow()),
					trait + " came back outside the band its people declares");
		}
	}

	/**
	 * The point of storing them. A child is mixed from what its parents were holding at the birth,
	 * and neither parent is ever committed — six in seven are not (§S7.4) — so a derivation would
	 * have found nothing to walk and rolled the child a face out of its own id instead.
	 */
	@Test
	void aChildKeepsItsParentsFaceAfterTheParentsAreDropped() {
		FigureId motherId = FigureId.of(REGION, 1);
		FigureId fatherId = FigureId.of(REGION, 2);
		FigureId childId = FigureId.of(REGION, 3);

		Genome mother = Genes.roll(motherId, STONEBEARDS);
		Genome father = Genes.roll(fatherId, STONEBEARDS);
		Genome child = Genes.mix(childId, STONEBEARDS, mother, father);

		FigureLedgerData data = new FigureLedgerData();
		mintInto(data, draft(childId, child));

		FigureLedger ledger = new FigureLedger(data, new TombstoneLedgerData(),
				new PooledRegionStorage(pools()));

		assertTrue(ledger.resolve(motherId).isEmpty(), "the fixture drops both parents on purpose");
		assertTrue(ledger.resolve(fatherId).isEmpty());

		FigureView loaded = reloadThrough(data).resolve(childId).orElseThrow();
		assertEquals(child, ((Figure) loaded).genes());

		// And the mixing was real: a blended child sits between its parents on every blending trait,
		// which is the fact a re-roll from the child's own id would have destroyed.
		for (Identifier trait : STONEBEARDS.ids()) {
			if (STONEBEARDS.get(trait).orElseThrow().mixing() != Mixing.BLEND) {
				continue;
			}

			int low = Math.min(mother.get(trait).orElseThrow().expressed(),
					father.get(trait).orElseThrow().expressed());
			int high = Math.max(mother.get(trait).orElseThrow().expressed(),
					father.get(trait).orElseThrow().expressed());
			int expressed = child.get(trait).orElseThrow().expressed();

			assertTrue(expressed >= low && expressed <= high,
					trait + " blended to " + expressed + ", outside its parents' " + low + ".." + high);
		}
	}

	/**
	 * A trait a parent has no gene for — a parent of another people, or one born before a pack
	 * declared it — is not a birth to refuse. The child rolls it, and from then on their own line
	 * inherits it normally.
	 */
	@Test
	void aTraitNeitherParentCarriesRollsForTheChild() {
		FigureId childId = FigureId.of(REGION, 3);
		Traits older = Traits.of(Map.of(id("beard_length"), new Trait(0, 255)));

		Genome mother = Genes.roll(FigureId.of(REGION, 1), older);
		Genome father = Genes.roll(FigureId.of(REGION, 2), older);
		Genome child = Genes.mix(childId, STONEBEARDS, mother, father);

		assertEquals(STONEBEARDS.size(), child.size(), "the child's table is their own people's");
		assertEquals(Genes.derive(childId, id("skin_tone"), STONEBEARDS.get(id("skin_tone")).orElseThrow()),
				child.get(id("skin_tone")).orElseThrow(),
				"a trait no parent had is the parentless roll, not an absence");

		// The one trait both parents did carry is still mixed from them.
		Genome fromParents = Genes.mix(childId, older, mother, father);
		assertEquals(fromParents.get(id("beard_length")), child.get(id("beard_length")));
	}

	/**
	 * Where exactly one parent has the trait, that parent supplies both sides. A single line's value
	 * is a worse answer than two, and a better one than a number out of nowhere.
	 */
	@Test
	void oneParentCarryingATraitIsEnoughToInheritIt() {
		FigureId childId = FigureId.of(REGION, 3);
		Traits one = Traits.of(Map.of(id("beard_length"), new Trait(0, 255)));

		Genome mother = Genes.roll(FigureId.of(REGION, 1), one);
		Genome child = Genes.mix(childId, one, mother, Genome.EMPTY);

		assertEquals(mother.get(id("beard_length")).orElseThrow().expressed(),
				child.get(id("beard_length")).orElseThrow().expressed(),
				"blending a value with itself gives that value");
	}

	/**
	 * Eviction, which for a figure is the ledger being written out and read back with nothing else
	 * of the world alive. The record is always resident (§S6.2), so the same bytes come back and the
	 * genes are the same object's worth of values — asked twice, and the second answer is not a
	 * second roll.
	 */
	@Test
	void genesSurviveEvictionUnchanged() {
		FigureId id = FigureId.of(REGION, 1);
		Genome rolled = Genes.roll(id, STONEBEARDS);

		FigureLedgerData data = new FigureLedgerData();
		mintInto(data, draft(id, rolled));

		FigureLedgerData once = reload(data);
		FigureLedgerData twice = reload(once);

		assertEquals(rolled, once.entries().getFirst().genes());
		assertEquals(rolled, twice.entries().getFirst().genes());
		assertEquals(encoded(once), encoded(twice), "an unchanged genome must re-encode identically");
	}

	/**
	 * A v3 world loads, and nobody in it acquires a face on the way in. Rolling one here would be the
	 * derivation §D3 removed, and it would be inconsistent besides: their descendants' genes are
	 * already on disk, mixed from parents whose values this would now invent differently.
	 */
	@Test
	void aVersionThreeFigureLoadsWithNoGenes() {
		CompoundTag entry = new CompoundTag();
		entry.putIntArray("id", UUIDUtil.uuidToIntArray(FigureId.of(REGION, 1).uuid()));
		entry.put("name", Name.CODEC.encodeStart(NbtOps.INSTANCE, NAME).getOrThrow());
		entry.putString("race", DWARF.toString());
		entry.putInt("birthYear", 1102);
		entry.putString("profession", MASON.toString());

		ListTag figures = new ListTag();
		figures.add(entry);

		CompoundTag ledger = new CompoundTag();
		ledger.putInt("dataVersion", 3);
		ledger.put("figures", figures);

		FigureLedgerData loaded = FigureLedgerData.CODEC.parse(NbtOps.INSTANCE, ledger).getOrThrow();
		Figure figure = loaded.entries().getFirst();

		assertTrue(figure.genes().isEmpty(), "nobody wrote genes down in v3, so the record says none");
		assertEquals(1102, figure.birthYear());

		// Loading v3 does not keep writing v3 (§S6.5): the next save is stamped current.
		CompoundTag rewritten = (CompoundTag) FigureLedgerData.CODEC
				.encodeStart(NbtOps.INSTANCE, loaded).getOrThrow();
		assertEquals(FigureLedgerData.DATA_VERSION, rewritten.getIntOr("dataVersion", 0));
	}

	/**
	 * What the field costs, which is the number worth having before any palette lands.
	 *
	 * <p>The floor is zero: every shipped race declares no traits, so every figure carries an empty
	 * genome, the codec writes no field at all and a v4 ledger is byte-identical to the v3 one it
	 * replaced. The slope is what a pack pays per trait per figure, measured rather than argued —
	 * a trait id is a string and gzip is very good at two thousand copies of the same string, which
	 * is exactly why this is measured on a populated ledger and not on one record.
	 */
	@Test
	void theEmptyGenomeCostsNothingAndTheSlopeIsMeasured() {
		int bare = compressedBytes(populate(Genome.EMPTY));
		int full = compressedBytes(populate(null));

		FigureLedgerData empty = new FigureLedgerData();
		int overhead = compressedBytes(empty);

		double perFigureBare = (bare - overhead) / (double) POPULATION;
		double perFigureFull = (full - overhead) / (double) POPULATION;
		double perTrait = (perFigureFull - perFigureBare) / STONEBEARDS.size();

		LOG.info("figure ledger, {} figures, gzipped:", POPULATION);
		LOG.info("  no traits declared: {} B total, {} B/figure", bare, round(perFigureBare));
		LOG.info("  {} traits declared: {} B total, {} B/figure", STONEBEARDS.size(), full,
				round(perFigureFull));
		LOG.info("  genes cost {} B/figure, {} B/trait/figure",
				round(perFigureFull - perFigureBare), round(perTrait));

		assertEquals(rawBytes(populateWithoutGenesField()), rawBytes(populate(Genome.EMPTY)),
				"an empty genome must write no field, so a world with no traits pays nothing");
		assertTrue(perTrait > 0, "a stored gene costs something; a zero here means it was not written");

		// A gene is two unsigned bytes and a key. Uncompressed that is tens of bytes of NBT per
		// trait; the assertion is on the compressed figure because that is what a save costs, and
		// the bound is loose on purpose — it is a regression guard, not a prediction.
		assertTrue(perTrait < 8, "a stored gene is costing " + round(perTrait)
				+ " B/figure compressed, which is more than a keyed pair of bytes should");
	}

	/** A ledger of {@link #POPULATION} figures, all carrying {@code genes} — or rolled, if null. */
	private static FigureLedgerData populate(Genome genes) {
		FigureLedgerData data = new FigureLedgerData();
		PopulationPoolData pools = pools();
		FigureLedger ledger = new FigureLedger(data, new TombstoneLedgerData(),
				new PooledRegionStorage(pools));
		ProfessionMint mint = new ProfessionMint(ledger);

		for (int ordinal = 0; ordinal < POPULATION; ordinal++) {
			FigureId id = FigureId.of(REGION, ordinal);
			mint.professionTaken(ORIGIN, draft(id, genes == null ? Genes.roll(id, STONEBEARDS) : genes));
		}

		return data;
	}

	/**
	 * The same ledger as {@code populate(Genome.EMPTY)} with the genes field stripped from every
	 * entry — that is, exactly what v3 wrote. Comparing the two is what makes "the floor is zero" a
	 * measurement rather than a claim about the codec.
	 */
	private static CompoundTag populateWithoutGenesField() {
		CompoundTag encoded = encoded(populate(Genome.EMPTY));

		for (Tag entry : encoded.getList("figures").orElseThrow()) {
			((CompoundTag) entry).remove("genes");
		}

		return encoded;
	}

	private static void mintInto(FigureLedgerData data, FigureDraft draft) {
		new ProfessionMint(new FigureLedger(data, new TombstoneLedgerData(),
				new PooledRegionStorage(pools()))).professionTaken(ORIGIN, draft);
	}

	private static PopulationPoolData pools() {
		PopulationPoolData pools = new PopulationPoolData();
		pools.establish(ORIGIN, POPULATION);
		pools.credit(ORIGIN, DWARF, POPULATION);
		return pools;
	}

	private static FigureDraft draft(FigureId id, Genome genes) {
		return FigureDraft.living(id, NAME, DWARF, 1102, MASON, Optional.of(ORIGIN),
				genes);
	}

	private static FigureLedgerData reload(FigureLedgerData data) {
		return FigureLedgerData.CODEC.parse(NbtOps.INSTANCE, encoded(data)).getOrThrow();
	}

	private static FigureLedger reloadThrough(FigureLedgerData data) {
		return new FigureLedger(reload(data), new TombstoneLedgerData(),
				new PooledRegionStorage(pools()));
	}

	private static CompoundTag encoded(FigureLedgerData data) {
		return (CompoundTag) FigureLedgerData.CODEC.encodeStart(NbtOps.INSTANCE, data).getOrThrow();
	}

	private static int compressedBytes(FigureLedgerData data) {
		return compressedBytes(encoded(data));
	}

	/** Gzipped, because that is how {@code SavedDataStorage} writes a file. */
	private static int compressedBytes(CompoundTag tag) {
		try {
			ByteArrayOutputStream out = new ByteArrayOutputStream();
			NbtIo.writeCompressed(tag, out);
			return out.size();
		} catch (IOException e) {
			throw new UncheckedIOException("could not size the figure ledger", e);
		}
	}

	private static int rawBytes(FigureLedgerData data) {
		return rawBytes(encoded(data));
	}

	private static int rawBytes(CompoundTag tag) {
		try {
			ByteArrayOutputStream raw = new ByteArrayOutputStream();

			try (DataOutputStream out = new DataOutputStream(raw)) {
				NbtIo.write(tag, out);
			}

			return raw.size();
		} catch (IOException e) {
			throw new UncheckedIOException("could not size the figure ledger", e);
		}
	}

	private static String round(double value) {
		return String.format("%.2f", value);
	}

	private static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath("dwarfcraft", path);
	}
}
