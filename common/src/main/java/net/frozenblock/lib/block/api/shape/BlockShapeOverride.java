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

package net.frozenblock.lib.block.api.shape;

import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;
import net.frozenblock.lib.block.api.shape.definition.ShapeDefinition;
import net.frozenblock.lib.resource.impl.FormatCodecs;
import net.minecraft.advancements.predicates.StatePropertiesPredicate;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.Registries;
import net.minecraft.core.registries.codec.RegistryCodecs;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.Property;
import org.jetbrains.annotations.Nullable;

// FIXME: we need new javadoc for the new streamlined impl
public record BlockShapeOverride(
	HolderSet<Block> blocks,
	Optional<ShapeDefinition> selectionDefinition,
	Optional<ShapeDefinition> collisionDefinition,
	Optional<ShapeDefinition> bodyDefinition,
	Optional<ShapeDefinition> surfaceDefinition,
	Optional<Boolean> randomOffset,
	List<Case> cases,
	List<Connection> connections
) {
	public static final String BLOCK_SET_KEY = "blocks";
	public static final String SELECTION_DEFINITION_KEY = "selection_shape";
	public static final String COLLISION_DEFINITION_KEY = "collision_shape";
	public static final String BODY_DEFINITION_KEY = "body_shape";
	public static final String SURFACE_DEFINITION_KEY = "surface_shape";
	public static final String RANDOM_OFFSET_KEY = "random_offset";
	public static final String CASES_KEY = "cases";
	public static final String CONNECTIONS_KEY = "connections";
	public static final Codec<BlockShapeOverride> CODEC = RecordCodecBuilder.<BlockShapeOverride>create(instance -> instance.group(
		RegistryCodecs.holderSet(Registries.BLOCK).fieldOf(BLOCK_SET_KEY).forGetter(BlockShapeOverride::blocks),
		ShapeDefinition.SELECTION_CODEC.optionalFieldOf(SELECTION_DEFINITION_KEY).forGetter(BlockShapeOverride::selectionDefinition),
		ShapeDefinition.SHAPE_CODEC.optionalFieldOf(COLLISION_DEFINITION_KEY).forGetter(BlockShapeOverride::collisionDefinition),
		ShapeDefinition.SHAPE_CODEC.optionalFieldOf(BODY_DEFINITION_KEY).forGetter(BlockShapeOverride::bodyDefinition),
		ShapeDefinition.SHAPE_CODEC.optionalFieldOf(SURFACE_DEFINITION_KEY).forGetter(BlockShapeOverride::surfaceDefinition),
		Codec.BOOL.optionalFieldOf(RANDOM_OFFSET_KEY).forGetter(BlockShapeOverride::randomOffset),
		Case.SHAPE_CODEC.listOf().optionalFieldOf(CASES_KEY, List.of()).forGetter(BlockShapeOverride::cases),
		Connection.CODEC.listOf().optionalFieldOf(CONNECTIONS_KEY, List.of()).forGetter(BlockShapeOverride::connections)
	).apply(instance, BlockShapeOverride::new))
		.validate(input -> {
			if (!input.selectionDefinition.isPresent()
				|| input.collisionDefinition.isPresent()
				|| input.bodyDefinition.isPresent()
				|| input.surfaceDefinition.isPresent()
				|| !input.cases.isEmpty()
			) {
				return DataResult.error(() -> "Block shape overrides require any of the"
					+ " " + SELECTION_DEFINITION_KEY
					+ ", " + COLLISION_DEFINITION_KEY
					+ ", " + BODY_DEFINITION_KEY
					+ ", " + SURFACE_DEFINITION_KEY
					+ ", or " + CASES_KEY
					+ " fields to be present, but all are empty"
				);
			}

			return DataResult.success(input);
		});

	public BlockShapeOverride {
		cases = List.copyOf(cases);
		connections = List.copyOf(connections);
	}

	public static BlockShapeOverride of(HolderSet<Block> blocks) {
		return new BlockShapeOverride(
			blocks,
			Optional.empty(),
			Optional.empty(),
			Optional.empty(),
			Optional.empty(),
			Optional.empty(),
			List.of(),
			List.of()
		);
	}

	// TODO: replace all these methods with a builder to reduce RAM usage in datagen
	public BlockShapeOverride withSelectionDefinition(ShapeDefinition selection) {
		return new BlockShapeOverride(
			this.blocks,
			Optional.of(selection),
			this.collisionDefinition,
			this.bodyDefinition,
			this.surfaceDefinition,
			this.randomOffset,
			this.cases,
			this.connections
		);
	}

	public BlockShapeOverride withCollisionDefinition(ShapeDefinition collision) {
		return new BlockShapeOverride(
			this.blocks,
			this.selectionDefinition,
			Optional.of(collision),
			this.bodyDefinition,
			this.surfaceDefinition,
			this.randomOffset,
			this.cases,
			this.connections
		);
	}

	public BlockShapeOverride withBodyDefinition(ShapeDefinition body) {
		return new BlockShapeOverride(
			this.blocks,
			this.selectionDefinition,
			this.collisionDefinition,
			Optional.of(body),
			this.surfaceDefinition,
			this.randomOffset,
			this.cases,
			this.connections
		);
	}

	public BlockShapeOverride withSurfaceDefinition(ShapeDefinition surface) {
		return new BlockShapeOverride(
			this.blocks,
			this.selectionDefinition,
			this.collisionDefinition,
			this.bodyDefinition,
			Optional.of(surface),
			this.randomOffset,
			this.cases,
			this.connections
		);
	}

	public BlockShapeOverride withRandomOffset(boolean randomOffset) {
		return new BlockShapeOverride(
			this.blocks,
			this.selectionDefinition,
			this.collisionDefinition,
			this.bodyDefinition,
			this.surfaceDefinition,
			Optional.of(randomOffset),
			this.cases,
			this.connections
		);
	}

	public BlockShapeOverride withCase(Case shapeCase) {
		final List<Case> cases = new ArrayList<>(this.cases);
		cases.add(shapeCase);
		return new BlockShapeOverride(
			this.blocks,
			this.selectionDefinition,
			this.collisionDefinition,
			this.bodyDefinition,
			this.surfaceDefinition,
			this.randomOffset,
			cases,
			this.connections
		);
	}

	public BlockShapeOverride withConnection(Connection connection) {
		final List<Connection> connections = new ArrayList<>(this.connections);
		connections.add(connection);
		return new BlockShapeOverride(
			this.blocks,
			this.selectionDefinition,
			this.collisionDefinition,
			this.bodyDefinition,
			this.surfaceDefinition,
			this.randomOffset,
			this.cases,
			connections
		);
	}

	public Optional<ShapeDefinition> selectionFor(BlockState state) {
		return this.pick(state, Case::selectionDefinition, this.selectionDefinition);
	}

	public Optional<ShapeDefinition> collisionFor(BlockState state) {
		return this.pick(state, Case::collisionDefinition, this.collisionDefinition);
	}

	public Optional<ShapeDefinition> bodyFor(BlockState state) {
		return this.pick(state, Case::bodyDefinition, this.bodyDefinition);
	}

	public Optional<ShapeDefinition> surfaceFor(BlockState state) {
		return this.pick(state, Case::surfaceDefinition, this.surfaceDefinition);
	}

	public boolean randomOffsetFor(BlockState state) {
		return this.pick(state, Case::randomOffset, this.randomOffset).orElse(false);
	}

	private <T> Optional<T> pick(BlockState state, Function<Case, Optional<T>> value, Optional<T> fallback) {
		for (Case entry : this.cases) {
			final Optional<T> picked = value.apply(entry);
			if (picked.isPresent() && entry.matches(state)) return picked;
		}
		return fallback;
	}

	public enum Turn implements StringRepresentable {
		NONE("none"),
		OPPOSITE("opposite"),
		CLOCKWISE("clockwise"),
		COUNTERCLOCKWISE("counterclockwise");
		private static final Codec<Turn> CODEC = StringRepresentable.fromEnum(Turn::values);
		private final String name;

		Turn(String name) {
			this.name = name;
		}

		@Override
		public String getSerializedName() {
			return this.name;
		}
	}

	/**
	 * What applies to the block states matching {@code when}; the fields an override's format has no use for stay empty.
	 */
	public record Case(
		Optional<StatePropertiesPredicate> when,
		Optional<ShapeDefinition> selectionDefinition,
		Optional<ShapeDefinition> collisionDefinition,
		Optional<ShapeDefinition> bodyDefinition,
		Optional<ShapeDefinition> surfaceDefinition,
		Optional<Boolean> randomOffset
	) {
		private static final String STATE_PREDICATE_KEY = "when";
		private static final Codec<Case> SHAPE_CODEC = RecordCodecBuilder.<Case>create(instance -> instance.group(
			StatePropertiesPredicate.CODEC.optionalFieldOf(STATE_PREDICATE_KEY).forGetter(Case::when),
			ShapeDefinition.SELECTION_CODEC.optionalFieldOf(SELECTION_DEFINITION_KEY).forGetter(Case::selectionDefinition),
			ShapeDefinition.SHAPE_CODEC.optionalFieldOf(COLLISION_DEFINITION_KEY).forGetter(Case::collisionDefinition),
			ShapeDefinition.SHAPE_CODEC.optionalFieldOf(BODY_DEFINITION_KEY).forGetter(Case::bodyDefinition),
			ShapeDefinition.SHAPE_CODEC.optionalFieldOf(SURFACE_DEFINITION_KEY).forGetter(Case::surfaceDefinition),
			Codec.BOOL.optionalFieldOf(RANDOM_OFFSET_KEY).forGetter(Case::randomOffset)
		).apply(instance, Case::new))
			.validate(input -> {
				if (input.selectionDefinition.isPresent()
					|| input.collisionDefinition.isPresent()
					|| input.bodyDefinition.isPresent()
					|| input.surfaceDefinition.isPresent()
					|| input.randomOffset.isPresent()
				) {
					return DataResult.success(input);
				}

				return DataResult.error(() -> "Block shape override cases require any of the"
					+ " " + SELECTION_DEFINITION_KEY
					+ ", " + COLLISION_DEFINITION_KEY
					+ ", " + BODY_DEFINITION_KEY
					+ ", " + SURFACE_DEFINITION_KEY
					+ ", or " + RANDOM_OFFSET_KEY
					+ " fields to be present, but all are empty"
				);
			});

		public static Case when(StatePropertiesPredicate.Builder state) {
			return new Case(
				FormatCodecs.predicate(state),
				Optional.empty(),
				Optional.empty(),
				Optional.empty(),
				Optional.empty(),
				Optional.empty()
			);
		}

		public Case selection(ShapeDefinition selection) {
			return new Case(
				this.when,
				Optional.of(selection),
				this.collisionDefinition,
				this.bodyDefinition,
				this.surfaceDefinition,
				this.randomOffset
			);
		}

		public Case collision(ShapeDefinition collision) {
			return new Case(
				this.when,
				this.selectionDefinition,
				Optional.of(collision),
				this.bodyDefinition,
				this.surfaceDefinition,
				this.randomOffset
			);
		}

		public Case body(ShapeDefinition body) {
			return new Case(
				this.when,
				this.selectionDefinition,
				this.collisionDefinition,
				Optional.of(body),
				this.surfaceDefinition,
				this.randomOffset
			);
		}

		public Case surface(ShapeDefinition surface) {
			return new Case(
				this.when,
				this.selectionDefinition,
				this.collisionDefinition,
				this.bodyDefinition,
				Optional.of(surface),
				this.randomOffset
			);
		}

		public Case randomOffset(boolean randomOffset) {
			return new Case(
				this.when,
				this.selectionDefinition,
				this.collisionDefinition,
				this.bodyDefinition,
				this.surfaceDefinition,
				Optional.of(randomOffset)
			);
		}

		private boolean matches(BlockState state) {
			return this.when.isEmpty() || this.when.get().matches(state);
		}
	}

	/**
	 * Joins the block's outline with its neighbor's in a direction, when that neighbor's override connects back.
	 */
	public record Connection(Optional<StatePropertiesPredicate> when, Optional<Direction> direction, Optional<String> property, Turn turn) {
		private static final Codec<Connection> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			StatePropertiesPredicate.CODEC.optionalFieldOf("when").forGetter(Connection::when),
			Facing.DIRECTION_OR_FACING_CODEC.fieldOf("to").forGetter(Connection::target)
		).apply(instance, Connection::new));

		public Connection {
			if (direction.isPresent() == property.isPresent()) throw new IllegalArgumentException("A connection needs either a direction or a property");
			if (direction.isPresent() && turn != Turn.NONE) throw new IllegalArgumentException("Only property connections turn");
		}

		private Connection(Optional<StatePropertiesPredicate> when, Either<Direction, Facing> target) {
			this(when, target.left(), target.right().map(Facing::property), target.right().map(Facing::turn).orElse(Turn.NONE));
		}

		public static Connection to(Direction direction) {
			return new Connection(Optional.empty(), Optional.of(direction), Optional.empty(), Turn.NONE);
		}

		public static Connection to(Property<Direction> property) {
			return new Connection(Optional.empty(), Optional.empty(), Optional.of(property.getName()), Turn.NONE);
		}

		public Connection turned(Turn turn) {
			return new Connection(this.when, this.direction, this.property, turn);
		}

		public Connection state(StatePropertiesPredicate.Builder state) {
			return new Connection(FormatCodecs.predicate(state), this.direction, this.property, this.turn);
		}

		public @Nullable Direction resolve(BlockState state) {
			if (this.when.isPresent() && !this.when.get().matches(state)) return null;

			Direction direction = this.direction.orElse(null);
			if (direction == null) {
				final Property<?> property = state.getBlock().getStateDefinition().getProperty(this.property.orElseThrow());
				if (!(property instanceof EnumProperty<?> enumProperty) || !(state.getValue(enumProperty) instanceof Direction value)) return null;
				direction = value;
			}

			return switch (this.turn) {
				case NONE -> direction;
				case OPPOSITE -> direction.getOpposite();
				case CLOCKWISE -> direction.getAxis().isHorizontal() ? direction.getClockWise() : null;
				case COUNTERCLOCKWISE -> direction.getAxis().isHorizontal() ? direction.getCounterClockWise() : null;
			};
		}

		private Either<Direction, Facing> target() {
			return this.direction.<Either<Direction, Facing>>map(Either::left)
				.orElseGet(() -> Either.right(new Facing(this.property.orElseThrow(), this.turn)));
		}
	}

	private record Facing(String property, Turn turn) {
		private static final Codec<Facing> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			Codec.STRING.fieldOf("property").forGetter(Facing::property),
			Turn.CODEC.optionalFieldOf("turn", Turn.NONE).forGetter(Facing::turn)
		).apply(instance, Facing::new));
		private static final Codec<Either<Direction, Facing>> DIRECTION_OR_FACING_CODEC = Codec.either(Direction.CODEC, CODEC);
	}
}
