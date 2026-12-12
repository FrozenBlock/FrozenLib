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

import it.unimi.dsi.fastutil.objects.Object2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.objects.Reference2ObjectOpenHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;
import lombok.experimental.UtilityClass;
import net.frozenblock.lib.block.api.attachment.BlockAttachmentEvents;
import net.frozenblock.lib.block.api.attachment.BlockAttachmentKey;
import net.frozenblock.lib.block.api.shape.BlockShapeOverride;
import net.frozenblock.lib.block.api.shape.definition.ShapeDefinition;
import net.frozenblock.lib.block.impl.shape.BlockShapes;
import net.frozenblock.lib.block.impl.shape.ReachingState;
import net.frozenblock.lib.block.impl.shape.ShapeGetter;
import net.frozenblock.lib.registry.FrozenLibRegistries;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;

@ApiStatus.Internal
@UtilityClass
public final class BlockShapeLoader {
	private static final BlockAttachmentKey<BlockShapeOverride> BLOCK_SHAPE_OVERRIDE_KEY = BlockAttachmentKey.create(() -> "FrozenLib Block Shape Override (Data)");

	public static void init() {
		BlockAttachmentEvents.REGISTER.register((registries -> {
			final Optional<Registry<BlockShapeOverride>> shapeOverrides = registries.lookup(FrozenLibRegistries.BLOCK_SHAPE_OVERRIDE);
			if (shapeOverrides.isEmpty()) return;

			final Problems problems = Problems.create();
			final Map<Object, ShapeGetter> compiled = new Object2ObjectOpenHashMap<>();
			final List<Holder<BlockShapeOverride>> overrides = shapeOverrides.get()
				.listElements()
				.map(holder -> (Holder<BlockShapeOverride>) holder)
				.toList();

			final Map<BlockState, Data> selectionDataByState = new Reference2ObjectOpenHashMap<>();
			final Map<BlockState, Spec> collisionSpecByShape = new Reference2ObjectOpenHashMap<>();
			final Pending pendingBodies = new Pending();
			final Pending pendingSurfaces = new Pending();

			for (Block block : BuiltInRegistries.BLOCK) {
				final List<Holder<BlockShapeOverride>> applicableOverrides = overrides.stream()
					.filter(override -> override.value().blocks().contains(block.builtInRegistryHolder()))
					.toList();

				// Setup selection Data & collision Specs
				for (Holder<BlockShapeOverride> applicableHolder : applicableOverrides) {
					final BlockShapeOverride override = applicableHolder.value();
					final ResourceKey<BlockShapeOverride> key = applicableHolder.unwrapKey().orElseThrow();

					final Consumer<String> missingReporter = problems.missingProblemReporterFor(key, block);
					final Consumer<String> reachesTooFarReporter = problems.reachesTooFarReporterFor(key, block);
					final Runnable onReachesTooFar = () -> reachesTooFarReporter.accept(BlockShapeOverride.SELECTION_DEFINITION_KEY);

					for (BlockState state : block.getStateDefinition().getPossibleStates()) {
						final boolean supportsRandomOffset = override.randomOffsetFor(state);

						@Nullable final ShapeDefinition selectionDefinition = override.selectionFor(state).orElse(null);
						if (selectionDefinition != null) {
							selectionDataByState.put(
								state,
								new Data(
									key,
									BlockShapes.shape(
										selectionDefinition,
										state,
										new BlockShapes.Compile(
											ShapeGetter.Role.SELECTION,
											compiled,
											missingReporter,
											onReachesTooFar,
											null,
											false
										),
										supportsRandomOffset
									),
									selectionDefinition,
									supportsRandomOffset
								)
							);
						}

						@Nullable final ShapeDefinition collisionDefinition = override.collisionFor(state).orElse(null);
						if (collisionDefinition != null) collisionSpecByShape.put(state, new Spec(key, collisionDefinition, supportsRandomOffset));

						// Setup pending body & surface PendingHolders
						pendingBodies.tryTake(state, override.bodyFor(state).orElse(null), supportsRandomOffset, key);
						pendingSurfaces.tryTake(state, override.surfaceFor(state).orElse(null), supportsRandomOffset, key);
					}
				}
			}

			// Setup collision ShapeGetters
			final Map<BlockState, ShapeGetter> collisionShapeByState = new Reference2ObjectOpenHashMap<>();
			for (Map.Entry<BlockState, Spec> collisionSpec : collisionSpecByShape.entrySet()) {
				final BlockState state = collisionSpec.getKey();
				final Spec spec = collisionSpec.getValue();
				final ResourceKey<BlockShapeOverride> key = spec.key();

				final Consumer<String> reachesTooFarReporter = problems.reachesTooFarReporterFor(key, state.getBlock());
				@Nullable final Data selectionData = selectionDataByState.get(state);
				final BlockShapes.Compile compile = new BlockShapes.Compile(
					ShapeGetter.Role.COLLISION,
					compiled,
					problems.missingProblemReporterFor(key, state.getBlock()),
					() -> reachesTooFarReporter.accept(BlockShapeOverride.COLLISION_DEFINITION_KEY),
					selectionData == null ? null : selectionData.definition(),
					selectionData == null ? false : selectionData.supportsRandomOffset()
				);

				collisionShapeByState.put(
					collisionSpec.getKey(),
					BlockShapes.shape(
						spec.definition(),
						state,
						compile,
						spec.supportsRandomOffset()
					)
				);
			}

			final Map<BlockState, ShapeGetter> bodyShapes = pendingBodies.compile(compiled, selectionDataByState, BlockShapeOverride.BODY_DEFINITION_KEY, problems);
			final Map<BlockState, ShapeGetter> surfaceShapes = pendingSurfaces.compile(compiled, selectionDataByState, BlockShapeOverride.SURFACE_DEFINITION_KEY, problems);

			final BlockShapeData shapeData = new BlockShapeData(

			)
		}));

		BlockAttachmentEvents.ON_REMOVE.register(((block, key, value) -> {
			if (key == BLOCK_SHAPE_OVERRIDE_KEY) {

			}
		}));
	}

	private static void onShapeChanged(BlockState state, boolean reachesOutsideOneBlock) {
		state.initCache();
		final ShapeGetter getter = after.get(state);
		if (getter != null && (ShapeGetter.reach(getter.reachBounds()) & DIAGONALS) != 0) diagonal = true;
		final boolean reachesOut = state.hasLargeCollisionShape() && !vanillaLarge(state);
		((ReachingState) state).frozenLib$setReachesOut(reachesOut);
		reaching |= reachesOut;
	}

	public record Data(
		ResourceKey<BlockShapeOverride> key,
		ShapeGetter getter,
		ShapeDefinition definition,
		boolean supportsRandomOffset
	) {}

	public record Spec(
		ResourceKey<BlockShapeOverride> key,
		ShapeDefinition definition,
		boolean supportsRandomOffset
	) {}

	public record PendingHolder(
		ResourceKey<BlockShapeOverride> key,
		ShapeDefinition definition,
		boolean supportsRandomOffset
	) {}

	public static final class Pending {
		private Map<BlockState, PendingHolder> holders = new Reference2ObjectOpenHashMap<>();

		Pending() {}

		void tryTake(
			BlockState state,
			@Nullable ShapeDefinition shapeDefinition,
			boolean supportsRandomOffset,
			ResourceKey<BlockShapeOverride> overrideKey
		) {
			if (shapeDefinition == null) return;

			this.holders.put(
				state,
				new PendingHolder(
					overrideKey,
					shapeDefinition,
					supportsRandomOffset
				)
			);
		}

		public Map<BlockState, ShapeGetter> compile(
			Map<Object, ShapeGetter> compiled,
			Map<BlockState, Data> selectionDataByState,
			String shapeKey,
			Problems problems
		) {
			if (this.holders.isEmpty()) return null;

			final Map<BlockState, ShapeGetter> shapeGetters = new Reference2ObjectOpenHashMap<>();

			this.holders.forEach((state, holder) -> {
				final Consumer<String> reachesTooFarReporter = problems.reachesTooFarReporterFor(holder.key, state.getBlock());
				@Nullable final Data selectionData = selectionDataByState.get(state);

				final BlockShapes.Compile compile = new BlockShapes.Compile(
					ShapeGetter.Role.COLLISION,
					compiled,
					problems.missingProblemReporterFor(holder.key, state.getBlock()),
					() -> reachesTooFarReporter.accept(shapeKey),
					selectionData == null ? null : selectionData.definition(),
					selectionData == null ? false : selectionData.supportsRandomOffset()
				);

				shapeGetters.put(
					state,
					BlockShapes.shape(
						holder.definition,
						state,
						compile,
						holder.supportsRandomOffset
					)
				);
			});

			return shapeGetters;
		}
	}
}
