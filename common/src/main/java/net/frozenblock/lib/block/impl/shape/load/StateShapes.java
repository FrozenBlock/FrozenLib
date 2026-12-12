package net.frozenblock.lib.block.impl.shape.load;

import net.frozenblock.lib.block.api.attachment.BlockAttachmentKey;
import net.frozenblock.lib.block.impl.shape.ShapeGetter;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;
import java.util.Map;

public record StateShapes(
	@Nullable ShapeGetter baseShape,
	@Nullable ShapeGetter collisionShape,
	@Nullable ShapeGetter bodyShape,
	@Nullable ShapeGetter surfaceShape
) {
	public static final BlockAttachmentKey<Map<BlockState, StateShapes>> ATTACHMENT_KEY = BlockAttachmentKey.create(() -> "StateShapesByState (FrozenLib)");
}

