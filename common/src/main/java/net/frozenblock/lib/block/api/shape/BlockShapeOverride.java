package net.frozenblock.lib.block.api.shape;

import net.frozenblock.lib.block.api.shape.definition.ShapeDefinition;
import net.minecraft.core.HolderSet;
import net.minecraft.world.level.block.Block;
import java.util.Optional;

public record BlockShapeOverride(
	HolderSet<Block> blocks,
	Optional<ShapeDefinition> shapeDefinition,
	Optional<ShapeDefinition> selectionDefinition,
	Optional<ShapeDefinition> collisionDefinition,
	Optional<ShapeDefinition> bodyDefinition,
	Optional<ShapeDefinition> surfaceDefinition,
	boolean checkRandomOffset
) {
}
