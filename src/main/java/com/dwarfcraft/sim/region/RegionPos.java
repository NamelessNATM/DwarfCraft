package com.dwarfcraft.sim.region;

import com.dwarfcraft.sim.id.RegionId;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;

/**
 * A region's place in the world grid, and the one conversion between block/chunk coordinates and
 * region coordinates.
 *
 * <p>The mapping is one-directional at the id end: {@link #id(long)} hashes, so a {@link RegionId}
 * cannot be turned back into coordinates. Anything that needs the position later carries this
 * record; anything that needs identity carries the id.
 *
 * <p>{@link #SIZE_CHUNKS} is the only place the region size exists (§S4.6), so no call site may
 * hardcode 512 or 32. Storage does not constrain it: a region's persisted bytes are all content,
 * content scales with world area rather than with region count, and the only per-region fixed cost
 * is a 3-byte write-back entry ({@code RegionByteCostTest}). Changing it changes which region every
 * block belongs to, which re-rolls every unpinned region seed and re-derives every id in existing
 * saves: a save-breaking migration, not a tuning knob to twiddle.
 */
public record RegionPos(int x, int z) {
	/** Region coordinates, not chunk or block coordinates. Written as such wherever it is stored. */
	public static final Codec<RegionPos> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			Codec.INT.fieldOf("x").forGetter(RegionPos::x),
			Codec.INT.fieldOf("z").forGetter(RegionPos::z))
			.apply(instance, RegionPos::new));

	/** Region edge in chunks (§S4). */
	public static final int SIZE_CHUNKS = 32;

	/** Region edge in blocks. */
	public static final int SIZE_BLOCKS = SIZE_CHUNKS * 16;

	private static final int BLOCK_SHIFT = Integer.numberOfTrailingZeros(SIZE_BLOCKS);

	private static final int CHUNK_SHIFT = Integer.numberOfTrailingZeros(SIZE_CHUNKS);

	static {
		// Conversion is a shift, which quietly produces wrong regions for a non-power-of-two size
		// rather than failing. Catch a bad recalibration here instead of in a save.
		if (Integer.bitCount(SIZE_CHUNKS) != 1) {
			throw new IllegalStateException("region size must be a power of two chunks, got " + SIZE_CHUNKS);
		}
	}

	/** The region containing {@code pos}. Y is irrelevant: regions are columns. */
	public static RegionPos of(BlockPos pos) {
		return ofBlock(pos.getX(), pos.getZ());
	}

	/** The region containing the block column {@code (blockX, blockZ)}. */
	public static RegionPos ofBlock(int blockX, int blockZ) {
		return new RegionPos(blockX >> BLOCK_SHIFT, blockZ >> BLOCK_SHIFT);
	}

	/** The region containing {@code chunk}. */
	public static RegionPos of(ChunkPos chunk) {
		return ofChunk(chunk.x(), chunk.z());
	}

	/** The region containing the chunk {@code (chunkX, chunkZ)}. */
	public static RegionPos ofChunk(int chunkX, int chunkZ) {
		return new RegionPos(chunkX >> CHUNK_SHIFT, chunkZ >> CHUNK_SHIFT);
	}

	/** This region's id in the world with {@code worldSeed}. Not invertible. */
	public RegionId id(long worldSeed) {
		return RegionId.of(worldSeed, x, z);
	}

	/** Lowest block x inside this region, inclusive. */
	public int minBlockX() {
		return x << BLOCK_SHIFT;
	}

	/** Lowest block z inside this region, inclusive. */
	public int minBlockZ() {
		return z << BLOCK_SHIFT;
	}

	/** Highest block x inside this region, inclusive. */
	public int maxBlockX() {
		return minBlockX() + SIZE_BLOCKS - 1;
	}

	/** Highest block z inside this region, inclusive. */
	public int maxBlockZ() {
		return minBlockZ() + SIZE_BLOCKS - 1;
	}

	/** Lowest chunk x inside this region, inclusive. */
	public int minChunkX() {
		return x << CHUNK_SHIFT;
	}

	/** Lowest chunk z inside this region, inclusive. */
	public int minChunkZ() {
		return z << CHUNK_SHIFT;
	}

	/** Highest chunk x inside this region, inclusive. */
	public int maxChunkX() {
		return minChunkX() + SIZE_CHUNKS - 1;
	}

	/** Highest chunk z inside this region, inclusive. */
	public int maxChunkZ() {
		return minChunkZ() + SIZE_CHUNKS - 1;
	}

	/** Block x of the region centre, biased to the lower of the two middle columns. */
	public int centerBlockX() {
		return minBlockX() + SIZE_BLOCKS / 2;
	}

	/** Block z of the region centre, biased to the lower of the two middle columns. */
	public int centerBlockZ() {
		return minBlockZ() + SIZE_BLOCKS / 2;
	}

	public boolean contains(BlockPos pos) {
		return containsBlock(pos.getX(), pos.getZ());
	}

	public boolean containsBlock(int blockX, int blockZ) {
		return blockX >> BLOCK_SHIFT == x && blockZ >> BLOCK_SHIFT == z;
	}

	public boolean contains(ChunkPos chunk) {
		return containsChunk(chunk.x(), chunk.z());
	}

	public boolean containsChunk(int chunkX, int chunkZ) {
		return chunkX >> CHUNK_SHIFT == x && chunkZ >> CHUNK_SHIFT == z;
	}

	/** The region {@code dx} regions east and {@code dz} regions south of this one. */
	public RegionPos offset(int dx, int dz) {
		return new RegionPos(x + dx, z + dz);
	}

	/** Chebyshev distance in regions — how many region steps apart two regions are. */
	public int distanceTo(RegionPos other) {
		return Math.max(Math.abs(x - other.x), Math.abs(z - other.z));
	}

	/** Stable form used by logs and by {@link com.dwarfcraft.sim.random.RandomScope} tags. */
	@Override
	public String toString() {
		return "region:" + x + "," + z;
	}
}
