package net.frozenblock.lib.embedding.impl.family;

import com.mojang.serialization.MapCodec;
import lombok.experimental.UtilityClass;
import net.frozenblock.lib.FrozenLibConstants;
import net.frozenblock.lib.embedding.api.family.BlockEmbedFamily;
import net.frozenblock.lib.embedding.api.family.EmbedFamily;
import net.frozenblock.lib.embedding.api.family.FluidEmbedFamily;
import net.frozenblock.lib.platform.api.registry.DeferredRegister;
import net.frozenblock.lib.registry.FrozenLibRegistries;
import org.jetbrains.annotations.ApiStatus;

@ApiStatus.Internal
@UtilityClass
public final class EmbedFamilyTypes {

	static {
		final DeferredRegister<MapCodec<? extends EmbedFamily>> register = DeferredRegister.create(
			FrozenLibRegistries.EMBED_FAMILY_TYPE,
			FrozenLibConstants.MOD_ID
		);

		register.register("block", () -> BlockEmbedFamily.MAP_CODEC);
		register.register("fluid", () -> FluidEmbedFamily.MAP_CODEC);
	}

	public static void init() {}
}
