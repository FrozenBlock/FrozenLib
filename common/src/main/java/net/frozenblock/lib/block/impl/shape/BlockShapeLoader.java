/*
 * Copyright (C) 2026 FrozenBlock
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

package net.frozenblock.lib.block.impl.shape;

import java.io.IOException;
import java.io.Reader;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import lombok.experimental.UtilityClass;
import net.frozenblock.lib.FrozenLibConstants;
import net.frozenblock.lib.block.api.attachment.BlockAttachmentEvents;
import net.frozenblock.lib.block.api.attachment.BlockAttachmentKey;
import net.frozenblock.lib.block.api.shape.BlockShapeOverride;
import net.frozenblock.lib.registry.FrozenLibRegistries;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.FileToIdConverter;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;
import org.jetbrains.annotations.ApiStatus;

@ApiStatus.Internal
@UtilityClass
public final class BlockShapeLoader {
	private static final BlockAttachmentKey<BlockShapeOverride> BLOCK_SHAPE_OVERRIDE_KEY = BlockAttachmentKey.create(() -> "FrozenLib Block Shape Override (Data)");

	public static void init() {
		BlockAttachmentEvents.REGISTER.register((registries -> {
			final Optional<Registry<BlockShapeOverride>> shapeOverrides = registries.lookup(FrozenLibRegistries.BLOCK_SHAPE_OVERRIDE);
			if (shapeOverrides.isEmpty()) return;

			final List<BlockShapeOverride> allOverrides = shapeOverrides.get().stream().toList();
			for (Block block : BuiltInRegistries.BLOCK) {
				final List<BlockShapeOverride> applicableOverrides = allOverrides.stream()
					.filter(override -> override.blocks()
						.entries()
						.stream()
						.anyMatch(entry -> {
							final Identifier id = entry.id();
							if (entry.tag()) {
								return BuiltInRegistries.BLOCK.get(TagKey.create(Registries.BLOCK, id))
									.map(holderSet -> holderSet.contains(block.builtInRegistryHolder()))
									.orElse(false);
							}
							return block.builtInRegistryHolder().is(id);
						}))
					.toList();

				// TODO: i don't know what shapegetters are to be clear. BUT, would you mind implementing a way to merge all applicable overrides here?
				// Might be similar to whatever you did in BlockShapes, but I won't pretend I can comprehend it.
			}
		}));

		BlockAttachmentEvents.ON_REMOVE.register(((block, key, value) -> {
			if (key == BLOCK_SHAPE_OVERRIDE_KEY) {

			}
		}));
	}

	/**
	 * @return the top pack's file for each id, ordered by pack and then id
	 */
	public static List<BlockShapeData.Raw> read(ResourceManager manager, FileToIdConverter files) {
		final Map<String, Integer> packOrder = new HashMap<>();
		final List<PackResources> packs = manager.listPacks().toList();
		for (int i = 0; i < packs.size(); i++) packOrder.put(packs.get(i).packId(), i);

		final List<BlockShapeData.Raw> found = new ArrayList<>();
		for (Map.Entry<Identifier, Resource> file : files.listMatchingResources(manager).entrySet()) {
			final Identifier id = files.fileToId(file.getKey());
			final Resource resource = file.getValue();
			try (Reader reader = resource.openAsReader()) {
				final StringBuilder text = new StringBuilder();
				final char[] buffer = new char[4096];
				for (int read; (read = reader.read(buffer)) >= 0; ) text.append(buffer, 0, read);
				found.add(new BlockShapeData.Raw(id, resource.sourcePackId(), text.toString()));
			} catch (IOException exception) {
				FrozenLibConstants.LOGGER.error("Could not read {} from {}", id, resource.sourcePackId(), exception);
			}
		}

		found.sort(Comparator.<BlockShapeData.Raw>comparingInt(file -> packOrder.getOrDefault(file.pack(), -1)).thenComparing(BlockShapeData.Raw::id));
		return List.copyOf(found);
	}
}
