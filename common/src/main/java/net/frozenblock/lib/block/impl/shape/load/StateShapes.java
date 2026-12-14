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

package net.frozenblock.lib.block.impl.shape.load;

import java.util.Map;
import net.frozenblock.lib.block.api.attachment.BlockAttachmentKey;
import net.frozenblock.lib.block.impl.shape.ShapeGetter;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

public record StateShapes(
	@Nullable ShapeGetter baseShape,
	@Nullable ShapeGetter collisionShape,
	@Nullable ShapeGetter bodyShape,
	@Nullable ShapeGetter surfaceShape,
	@Nullable Direction[] connections,
	int reachMask
) {
	public static final BlockAttachmentKey<Map<BlockState, StateShapes>> ATTACHMENT_KEY = BlockAttachmentKey.create(() -> "StateShapesByState (FrozenLib)");
}

