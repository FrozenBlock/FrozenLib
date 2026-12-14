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
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.Function;
import lombok.experimental.UtilityClass;
import net.frozenblock.lib.block.api.attachment.BlockAttachmentEvents;
import net.frozenblock.lib.block.api.shape.BlockShapeOverride;
import net.frozenblock.lib.block.api.shape.definition.ConnectionDefinition;
import net.frozenblock.lib.block.api.shape.definition.ShapeDefinition;
import net.frozenblock.lib.block.impl.shape.AnimationSelectionShapeHelper;
import net.frozenblock.lib.block.impl.shape.BlockShapeOverrideHelper;
import net.frozenblock.lib.block.impl.shape.BlockShapeCompilerHelper;
import net.frozenblock.lib.block.impl.shape.ShapeGetter;
import net.frozenblock.lib.block.impl.shape.feature.LoadedBlockShapeFeatures;
import net.frozenblock.lib.block.impl.shape.feature.Reach;
import net.frozenblock.lib.block.impl.shape.mod_compat.ShapeCompat;
import net.frozenblock.lib.platform.ModLoader;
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
	private static final Direction[] EMPTY_DIRECTIONS = new Direction[0];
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
								pending -> BlockShapeCompilerHelper.compileAndMaybeWrapShape(
									baseDefinition,
									state,
									new BlockShapeCompilerHelper.Compile(
										ShapeGetter.Role.BASE,
										compiled,
										pending::reportMissingProperty,
										pending::markTooLarge,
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

						stateBuilder.putConnections(
							key,
							override.connections(),
							pending -> findValidDirectionsForConnections(pending, state)
						);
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
				for (BlockShapeMap.ProblemCollector problemCollector : stateBuilder.getAllProblemCollectors()) {
					final boolean tooLarge = problemCollector.tooLarge();
					if (!tooLarge && !problemCollector.missingProperties()) continue;

					final ResourceKey<BlockShapeOverride> key = problemCollector.key();
					final String definitionKey = problemCollector.definitionKey();

					problemCollector.forEachMissingProperty(missingProperty -> {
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

			// TODO: is this the right spot for it?
			LoadedBlockShapeFeatures.setReach(computeReachInfoAndSet(shapeMap));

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
		for (Map.Entry<BlockState, StateShapes> entry : shapesByState.entrySet()) {
			final BlockState state = entry.getKey();
			if (state.getBlock() != block && ModLoader.isDevelopmentEnvironment()) {
				throw new IllegalStateException("Foreign BlockState used in shape map for Block: " + block.builtInRegistryHolder().key().identifier());
			}


			final StateShapes shapes = entry.getValue();

			state.initCache();

			collisionChecks: {
				@Nullable final ShapeGetter collisionShape = shapes.collisionShape();
				if (collisionShape == null) break collisionChecks;

				@Nullable final ShapeGetter newCollisionShape = isRemove ? null : shapes.collisionShape();

				if (!LoadedBlockShapeFeatures.hasDiagonalCollisions()
					&& newCollisionShape != null
					&& (ShapeGetter.computeReachMask(newCollisionShape.reachBounds()) & DIAGONALS) != Reach.DEFAULT_REACH_MASK
				) {
					LoadedBlockShapeFeatures.setHasDiagonalCollisions(true);
				}

				// FIXME: we've already updated the cache, and it already has access to the new collision shape. Is this actually helpful?
				final boolean hasLargeNonVanillaShape = state.hasLargeCollisionShape() && !hasLargeCollisionShape(state);
				state.frozenLib$setReachesOut(hasLargeNonVanillaShape);
				if (hasLargeNonVanillaShape) LoadedBlockShapeFeatures.setHasLargeShapes(true);
			}

			bodyChecks: {
				@Nullable final ShapeGetter bodyShape = shapes.bodyShape();
				if (bodyShape == null) break bodyChecks;

				@Nullable final VoxelShape placedBodyShape = BlockShapeOverrideHelper.getAsArtificiallyPlaced(isRemove ? null : bodyShape, state);
				final boolean isFiller = placedBodyShape != null && placedBodyShape.isEmpty();
				state.frozenLib$setHasFillerShape(isFiller);
				if (isFiller && !state.getFluidState().isEmpty()) LoadedBlockShapeFeatures.setHasFluidFillers(true);
			}

			ShapeCompat.refresh(state);
		}
	}

	private static Reach computeReachInfoAndSet(BlockShapeMap shapeMap) {
		// TODO: we need docs or a comment on the significance of 27, 6, and 3 here. what do they do?
		final double[] reached = new double[27 * 6];
		for (int bit = 0; bit < 27; bit++) {
			Arrays.fill(reached, bit * 6, bit * 6 + 3, Double.POSITIVE_INFINITY);
			Arrays.fill(reached, bit * 6 + 3, bit * 6 + 6, Double.NEGATIVE_INFINITY);
		}

		int union = 0;
		for (Map.Entry<BlockState, BlockShapeMap.StateBuilder> entry : shapeMap.entrySet()) {
			final BlockShapeMap.StateBuilder stateBuilder = entry.getValue();
			@Nullable final ShapeGetter baseShape = stateBuilder.baseShape();
			if (baseShape != null) {
				union |= Reach.computeReachMaskAndUpdatedReached(stateBuilder::putReachMask, reached, baseShape.reachBounds());
			} else {
				@Nullable final ShapeGetter animatedShape = AnimationSelectionShapeHelper.tryGetAnimatedShape(entry.getKey());
				if (animatedShape != null) union |= Reach.computeReachMaskAndUpdatedReached(stateBuilder::putReachMask, reached, animatedShape.reachBounds());
			}
		}

		if (union == 0) return Reach.NONE;

		final int[] offsets = new int[Integer.bitCount(union)];
		final double[] regions = new double[offsets.length * 6];
		int next = 0;
		// TODO: please comment on what's going on
		for (int bits = union; bits != 0; bits &= bits - 1) {
			final int bit = Integer.numberOfTrailingZeros(bits);
			System.arraycopy(reached, bit * 6, regions, next * 6, 6);
			offsets[next++] = bit;
		}

		return new Reach(offsets, regions);
	}

	private static void compileGroup(
		BlockShapeMap shapeMap,
		Function<BlockShapeMap.StateBuilder, BlockShapeMap.PendingShape> pendingGetter,
		BiConsumer<BlockShapeMap.StateBuilder, ShapeGetter> onShapeGetterCreated,
		Map<Object, ShapeGetter> compiled,
		boolean useBaseForRandomOffset
	) {
		for (Map.Entry<BlockState, BlockShapeMap.StateBuilder> stateAndBuilder : shapeMap.entrySet()) {
			final BlockShapeMap.StateBuilder stateBuilder = stateAndBuilder.getValue();
			final BlockShapeMap.PendingShape pending = pendingGetter.apply(stateBuilder);
			if (pending == null) continue;

			final BlockState state = stateAndBuilder.getKey();
			@Nullable final BlockShapeMap.PendingShape pendingBase = stateBuilder.pendingBase();

			final boolean compileSupportsRandomOffset;
			if (useBaseForRandomOffset) {
				// TODO: Luth, can you comment what this field does if it relies on the base shape for this?
				compileSupportsRandomOffset = pendingBase == null ? false : pendingBase.supportsRandomOffset();
			} else {
				compileSupportsRandomOffset = pending.supportsRandomOffset();
			}

			final BlockShapeCompilerHelper.Compile compile = new BlockShapeCompilerHelper.Compile(
				ShapeGetter.Role.COLLISION,
				compiled,
				pending::reportMissingProperty,
				pending::markTooLarge,
				pendingBase == null ? null : pendingBase.definition(),
				compileSupportsRandomOffset
			);

			onShapeGetterCreated.accept(
				stateBuilder,
				BlockShapeCompilerHelper.compileAndMaybeWrapShape(
					pending.definition(),
					state,
					compile,
					pending.supportsRandomOffset()
				)
			);
		}
	}

	private static Direction[] findValidDirectionsForConnections(BlockShapeMap.PendingConnections pending, BlockState state) {
		final Set<Direction> directions = new LinkedHashSet<>();

		for (ConnectionDefinition connection : pending.definitions()) {
			if (connection.property().isPresent()) {
				final String propertyName = connection.property().get();
				if (state.getBlock().getStateDefinition().getProperty(propertyName) == null) {
					pending.reportMissingProperty(propertyName);
					continue;
				}
			}

			final Direction direction = connection.resolve(state);
			if (direction != null) directions.add(direction);
		}

		return directions.isEmpty() ? EMPTY_DIRECTIONS : directions.toArray(Direction[]::new);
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
}
