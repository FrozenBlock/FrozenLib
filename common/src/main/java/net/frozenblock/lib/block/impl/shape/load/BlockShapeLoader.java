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

import com.google.common.collect.ImmutableMap;
import it.unimi.dsi.fastutil.objects.Object2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.objects.Reference2ObjectOpenHashMap;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.BiConsumer;
import java.util.function.Function;
import lombok.experimental.UtilityClass;
import net.frozenblock.lib.block.api.attachment.BlockAttachmentEvents;
import net.frozenblock.lib.block.api.shape.BlockShapeOverride;
import net.frozenblock.lib.block.api.shape.definition.ShapeDefinition;
import net.frozenblock.lib.block.impl.shape.BlockShapeOverrideHelper;
import net.frozenblock.lib.block.impl.shape.BlockShapes;
import net.frozenblock.lib.block.impl.shape.LoadedBlockShapeFeatures;
import net.frozenblock.lib.block.impl.shape.ReachingState;
import net.frozenblock.lib.block.impl.shape.ShapeGetter;
import net.frozenblock.lib.registry.FrozenLibRegistries;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@ApiStatus.Internal
@UtilityClass
public final class BlockShapeLoader {
	private static final int DIAGONALS = diagonals();
	public static final Logger LOGGER = LoggerFactory.getLogger("Block Shape Loader (FrozenLib)");

	public static void init() {
		BlockAttachmentEvents.REGISTER.register((registries -> {
			LoadedBlockShapeFeatures.resetLoadedFeatures();

			final Optional<Registry<BlockShapeOverride>> shapeOverrides = registries.lookup(FrozenLibRegistries.BLOCK_SHAPE_OVERRIDE);
			if (shapeOverrides.isEmpty()) return;

			final Map<Object, ShapeGetter> compiled = new Object2ObjectOpenHashMap<>();
			final List<Holder<BlockShapeOverride>> overrides = shapeOverrides.get()
				.listElements()
				.map(holder -> (Holder<BlockShapeOverride>) holder)
				.toList();

			final BlockShapeMap shapeMap = new BlockShapeMap();

			for (Block block : BuiltInRegistries.BLOCK) {
				final List<Holder<BlockShapeOverride>> applicableOverrides = overrides.stream()
					.filter(override -> override.value().blocks().contains(block.builtInRegistryHolder()))
					.toList();

				// Compile + store base shapes & setup pending remaining shapes
				for (Holder<BlockShapeOverride> applicableHolder : applicableOverrides) {
					final BlockShapeOverride override = applicableHolder.value();
					final ResourceKey<BlockShapeOverride> key = applicableHolder.unwrapKey().orElseThrow();

					for (BlockState state : block.getStateDefinition().getPossibleStates()) {
						final BlockShapeMap.StateBuilder stateBuilder = shapeMap.forState(state);
						final boolean supportsRandomOffset = override.randomOffsetFor(state);

						@Nullable final ShapeDefinition baseDefinition = override.baseFor(state).orElse(null);
						if (baseDefinition != null) {
							stateBuilder.putBaseShape(
								key,
								baseDefinition,
								pendingBase -> BlockShapes.shape(
									baseDefinition,
									state,
									new BlockShapes.Compile(
										ShapeGetter.Role.BASE,
										compiled,
										pendingBase::reportMissingProperty,
										pendingBase::markTooLarge,
										null,
										false
									),
									supportsRandomOffset
								),
								supportsRandomOffset
							);
						}

						@Nullable final ShapeDefinition collisionDefinition = override.collisionFor(state).orElse(null);
						if (collisionDefinition != null) stateBuilder.putPendingCollision(key, collisionDefinition, supportsRandomOffset);

						@Nullable final ShapeDefinition bodyDefinition = override.bodyFor(state).orElse(null);
						if (bodyDefinition != null) stateBuilder.putPendingBody(key, bodyDefinition, supportsRandomOffset);

						@Nullable final ShapeDefinition surfaceDefinition = override.surfaceFor(state).orElse(null);
						if (surfaceDefinition != null) stateBuilder.putPendingSurface(key, surfaceDefinition, supportsRandomOffset);
					}
				}
			}

			compileGroup(
				shapeMap,
				BlockShapeMap.StateBuilder::pendingCollision,
				BlockShapeMap.StateBuilder::putCollisionShape,
				compiled,
				false
			);

			compileGroup(
				shapeMap,
				BlockShapeMap.StateBuilder::pendingBody,
				BlockShapeMap.StateBuilder::putBodyShape,
				compiled,
				true
			);

			compileGroup(
				shapeMap,
				BlockShapeMap.StateBuilder::pendingSurface,
				BlockShapeMap.StateBuilder::putSurfaceShape,
				compiled,
				true
			);

			// Override Key -> Block -> Definition Key -> Missing Properties
			final Map<ResourceKey<BlockShapeOverride>, Map<Block, Map<String, List<String>>>> missingPropertyTree = new Reference2ObjectOpenHashMap<>();
			// Override Key -> Block -> Definition Keys
			final Map<ResourceKey<BlockShapeOverride>, Map<Block, List<String>>> tooLargeTree = new Reference2ObjectOpenHashMap<>();

			for (Map.Entry<BlockState, BlockShapeMap.StateBuilder> stateAndBuilder : shapeMap.entrySet()) {
				final Block block = stateAndBuilder.getKey().getBlock();
				final BlockShapeMap.StateBuilder stateBuilder = stateAndBuilder.getValue();
				for (BlockShapeMap.Pending pending : stateBuilder.getAllPending()) {
					final boolean tooLarge = pending.tooLarge();
					if (!tooLarge && !pending.missingProperties()) continue;

					final ResourceKey<BlockShapeOverride> key = pending.key();
					final String definitionKey = pending.typeKey();

					pending.forEachMissingProperty(missingProperty -> {
						final List<String> missingProperties = missingPropertyTree
							.computeIfAbsent(key, k -> new Reference2ObjectOpenHashMap<>())
							.computeIfAbsent(block, b -> new Reference2ObjectOpenHashMap<>())
							.computeIfAbsent(definitionKey, dk -> new ArrayList<>());
						if (missingProperties.isEmpty() || !missingProperties.contains(missingProperty)) missingProperties.add(missingProperty);
					});

					if (tooLarge) {
						final List<String> tooLargeProblems = tooLargeTree
							.computeIfAbsent(key, k -> new Reference2ObjectOpenHashMap<>())
							.computeIfAbsent(block, b -> new ArrayList<>());
						if (tooLargeProblems.isEmpty() || !tooLargeProblems.contains(definitionKey)) tooLargeProblems.add(definitionKey);
					}
				}
			}

			if (!missingPropertyTree.isEmpty()) {
				// Override Key -> Block -> Definition Key -> Missing Properties
				missingPropertyTree.forEach((key, byDefinitionKeyByBlock) -> {
					// Block -> Definition Key -> Missing Properties
					byDefinitionKeyByBlock.forEach((block, byDefinitionKey) -> {
						// Definition Key -> Missing Properties
						byDefinitionKey.forEach((definitionKey, missingProperties) -> {
							final StringBuilder builder = new StringBuilder()
								.append("Found missing ")
								.append(missingProperties.size() == 1 ? "property" : "properties")
								.append(" when building block shape override \"")
								.append(key.identifier())
								.append("\" for block \"")
								.append(block.builtInRegistryHolder().key().identifier())
								.append("\", in field \"")
								.append(definitionKey)
								.append("\": { ");

							boolean first = true;
							for (String missingProperty : missingProperties) {
								if (first) {
									builder.append(missingProperty);
									first = false;
									continue;
								}

								builder.append(", ").append(missingProperty);
							}

							builder.append(" }");

							LOGGER.warn(builder.toString());
						});
					});
				});
			}

			if (!tooLargeTree.isEmpty()) {
				// Override Key -> Block -> Definition Keys
				tooLargeTree.forEach((key, byBlock) -> {
					// Block -> Definition Keys
					byBlock.forEach((block, definitionKeys) -> {
						final StringBuilder builder = new StringBuilder()
							.append("Found ")
							.append(definitionKeys.size() == 1 ? "shape that is too large" : "multiple shapes that are too large")
							.append(" when building block shape override \"")
							.append(key.identifier())
							.append("\" for block \"")
							.append(block.builtInRegistryHolder().key().identifier())
							.append("\": { ");

						boolean first = true;
						for (String definitionKey : definitionKeys) {
							if (first) {
								builder.append(definitionKey);
								first = false;
								continue;
							}

							builder.append(", ").append(definitionKey);
						}

						builder.append(" }");

						LOGGER.warn(builder.toString());
					});
				});
			}

			final Map<Block, Map<BlockState, StateShapes>> blockStateShapesByBlock = new Reference2ObjectOpenHashMap<>();
			for (Map.Entry<BlockState, BlockShapeMap.StateBuilder> stateAndBuilder : shapeMap.entrySet()) {
				final BlockState state = stateAndBuilder.getKey();
				blockStateShapesByBlock
					.computeIfAbsent(state.getBlock(), b -> new Reference2ObjectOpenHashMap<>())
					.put(state, stateAndBuilder.getValue().build());
			}

			for (Map.Entry<Block, Map<BlockState, StateShapes>> blockAndBlockStateShapes : blockStateShapesByBlock.entrySet()) {
				blockAndBlockStateShapes.getKey().frozenLib$setAttached(
					StateShapes.ATTACHMENT_KEY,
					ImmutableMap.copyOf(blockAndBlockStateShapes.getValue())
				);
			}

			// We don't really need to do this, but I wanted to do it for the sake of good practice in a potentially memory-heavy situation.
			shapeMap.clear();
		}));

		BlockAttachmentEvents.ON_SET.register(((block, key, value) -> {
			if (key != StateShapes.ATTACHMENT_KEY || value == null) return;
			onShapeChanged(block, (Map<BlockState, StateShapes>) value, false);
		}));

		BlockAttachmentEvents.ON_REMOVE.register(((block, key, value) -> {
			if (key != StateShapes.ATTACHMENT_KEY || value == null) return;
			onShapeChanged(block, (Map<BlockState, StateShapes>) value, true);
		}));
	}

	private static void onShapeChanged(Block block, Map<BlockState, StateShapes> shapesByState, boolean isRemove) {
		for (BlockState state : block.getStateDefinition().getPossibleStates()) {
			@Nullable final StateShapes shapes = shapesByState.get(state);
			if (shapes == null) continue;

			@Nullable final ShapeGetter collisionShape = shapes.collisionShape();
			if (collisionShape == null) continue;

			state.initCache();

			@Nullable final ShapeGetter newCollisionShape = isRemove ? null : shapes.collisionShape();

			if (!LoadedBlockShapeFeatures.hasDiagonalCollisions()
				&& newCollisionShape != null
				&& (ShapeGetter.reach(newCollisionShape.reachBounds()) & DIAGONALS) != 0
			) {
				LoadedBlockShapeFeatures.setHasDiagonalCollisions(true);
			}

			// FIXME: we've already updated the cache, and it already has access to the new collision shape. Is this actually helpful?
			final boolean hasLargeNonVanillaShape = state.hasLargeCollisionShape() && !hasLargeCollisionShape(state);
			((ReachingState) state).frozenLib$setReachesOut(hasLargeNonVanillaShape);
			if (hasLargeNonVanillaShape) LoadedBlockShapeFeatures.setHasLargeShapes(true);
		}
	}

	private static void compileGroup(
		BlockShapeMap shapeMap,
		Function<BlockShapeMap.StateBuilder, BlockShapeMap.Pending> pendingGetter,
		BiConsumer<BlockShapeMap.StateBuilder, ShapeGetter> onShapeGetterCreated,
		Map<Object, ShapeGetter> compiled,
		boolean useBaseForRandomOffset
	) {
		for (Map.Entry<BlockState, BlockShapeMap.StateBuilder> stateAndBuilder : shapeMap.entrySet()) {
			final BlockShapeMap.StateBuilder stateBuilder = stateAndBuilder.getValue();
			final BlockShapeMap.Pending pending = pendingGetter.apply(stateBuilder);
			if (pending == null) continue;

			final BlockState state = stateAndBuilder.getKey();
			@Nullable final BlockShapeMap.Pending pendingBase = stateBuilder.pendingBase();

			final boolean compileSupportsRandomOffset;
			if (useBaseForRandomOffset) {
				// TODO: Luth, can you comment what this field does if it relies on the base shape for this?
				compileSupportsRandomOffset = pendingBase == null ? false : pendingBase.supportsRandomOffset();
			} else {
				compileSupportsRandomOffset = pending.supportsRandomOffset();
			}

			final BlockShapes.Compile compile = new BlockShapes.Compile(
				ShapeGetter.Role.COLLISION,
				compiled,
				pending::reportMissingProperty,
				pending::markTooLarge,
				pendingBase == null ? null : pendingBase.definition(),
				compileSupportsRandomOffset
			);

			onShapeGetterCreated.accept(
				stateBuilder,
				BlockShapes.shape(
					pending.definition(),
					state,
					compile,
					pending.supportsRandomOffset()
				)
			);
		}
	}

	// FIXME: this needs a better name or docs. what is it doing? what part does what?
	private static int diagonals() {
		int mask = 0;
		for (int x = -1; x <= 1; x++) {
			for (int y = -1; y <= 1; y++) {
				for (int z = -1; z <= 1; z++) {
					if (Math.abs(x) + Math.abs(y) + Math.abs(z) >= 2) mask |= 1 << ShapeGetter.bit(x, y, z);
				}
			}
		}
		return mask;
	}

	private static boolean hasLargeCollisionShape(BlockState state) {
		if (state.getBlock().hasDynamicShape()) return true;

		final VoxelShape shape = BlockShapeOverrideHelper.getCollisionShapeFromVanillaMethod(
			state,
			EmptyBlockGetter.INSTANCE,
			BlockPos.ZERO,
			CollisionContext.empty()
		);
		for (Direction.Axis axis : Direction.Axis.values()) if (shape.min(axis) < 0D || shape.max(axis) > 1D) return true;
		return false;
	}
}
