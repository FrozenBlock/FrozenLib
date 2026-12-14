package net.frozenblock.lib.embedding.impl.data;

import lombok.experimental.UtilityClass;
import net.frozenblock.lib.embedding.api.family.EmbedFamily;
import net.frozenblock.lib.embedding.api.reference.EmbedFamilyIds;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.worldgen.BootstrapContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.material.Fluid;
import org.jetbrains.annotations.ApiStatus;

@ApiStatus.Internal
@UtilityClass
public final class FrozenLibEmbedFamilies {

	public static void bootstrap(BootstrapContext<EmbedFamily> context) {
		final HolderGetter<Block> blocks = context.lookup(Registries.BLOCK);
		final HolderGetter<Fluid> fluids = context.lookup(Registries.FLUID);

		context.register(
			EmbedFamilyIds.WATER,
			EmbedFamily.emptyFluid()
				.in()
		)
	}
}
