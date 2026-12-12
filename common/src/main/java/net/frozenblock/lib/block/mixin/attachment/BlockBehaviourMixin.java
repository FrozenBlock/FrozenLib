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

package net.frozenblock.lib.block.mixin.attachment;

import it.unimi.dsi.fastutil.objects.Reference2ObjectOpenHashMap;
import java.util.List;
import java.util.Map;
import net.frozenblock.lib.block.api.attachment.BlockAttachmentEvents;
import net.frozenblock.lib.block.impl.attachment.BlockAttachmentHolder;
import net.frozenblock.lib.block.api.attachment.BlockAttachmentKey;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(BlockBehaviour.class)
public class BlockBehaviourMixin implements BlockAttachmentHolder {
	@Unique
	@Nullable private Map<BlockAttachmentKey<?>, Object> frozenLib$attachments;

	@Unique
	@Override
	@SuppressWarnings("unchecked")
	public <T> @Nullable T frozenLib$getAttached(BlockAttachmentKey<T> key) {
		if (this.frozenLib$attachments == null) return null;

		final Object value = this.frozenLib$attachments.get(key);
		if (value == null) return null;

		return (T) value;
	}

	@Unique
	@Override
	@SuppressWarnings("unchecked")
	public <T> @Nullable T frozenLib$getAttachedOrDefault(BlockAttachmentKey<T> key, @Nullable T defaultValue) {
		if (this.frozenLib$attachments == null) return defaultValue;

		final Object value = this.frozenLib$attachments.getOrDefault(key, defaultValue);
		if (value == null) return null;

		return (T) value;
	}

	@Unique
	@Override
	public <T> void frozenLib$setAttached(BlockAttachmentKey<T> key, @Nullable T value) {
		// I saw Fabric used Reference2ObjectOpenHashMap and looked into why that's the case.
		// Reference2ObjectOpenHashMap apparently uses == instead of .equals, which is... well.
		// Just better and safer overall in this context.
		// So, I opted to use it here because why not?
		if (this.frozenLib$attachments == null) this.frozenLib$attachments = new Reference2ObjectOpenHashMap<>();
		this.frozenLib$attachments.put(key, value);
		if (BlockBehaviour.class.cast(this) instanceof Block block) BlockAttachmentEvents.ON_SET.invoker().onSet(block, key, value);
	}

	@Unique
	@Override
	public <T> @Nullable T frozenLib$removeAttached(BlockAttachmentKey<T> key) {
		if (this.frozenLib$attachments == null) return null;

		final Object value = this.frozenLib$attachments.remove(key);
		if (value == null) return null;

		if (BlockBehaviour.class.cast(this) instanceof Block block) BlockAttachmentEvents.ON_REMOVE.invoker().onRemove(block, key, value);
		return (T) value;
	}

	@Unique
	@Override
	public void frozenLib$clearAttachments() {
		if (this.frozenLib$attachments == null) return;

		final List<BlockAttachmentKey<?>> attachedKeys = List.copyOf(this.frozenLib$attachments.keySet());
		for (BlockAttachmentKey<?> key : attachedKeys) {
			if (!key.persistent()) this.frozenLib$removeAttached(key);
		}
		if (this.frozenLib$attachments.isEmpty()) this.frozenLib$attachments = null;
	}
}
