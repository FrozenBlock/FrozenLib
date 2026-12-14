package net.frozenblock.lib.embedding.api.entry;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.frozenblock.lib.embedding.api.family.EmbedFamily;
import net.frozenblock.lib.registry.FrozenLibRegistries;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.Registries;
import net.minecraft.core.registries.codec.RegistryCodecs;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

public record FamilyEmbedEntry(HolderSet<EmbedFamily> embedFamilies) implements EmbedEntry {
	public static MapCodec<FamilyEmbedEntry> MAP_CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
		RegistryCodecs.holderSet(FrozenLibRegistries.EMBED_FAMILY).fieldOf("embed_families").forGetter(FamilyEmbedEntry::embedFamilies)
	).apply(instance, FamilyEmbedEntry::new));

	@Override
	public MapCodec<FamilyEmbedEntry> codec() {
		return MAP_CODEC;
	}

	@Override
	// TODO: I don't get how this is meant to work?
	public boolean matches(BlockState state) {
		for (Holder<EmbedFamily> embedFamily : this.embedFamilies) {
			if (embedFamily.value().)
		}
		return this.embedFamilies.stream().anyMatch();
	}
}
