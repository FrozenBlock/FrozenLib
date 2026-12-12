package net.frozenblock.lib.block.impl.shape.load;

import java.util.Map;
import net.frozenblock.lib.block.api.attachment.BlockAttachmentKey;
import net.frozenblock.lib.block.impl.shape.ShapeGetter;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

public record BlockShapeData(
	@Nullable Map<BlockState, ShapeGetter> selectionShapes,
	@Nullable Map<BlockState, ShapeGetter> collisionShapes,
	@Nullable Map<BlockState, ShapeGetter> bodyShapes,
	@Nullable Map<BlockState, ShapeGetter> surfaceShapes
) {
	public static final BlockAttachmentKey<BlockShapeData> ATTACHMENT_KEY = BlockAttachmentKey.create(() -> "FrozenLib BlockShapeData");
}
