package net.frozenblock.lib.embedding.api.entry;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import java.util.function.Function;
import net.frozenblock.lib.registry.FrozenLibBuiltInRegistries;
import net.frozenblock.lib.registry.FrozenLibRegistries;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.Registries;
import net.minecraft.core.registries.codec.RegistryCodecs;
import net.minecraft.data.worldgen.BootstrapContext;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

public interface EmbedEntry {
	Codec<EmbedEntry> DIRECT_CODEC = FrozenLibBuiltInRegistries.EMBED_ENTRY_TYPE.byNameCodec().dispatch(EmbedEntry::codec, Function.identity());
	Codec<Holder<EmbedEntry>> HOLDER_CODEC = RegistryCodecs.holder(FrozenLibRegistries.EMBED_ENTRY, DIRECT_CODEC);
	Codec<HolderSet<EmbedEntry>> HOLDER_SET_CODEC = RegistryCodecs.holderSet(FrozenLibRegistries.EMBED_ENTRY, DIRECT_CODEC);

	static BlockEmbedEntry blockEntry(HolderSet<Block> blocks) {
		return new BlockEmbedEntry(blocks);
	}

	static BlockEmbedEntry blockEntry(Block block) {
		return new BlockEmbedEntry(HolderSet.direct(Holder.direct(block)));
	}

	static BlockEmbedEntry blockEntry(BootstrapContext<?> context, TagKey<Block> tag) {
		return new BlockEmbedEntry(context.lookup(Registries.BLOCK).getOrThrow(tag));
	}

	MapCodec<? extends EmbedEntry> codec();

	boolean matches(BlockState state);
}
