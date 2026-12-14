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
import net.frozenblock.lib.block.api.shape.definition.ConnectionDefinition;
import net.frozenblock.lib.block.api.shape.definition.ShapeDefinition;
import net.frozenblock.lib.block.impl.shape.ShapeGetter;
import net.frozenblock.lib.block.impl.shape.feature.Reach;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;

@ApiStatus.Internal
final class BlockShapeMap implements Map<BlockState, BlockShapeMap.StateBuilder> {
	private final Map<BlockState, StateBuilder> builders = new Reference2ObjectOpenHashMap<>();

	public BlockShapeMap() {}

	public StateBuilder forState(BlockState state) {
		return builders.computeIfAbsent(state, k -> new StateBuilder());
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
		// BASE SHAPE
		@Nullable private PendingShape pendingBase;
		@Nullable private ShapeGetter baseShape;
		// COLLISION SHAPE
		@Nullable private PendingShape pendingCollision;
		@Nullable private ShapeGetter collisionShape;
		// BODY SHAPE
		@Nullable private PendingShape pendingBody;
		@Nullable private ShapeGetter bodyShape;
		// SURFACE SHAPE
		@Nullable private PendingShape pendingSurface;
		@Nullable private ShapeGetter surfaceShape;
		// SELECTION CONNECTIONS
		@Nullable private BlockShapeMap.PendingConnections pendingConnections;
		@Nullable private Direction[] connections;
		// REACH
		private int reachMask = Reach.DEFAULT_REACH_MASK;

		private StateBuilder() {}

		// BASE SHAPE
		public StateBuilder putBaseShape(
			ResourceKey<BlockShapeOverride> key,
			ShapeDefinition definition,
			Function<PendingShape, ShapeGetter> shapeFactory,
			boolean supportsRandomOffset
		) {
			this.pendingBase = new PendingShape(key, BlockShapeOverride.BASE_DEFINITION_KEY, definition, supportsRandomOffset);
			this.baseShape = shapeFactory.apply(this.pendingBase);
			return this;
		}

		public @Nullable PendingShape pendingBase() {
			return this.pendingBase;
		}

		public @Nullable ShapeGetter baseShape() {
			return this.baseShape;
		}

		// COLLISION SHAPE
		public StateBuilder putPendingCollision(
			ResourceKey<BlockShapeOverride> key,
			ShapeDefinition definition,
			boolean supportsRandomOffset
		) {
			this.pendingCollision = new PendingShape(key, BlockShapeOverride.COLLISION_DEFINITION_KEY, definition, supportsRandomOffset);
			return this;
		}

		public StateBuilder putCollisionShape(ShapeGetter shape) {
			this.collisionShape = shape;
			return this;
		}

		public @Nullable PendingShape pendingCollision() {
			return this.pendingCollision;
		}

		public @Nullable ShapeGetter collisionShape() {
			return this.collisionShape;
		}

		// BODY SHAPE
		public StateBuilder putPendingBody(
			ResourceKey<BlockShapeOverride> key,
			ShapeDefinition definition,
			boolean supportsRandomOffset
		) {
			this.pendingBody = new PendingShape(key, BlockShapeOverride.BODY_DEFINITION_KEY, definition, supportsRandomOffset);
			return this;
		}

		public StateBuilder putBodyShape(ShapeGetter shape) {
			this.bodyShape = shape;
			return this;
		}

		public @Nullable PendingShape pendingBody() {
			return this.pendingBody;
		}

		public @Nullable ShapeGetter bodyShape() {
			return this.bodyShape;
		}

		// SURFACE SHAPE
		public StateBuilder putPendingSurface(
			ResourceKey<BlockShapeOverride> key,
			ShapeDefinition definition,
			boolean supportsRandomOffset
		) {
			this.pendingSurface = new PendingShape(key, BlockShapeOverride.SURFACE_DEFINITION_KEY, definition, supportsRandomOffset);
			return this;
		}

		public StateBuilder putSurfaceShape(ShapeGetter shape) {
			this.surfaceShape = shape;
			return this;
		}

		public @Nullable PendingShape pendingSurface() {
			return this.pendingSurface;
		}

		public @Nullable ShapeGetter surfaceShape() {
			return this.surfaceShape;
		}

		// SELECTION CONNECTIONS
		public StateBuilder putConnections(
			ResourceKey<BlockShapeOverride> key,
			List<ConnectionDefinition> definitions,
			Function<PendingConnections, Direction[]> connectionResolver
		) {
			this.pendingConnections = new PendingConnections(key, BlockShapeOverride.CONNECTION_DEFINITION_KEY, definitions);
			this.connections = connectionResolver.apply(this.pendingConnections);
			return this;
		}

		public @Nullable BlockShapeMap.PendingConnections pendingConnections() {
			return this.pendingConnections;
		}

		public @Nullable Direction[] connections() {
			return this.connections;
		}

		// REACH
		public StateBuilder putReachMask(int mask) {
			this.reachMask = mask;
			return this;
		}

		public int reachMask() {
			return this.reachMask;
		}

		public List<ProblemCollector> getAllProblemCollectors() {
			final List<ProblemCollector> problemCollectors = new ArrayList<>(4);
			if (this.pendingBase != null) problemCollectors.add(this.pendingBase);
			if (this.pendingCollision != null) problemCollectors.add(this.pendingCollision);
			if (this.pendingBody != null) problemCollectors.add(this.pendingBody);
			if (this.pendingSurface != null) problemCollectors.add(this.pendingSurface);
			if (this.pendingConnections != null) problemCollectors.add(this.pendingConnections);
			return problemCollectors;
		}

		public StateShapes build() {
			return new StateShapes(this.baseShape, this.collisionShape, this.bodyShape, this.surfaceShape, this.connections, this.reachMask);
		}
	}

	public static final class PendingShape extends ProblemCollector {
		private final ShapeDefinition shapeDefinition;
		private final boolean supportsRandomOffset;

		private PendingShape(ResourceKey<BlockShapeOverride> key, String definitionKey, ShapeDefinition shapeDefinition, boolean supportsRandomOffset) {
			super(key, definitionKey, true);
			this.shapeDefinition = shapeDefinition;
			this.supportsRandomOffset = supportsRandomOffset;
		}

		public ShapeDefinition definition() {
			return this.shapeDefinition;
		}

		public boolean supportsRandomOffset() {
			return this.supportsRandomOffset;
		}
	}

	public static final class PendingConnections extends ProblemCollector {
		private final List<ConnectionDefinition> connectionDefinitions;

		private PendingConnections(ResourceKey<BlockShapeOverride> key, String definitionKey, List<ConnectionDefinition> connectionDefinitions) {
			super(key, definitionKey, false);
			this.connectionDefinitions = connectionDefinitions;
		}

		public List<ConnectionDefinition> definitions() {
			return this.connectionDefinitions;
		}
	}

	static abstract class ProblemCollector {
		private final ResourceKey<BlockShapeOverride> key;
		private final String definitionKey;
		private final List<String> missingProperties = new ArrayList<>();
		private final boolean supportsTooLarge;
		private boolean tooLarge = false;

		ProblemCollector(ResourceKey<BlockShapeOverride> key, String definitionKey, boolean supportsTooLarge) {
			this.key = key;
			this.definitionKey = definitionKey;
			this.supportsTooLarge = supportsTooLarge;
		}

		public final ResourceKey<BlockShapeOverride> key() {
			return this.key;
		}

		public final String definitionKey() {
			return this.definitionKey;
		}

		public final void reportMissingProperty(String missingProperty) {
			if (!this.missingProperties.contains(missingProperty)) this.missingProperties.add(missingProperty);
		}

		public final boolean missingProperties() {
			return !this.missingProperties.isEmpty();
		}

		public final void forEachMissingProperty(Consumer<String> consumer) {
			this.missingProperties.forEach(consumer);
		}

		public final boolean supportsTooLarge() {
			return this.supportsTooLarge;
		}

		public final void markTooLarge() {
			if (!this.supportsTooLarge) throw new IllegalStateException(this.getClass().getSimpleName() + " does not support tooLarge");
			this.tooLarge = true;
		}

		public final boolean tooLarge() {
			return !this.supportsTooLarge ? false : this.tooLarge;
		}
	}
}
