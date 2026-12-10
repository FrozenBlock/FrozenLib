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

package net.frozenblock.lib.block.client.impl.shape;

import java.util.List;
import lombok.experimental.UtilityClass;
import net.frozenblock.lib.FrozenLibConstants;
import net.frozenblock.lib.block.impl.shape.BlockShapeData;
import net.frozenblock.lib.block.impl.shape.BlockShapeLoader;
import net.frozenblock.lib.block.impl.shape.BlockShapes;
import net.frozenblock.lib.event.api.events.CommonLifecycleEvents;
import net.frozenblock.lib.platform.api.resource.FrozenLibResourceLoader;
import net.mehvahdjukaar.candlelight.api.ClientOnly;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.FileToIdConverter;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import org.jetbrains.annotations.ApiStatus;

@ClientOnly
@ApiStatus.Internal
@UtilityClass
public final class BlockOutlineLoader {
	public static final FileToIdConverter BLOCK_OUTLINE_LISTER = FileToIdConverter.json(FrozenLibConstants.MOD_ID + "/block_outline");
	private static volatile List<BlockShapeData.RawFile> files = List.of();

	public static void init() {
		FrozenLibResourceLoader.get(PackType.CLIENT_RESOURCES).registerReloadListener(FrozenLibConstants.id("block_outline"), new Listener());
		CommonLifecycleEvents.TAGS_LOADED.register((access, client) -> rebuild());
	}

	private static void rebuild() {
		final List<String> problems = BlockShapes.rebuildOutlines(files);
		BlockShapes.log("Block outline", BlockShapes.outlineFiles(), problems);
	}

	private static final class Listener extends SimplePreparableReloadListener<List<BlockShapeData.RawFile>> {
		@Override
		protected List<BlockShapeData.RawFile> prepare(ResourceManager manager, ProfilerFiller profiler) {
			return BlockShapeLoader.read(manager, BLOCK_OUTLINE_LISTER);
		}

		@Override
		protected void apply(List<BlockShapeData.RawFile> read, ResourceManager manager, ProfilerFiller profiler) {
			files = read;
			if (Minecraft.getInstance().level != null) rebuild();
		}
	}
}
