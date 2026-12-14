package net.frozenblock.lib.embedding.api.family;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import net.frozenblock.lib.registry.FrozenLibBuiltInRegistries;
import net.frozenblock.lib.registry.FrozenLibRegistries;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.codec.RegistryCodecs;
import java.util.function.Function;

public interface EmbedFamily {
	Codec<EmbedFamily> DIRECT_CODEC = FrozenLibBuiltInRegistries.EMBED_FAMILY_TYPE.byNameCodec().dispatch(EmbedFamily::codec, Function.identity());
	Codec<Holder<EmbedFamily>> HOLDER_CODEC = RegistryCodecs.holder(FrozenLibRegistries.EMBED_FAMILY);

	static BlockEmbedFamily emptyBlock() {
		return BlockEmbedFamily.EMPTY;
	}

	static FluidEmbedFamily emptyFluid() {
		return FluidEmbedFamily.EMPTY;
	}

	MapCodec<? extends EmbedFamily> codec();

	boolean replace();
}
