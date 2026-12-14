package net.frozenblock.lib.embedding.api.entry;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.Registries;
import net.minecraft.core.registries.codec.RegistryCodecs;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

public record BlockEmbedEntry(HolderSet<Block> blocks) implements EmbedEntry {
	public static MapCodec<BlockEmbedEntry> MAP_CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
		RegistryCodecs.holderSet(Registries.BLOCK).fieldOf("blocks").forGetter(BlockEmbedEntry::blocks)
	).apply(instance, BlockEmbedEntry::new));

	@Override
	public MapCodec<BlockEmbedEntry> codec() {
		return MAP_CODEC;
	}

	@Override
	public boolean matches(BlockState state) {
		return state.is(this.blocks);
	}
}
