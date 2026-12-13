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

import it.unimi.dsi.fastutil.objects.Reference2ObjectOpenHashMap;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Function;
import net.frozenblock.lib.block.api.shape.BlockShapeOverride;
import net.frozenblock.lib.block.api.shape.definition.ShapeDefinition;
import net.frozenblock.lib.block.impl.shape.ShapeGetter;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;

@ApiStatus.Internal
public final class BlockShapeMap implements Map<BlockState, BlockShapeMap.StateBuilder> {
	private final Map<BlockState, StateBuilder> builders = new Reference2ObjectOpenHashMap<>();

	public BlockShapeMap() {}

	public StateBuilder forState(BlockState state) {
		return builders.computeIfAbsent(state, k -> new StateBuilder());
	}

	public static StateBuilder builder() {
		return new StateBuilder();
	}

	@Override
	public int size() {
		return this.builders.size();
	}

	@Override
	public boolean isEmpty() {
		return this.builders.isEmpty();
	}

	@Override
	public boolean containsKey(Object o) {
		return this.builders.containsKey(o);
	}

	@Override
	public boolean containsValue(Object o) {
		return this.builders.containsValue(o);
	}

	@Override
	public StateBuilder get(Object o) {
		throw new IllegalStateException("BlockShapeMap does not support get()");
	}

	@Override
	public @Nullable StateBuilder put(BlockState blockState, StateBuilder stateBuilder) {
		throw new IllegalStateException("BlockShapeMap does not support put()");
	}

	@Override
	public StateBuilder remove(Object o) {
		throw new IllegalStateException("BlockShapeMap does not support remove()");
	}

	@Override
	public void putAll(Map<? extends BlockState, ? extends StateBuilder> map) {
		throw new IllegalStateException("BlockShapeMap does not support putAll()");
	}

	@Override
	public void clear() {
		this.builders.clear();
	}

	@Override
	public Set<BlockState> keySet() {
		return this.builders.keySet();
	}

	@Override
	public Collection<StateBuilder> values() {
		return this.builders.values();
	}

	@Override
	public Set<Entry<BlockState, StateBuilder>> entrySet() {
		return this.builders.entrySet();
	}

	public static final class StateBuilder {
		@Nullable private Pending pendingBase;
		@Nullable private ShapeGetter baseShape;

		@Nullable private Pending pendingCollision;
		@Nullable private ShapeGetter collisionShape;

		@Nullable private Pending pendingBody;
		@Nullable private ShapeGetter bodyShape;

		@Nullable private Pending pendingSurface;
		@Nullable private ShapeGetter surfaceShape;

		private StateBuilder() {}

		public StateBuilder putBaseShape(
			ResourceKey<BlockShapeOverride> key,
			ShapeDefinition definition,
			Function<Pending, ShapeGetter> shapeFactory,
			boolean supportsRandomOffset
		) {
			this.pendingBase = new Pending(key, BlockShapeOverride.BASE_DEFINITION_KEY, definition, supportsRandomOffset);
			this.baseShape = shapeFactory.apply(this.pendingBase);
			return this;
		}

		public @Nullable Pending pendingBase() {
			return this.pendingBase;
		}

		public @Nullable ShapeGetter baseShape() {
			return this.baseShape;
		}

		public StateBuilder putPendingCollision(
			ResourceKey<BlockShapeOverride> key,
			ShapeDefinition definition,
			boolean supportsRandomOffset
		) {
			this.pendingCollision = new Pending(key, BlockShapeOverride.COLLISION_DEFINITION_KEY, definition, supportsRandomOffset);
			return this;
		}

		public StateBuilder putCollisionShape(ShapeGetter shape) {
			this.collisionShape = shape;
			return this;
		}

		public @Nullable Pending pendingCollision() {
			return this.pendingCollision;
		}

		public @Nullable ShapeGetter collisionShape() {
			return this.collisionShape;
		}

		public StateBuilder putPendingBody(
			ResourceKey<BlockShapeOverride> key,
			ShapeDefinition definition,
			boolean supportsRandomOffset
		) {
			this.pendingBody = new Pending(key, BlockShapeOverride.BODY_DEFINITION_KEY, definition, supportsRandomOffset);
			return this;
		}

		public StateBuilder putBodyShape(ShapeGetter shape) {
			this.bodyShape = shape;
			return this;
		}

		public @Nullable Pending pendingBody() {
			return this.pendingBody;
		}

		public @Nullable ShapeGetter bodyShape() {
			return this.bodyShape;
		}

		public StateBuilder putPendingSurface(
			ResourceKey<BlockShapeOverride> key,
			ShapeDefinition definition,
			boolean supportsRandomOffset
		) {
			this.pendingSurface = new Pending(key, BlockShapeOverride.SURFACE_DEFINITION_KEY, definition, supportsRandomOffset);
			return this;
		}

		public StateBuilder putSurfaceShape(ShapeGetter shape) {
			this.surfaceShape = shape;
			return this;
		}

		public @Nullable Pending pendingSurface() {
			return this.pendingSurface;
		}

		public @Nullable ShapeGetter surfaceShape() {
			return this.surfaceShape;
		}

		public List<Pending> getAllPending() {
			final List<Pending> pending = new ArrayList<>(4);
			if (this.pendingBase != null) pending.add(this.pendingBase);
			if (this.pendingCollision != null) pending.add(this.pendingCollision);
			if (this.pendingBody != null) pending.add(this.pendingBody);
			if (this.pendingSurface != null) pending.add(this.pendingSurface);
			return pending;
		}

		public StateShapes build() {
			return new StateShapes(this.baseShape, this.collisionShape, this.bodyShape, this.surfaceShape);
		}
	}

	public static final class Pending {
		private final ResourceKey<BlockShapeOverride> key;
		private final String typeKey;
		private final ShapeDefinition shapeDefinition;
		private final boolean supportsRandomOffset;
		private final List<String> missingProperties = new ArrayList<>();
		private boolean tooLarge = false;

		private Pending(ResourceKey<BlockShapeOverride> key, String typeKey, ShapeDefinition shapeDefinition, boolean supportsRandomOffset) {
			this.key = key;
			this.typeKey = typeKey;
			this.shapeDefinition = shapeDefinition;
			this.supportsRandomOffset = supportsRandomOffset;
		}

		public ResourceKey<BlockShapeOverride> key() {
			return this.key;
		}

		public String typeKey() {
			return this.typeKey;
		}

		public ShapeDefinition definition() {
			return this.shapeDefinition;
		}

		public boolean supportsRandomOffset() {
			return this.supportsRandomOffset;
		}

		public void reportMissingProperty(String missingProperty) {
			if (!this.missingProperties.contains(missingProperty)) this.missingProperties.add(missingProperty);
		}

		public boolean missingProperties() {
			return !this.missingProperties.isEmpty();
		}

		public void forEachMissingProperty(Consumer<String> consumer) {
			this.missingProperties.forEach(consumer);
		}

		public void markTooLarge() {
			this.tooLarge = true;
		}

		public boolean tooLarge() {
			return this.tooLarge;
		}
	}
}
