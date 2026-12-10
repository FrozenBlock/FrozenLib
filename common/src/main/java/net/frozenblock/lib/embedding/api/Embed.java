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

package net.frozenblock.lib.embedding.api;

import net.frozenblock.lib.embedding.impl.CellPartRules;
import net.frozenblock.lib.embedding.impl.EmbeddedBlocksImpl;
import net.frozenblock.lib.embedding.impl.StepSurfaces;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * A block embedded in a tile alongside the tile's host.
 */
public record Embed(BlockState state, Vec3 offset, boolean layer) {

	public Embed(BlockState state, Vec3 offset) {
		this(state, offset, CellPartRules.isStackable(state));
	}

	public Embed(BlockState state) {
		this(state, Vec3.ZERO);
	}

	public static Embed raised(BlockState state, double height) {
		return new Embed(state, new Vec3(0D, height, 0D));
	}

	public static Embed lowered(BlockState state, double depth) {
		return new Embed(state, new Vec3(0D, -depth, 0D));
	}

	public Embed withState(BlockState state) {
		return new Embed(state, this.offset, this.layer);
	}

	public Embed withOffset(Vec3 offset) {
		return new Embed(this.state, offset, this.layer);
	}

	public boolean isCentered() {
		return this.offset.x == 0D && this.offset.z == 0D;
	}

	public EmbedRole role() {
		if (!this.isCentered()) return EmbedRole.ON_SIDE;
		if (this.offset.y > 0D) return EmbedRole.ON_TOP;
		if (this.offset.y < 0D) return EmbedRole.UNDER;
		return this.layer ? EmbedRole.LAYER : EmbedRole.INSIDE;
	}

	public VoxelShape shape(BlockGetter level, BlockPos pos, CollisionContext context) {
		return this.cut(level, pos, this.state.getShape(level, pos, context).move(this.offset));
	}

	public VoxelShape collisionShape(BlockGetter level, BlockPos pos, CollisionContext context) {
		final VoxelShape shape = this.state.getShape(level, pos, context);
		final VoxelShape collision = this.layer && StepSurfaces.flush(EmbeddedBlocksImpl.rawState(level, pos), this, shape)
			? shape
			: this.state.getCollisionShape(level, pos, context);
		return this.cut(level, pos, collision.move(this.offset));
	}

	private VoxelShape cut(BlockGetter level, BlockPos pos, VoxelShape shape) {
		return StepSurfaces.cut(level, pos, this, shape);
	}
}
