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
import net.frozenblock.lib.block.api.BlockList;
import net.frozenblock.lib.block.api.shape.definition.ShapeDefinition;
import net.frozenblock.lib.block.api.shape.definition.TypedShapeDefinition;
import net.frozenblock.lib.resource.impl.FormatCodecs;
import net.minecraft.advancements.predicates.StatePropertiesPredicate;
import net.minecraft.core.Direction;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.Property;
import org.jetbrains.annotations.Nullable;

/**
 * What a block shape file in {@code data/<namespace>/frozenlib/block_shape/} or a block outline file in
 * {@code assets/<namespace>/frozenlib/block_outline/} sets for its blocks, read with {@link #SHAPE_CODEC} or
 * {@link #OUTLINE_CODEC}.
 * <p>
 * A shape file gives the selection, collision, body and surface of its blocks. The body is the space the blocks take up when
 * embedded beside others, in place of their outline, and the surface is what things resting on them sit on. Client selections
 * set whether resource packs' outline files may change what the blocks are aimed at by; a file with no blocks that only sets
 * them applies to every block.
 * <p>
 * An outline file gives the outline drawn for its blocks, which is their selection without one, and the selection the client
 * aims at unless a data pack gives the block one. It may also connect the outline to the neighbors'.
 * <p>
 * Each value comes from the first matching case that gives one, then from the file itself.
 *
 * @param blocks the blocks the file is for; may only be empty in a shape file that sets client selections
 * @param shapeDefinition outline files only: the drawn outline
 * @param selectionDefinition the shape the block is aimed at by; {@link TypedShapeDefinition#SAME} in outline files for the outline itself
 * @param clientSelections shape files only
 * @param connections outline files only
 */
public record BlockShapeOverride(
	BlockList blocks,
	Optional<ShapeDefinition> shapeDefinition,
	Optional<ShapeDefinition> selectionDefinition,
	Optional<ShapeDefinition> collisionDefinition,
	Optional<ShapeDefinition> bodyDefinition,
	Optional<ShapeDefinition> surfaceDefinition,
	Optional<Boolean> randomOffset,
	Optional<Boolean> clientSelections,
	List<Case> cases,
	List<Connection> connections
) {
	private static final Codec<BlockList> SHAPE_BLOCKS = FormatCodecs.checked(
		BlockList.CODEC,
		blocks -> blocks.isEmpty() ? DataResult.error(() -> "\"blocks\" names no blocks") : DataResult.success(blocks)
	);
	private static final Codec<ShapeDefinition> SHAPE = FormatCodecs.checked(ShapeDefinition.CODEC, BlockShapeOverride::checkShape);
	private static final Codec<ShapeDefinition> SELECTION = FormatCodecs.checked(ShapeDefinition.CODEC, BlockShapeOverride::checkSelection);
	private static final Codec<ShapeDefinition> OUTLINE_SELECTION = FormatCodecs.checked(
		ShapeDefinition.CODEC,
		definition -> definition.equals(TypedShapeDefinition.SAME) ? DataResult.success(definition) : checkSelection(definition)
	);
	private static final Codec<Case> SHAPE_CASE = FormatCodecs.checked(RecordCodecBuilder.<Case>create(instance -> instance.group(
		StatePropertiesPredicate.CODEC.optionalFieldOf("when").forGetter(Case::when),
		SELECTION.optionalFieldOf("selection").forGetter(Case::selectionDefinition),
		SHAPE.optionalFieldOf("collision").forGetter(Case::collisionDefinition),
		SHAPE.optionalFieldOf("body").forGetter(Case::bodyDefinition),
		SHAPE.optionalFieldOf("surface").forGetter(Case::surfaceDefinition),
		Codec.BOOL.optionalFieldOf("random_offset").forGetter(Case::randomOffset)
	).apply(instance, (when, selection, collision, body, surface, randomOffset) ->
		new Case(when, Optional.empty(), selection, collision, body, surface, randomOffset))), BlockShapeOverride::checkShapeCase);
	private static final Codec<Case> OUTLINE_CASE = FormatCodecs.checked(RecordCodecBuilder.<Case>create(instance -> instance.group(
		StatePropertiesPredicate.CODEC.optionalFieldOf("when").forGetter(Case::when),
		SHAPE.optionalFieldOf("shape").forGetter(Case::shapeDefinition),
		OUTLINE_SELECTION.optionalFieldOf("selection").forGetter(Case::selectionDefinition),
		Codec.BOOL.optionalFieldOf("random_offset").forGetter(Case::randomOffset)
	).apply(instance, (when, shape, selection, randomOffset) ->
		new Case(when, shape, selection, Optional.empty(), Optional.empty(), Optional.empty(), randomOffset))), BlockShapeOverride::checkOutlineCase);
	private static final Codec<Facing> FACING = RecordCodecBuilder.create(instance -> instance.group(
		Codec.STRING.fieldOf("property").forGetter(Facing::property),
		Turn.CODEC.optionalFieldOf("turn", Turn.NONE).forGetter(Facing::turn)
	).apply(instance, Facing::new));
	private static final Codec<Either<Direction, Facing>> TO_DIRECTION = Direction.CODEC.xmap(Either::left, target -> target.left().orElseThrow());
	private static final Codec<Either<Direction, Facing>> TO_PROPERTY = FACING.xmap(Either::right, target -> target.right().orElseThrow());
	private static final Codec<Either<Direction, Facing>> TARGET = FormatCodecs.byInput(
		input -> input.asString().isSuccess() ? TO_DIRECTION : TO_PROPERTY,
		target -> target.left().isPresent() ? TO_DIRECTION : TO_PROPERTY
	);
	private static final Codec<Connection> CONNECTION = RecordCodecBuilder.create(instance -> instance.group(
		StatePropertiesPredicate.CODEC.optionalFieldOf("when").forGetter(Connection::when),
		TARGET.fieldOf("to").forGetter(Connection::target)
	).apply(instance, Connection::new));
	/**
	 * The format of shape files.
	 */
	public static final Codec<BlockShapeOverride> SHAPE_CODEC = FormatCodecs.checked(RecordCodecBuilder.<BlockShapeOverride>create(instance -> instance.group(
		SHAPE_BLOCKS.optionalFieldOf("blocks", BlockList.EMPTY).forGetter(BlockShapeOverride::blocks),
		SELECTION.optionalFieldOf("selection").forGetter(BlockShapeOverride::selectionDefinition),
		SHAPE.optionalFieldOf("collision").forGetter(BlockShapeOverride::collisionDefinition),
		SHAPE.optionalFieldOf("body").forGetter(BlockShapeOverride::bodyDefinition),
		SHAPE.optionalFieldOf("surface").forGetter(BlockShapeOverride::surfaceDefinition),
		Codec.BOOL.optionalFieldOf("random_offset").forGetter(BlockShapeOverride::randomOffset),
		Codec.BOOL.optionalFieldOf("client_selections").forGetter(BlockShapeOverride::clientSelections),
		SHAPE_CASE.listOf().optionalFieldOf("cases", List.of()).forGetter(BlockShapeOverride::cases)
	).apply(instance, (blocks, selection, collision, body, surface, randomOffset, clientSelections, cases) -> new BlockShapeOverride(
		blocks, Optional.empty(), selection, collision, body, surface, randomOffset, clientSelections, cases, List.of()
	))), BlockShapeOverride::checkShapeFile);
	/**
	 * The format of outline files.
	 */
	public static final Codec<BlockShapeOverride> OUTLINE_CODEC = FormatCodecs.checked(RecordCodecBuilder.<BlockShapeOverride>create(instance -> instance.group(
		SHAPE_BLOCKS.fieldOf("blocks").forGetter(BlockShapeOverride::blocks),
		SHAPE.optionalFieldOf("shape").forGetter(BlockShapeOverride::shapeDefinition),
		OUTLINE_SELECTION.optionalFieldOf("selection").forGetter(BlockShapeOverride::selectionDefinition),
		Codec.BOOL.optionalFieldOf("random_offset").forGetter(BlockShapeOverride::randomOffset),
		OUTLINE_CASE.listOf().optionalFieldOf("cases", List.of()).forGetter(BlockShapeOverride::cases),
		CONNECTION.listOf().optionalFieldOf("connect", List.of()).forGetter(BlockShapeOverride::connections)
	).apply(instance, (blocks, shape, selection, randomOffset, cases, connections) -> new BlockShapeOverride(
		blocks, shape, selection, Optional.empty(), Optional.empty(), Optional.empty(), randomOffset, Optional.empty(), cases, connections
	))), BlockShapeOverride::checkOutlineFile);

	public BlockShapeOverride {
		cases = List.copyOf(cases);
		connections = List.copyOf(connections);
	}

	public static BlockShapeOverride of(BlockList blocks) {
		return new BlockShapeOverride(
			blocks, Optional.empty(), Optional.empty(), Optional.empty(), Optional.empty(), Optional.empty(), Optional.empty(), Optional.empty(), List.of(), List.of()
		);
	}

	public BlockShapeOverride shape(ShapeDefinition shape) {
		return new BlockShapeOverride(
			this.blocks, Optional.of(shape), this.selectionDefinition, this.collisionDefinition, this.bodyDefinition, this.surfaceDefinition,
			this.randomOffset, this.clientSelections, this.cases, this.connections
		);
	}

	public BlockShapeOverride selection(ShapeDefinition selection) {
		return new BlockShapeOverride(
			this.blocks, this.shapeDefinition, Optional.of(selection), this.collisionDefinition, this.bodyDefinition, this.surfaceDefinition,
			this.randomOffset, this.clientSelections, this.cases, this.connections
		);
	}

	public BlockShapeOverride collision(ShapeDefinition collision) {
		return new BlockShapeOverride(
			this.blocks, this.shapeDefinition, this.selectionDefinition, Optional.of(collision), this.bodyDefinition, this.surfaceDefinition,
			this.randomOffset, this.clientSelections, this.cases, this.connections
		);
	}

	public BlockShapeOverride body(ShapeDefinition body) {
		return new BlockShapeOverride(
			this.blocks, this.shapeDefinition, this.selectionDefinition, this.collisionDefinition, Optional.of(body), this.surfaceDefinition,
			this.randomOffset, this.clientSelections, this.cases, this.connections
		);
	}

	public BlockShapeOverride surface(ShapeDefinition surface) {
		return new BlockShapeOverride(
			this.blocks, this.shapeDefinition, this.selectionDefinition, this.collisionDefinition, this.bodyDefinition, Optional.of(surface),
			this.randomOffset, this.clientSelections, this.cases, this.connections
		);
	}

	public BlockShapeOverride randomOffset(boolean randomOffset) {
		return new BlockShapeOverride(
			this.blocks, this.shapeDefinition, this.selectionDefinition, this.collisionDefinition, this.bodyDefinition, this.surfaceDefinition,
			Optional.of(randomOffset), this.clientSelections, this.cases, this.connections
		);
	}

	public BlockShapeOverride clientSelections(boolean clientSelections) {
		return new BlockShapeOverride(
			this.blocks, this.shapeDefinition, this.selectionDefinition, this.collisionDefinition, this.bodyDefinition, this.surfaceDefinition,
			this.randomOffset, Optional.of(clientSelections), this.cases, this.connections
		);
	}

	public BlockShapeOverride with(Case shapeCase) {
		final List<Case> cases = new ArrayList<>(this.cases);
		cases.add(shapeCase);
		return new BlockShapeOverride(
			this.blocks, this.shapeDefinition, this.selectionDefinition, this.collisionDefinition, this.bodyDefinition, this.surfaceDefinition,
			this.randomOffset, this.clientSelections, cases, this.connections
		);
	}

	public BlockShapeOverride connect(Connection connection) {
		final List<Connection> connections = new ArrayList<>(this.connections);
		connections.add(connection);
		return new BlockShapeOverride(
			this.blocks, this.shapeDefinition, this.selectionDefinition, this.collisionDefinition, this.bodyDefinition, this.surfaceDefinition,
			this.randomOffset, this.clientSelections, this.cases, connections
		);
	}

	public Optional<ShapeDefinition> shapeFor(BlockState state) {
		return this.pick(state, Case::shapeDefinition, this.shapeDefinition);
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

	private <T> Optional<T> pick(BlockState state, Function<Case, Optional<T>> value, Optional<T> own) {
		for (Case entry : this.cases) {
			final Optional<T> picked = value.apply(entry);
			if (picked.isPresent() && entry.matches(state)) return picked;
		}
		return own;
	}

	private static DataResult<ShapeDefinition> checkShape(ShapeDefinition definition) {
		if (definition.refersTo(TypedShapeDefinition.Type.SAME)) return DataResult.error(() -> "\"same\" is only for the selection of outline files");
		return DataResult.success(definition);
	}

	private static DataResult<ShapeDefinition> checkSelection(ShapeDefinition definition) {
		if (definition.refersTo(TypedShapeDefinition.Type.SELECTION)) return DataResult.error(() -> "A selection can't be made of the selection itself");
		return checkShape(definition);
	}

	private static DataResult<Case> checkShapeCase(Case entry) {
		if (entry.shapeDefinition().isPresent()) return DataResult.error(() -> "A shape file's case has no \"shape\"");
		if (entry.selectionDefinition().isPresent()
			|| entry.collisionDefinition().isPresent()
			|| entry.bodyDefinition().isPresent()
			|| entry.surfaceDefinition().isPresent()
			|| entry.randomOffset().isPresent()
		) {
			return DataResult.success(entry);
		}
		return DataResult.error(() -> "A case needs a \"selection\", \"collision\", \"body\", \"surface\" or \"random_offset\"");
	}

	private static DataResult<Case> checkOutlineCase(Case entry) {
		if (entry.collisionDefinition().isPresent() || entry.bodyDefinition().isPresent() || entry.surfaceDefinition().isPresent()) {
			return DataResult.error(() -> "An outline file's case has no \"collision\", \"body\" or \"surface\"");
		}
		if (entry.shapeDefinition().isPresent() || entry.selectionDefinition().isPresent() || entry.randomOffset().isPresent()) {
			return DataResult.success(entry);
		}
		return DataResult.error(() -> "A case needs a \"shape\", \"selection\" or \"random_offset\"");
	}

	private static DataResult<BlockShapeOverride> checkShapeFile(BlockShapeOverride file) {
		if (file.shapeDefinition.isPresent() || !file.connections.isEmpty()) {
			return DataResult.error(() -> "A shape file has no \"shape\" or \"connect\"");
		}

		final boolean shaped = file.selectionDefinition.isPresent()
			|| file.collisionDefinition.isPresent()
			|| file.bodyDefinition.isPresent()
			|| file.surfaceDefinition.isPresent()
			|| !file.cases.isEmpty();
		if (!shaped && file.clientSelections.isEmpty()) {
			return DataResult.error(() -> "A shape file needs \"selection\", \"collision\", \"body\", \"surface\", \"cases\" or \"client_selections\"");
		}
		if (shaped && file.blocks.isEmpty()) {
			return DataResult.error(() -> "A shape file needs \"blocks\" unless it only sets \"client_selections\"");
		}
		return DataResult.success(file);
	}

	private static DataResult<BlockShapeOverride> checkOutlineFile(BlockShapeOverride file) {
		if (file.collisionDefinition.isPresent() || file.bodyDefinition.isPresent() || file.surfaceDefinition.isPresent() || file.clientSelections.isPresent()) {
			return DataResult.error(() -> "An outline file has no \"collision\", \"body\", \"surface\" or \"client_selections\"");
		}
		if (file.shapeDefinition.isPresent() || file.selectionDefinition.isPresent() || !file.cases.isEmpty() || !file.connections.isEmpty()) {
			return DataResult.success(file);
		}
		return DataResult.error(() -> "An outline file needs \"shape\", \"selection\", \"cases\" or \"connect\"");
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
	 * What applies to the block states matching {@code when}; the fields a file's format has no use for stay empty.
	 */
	public record Case(
		Optional<StatePropertiesPredicate> when,
		Optional<ShapeDefinition> shapeDefinition,
		Optional<ShapeDefinition> selectionDefinition,
		Optional<ShapeDefinition> collisionDefinition,
		Optional<ShapeDefinition> bodyDefinition,
		Optional<ShapeDefinition> surfaceDefinition,
		Optional<Boolean> randomOffset
	) {
		public static Case when(StatePropertiesPredicate.Builder state) {
			return new Case(
				FormatCodecs.predicate(state), Optional.empty(), Optional.empty(), Optional.empty(), Optional.empty(), Optional.empty(), Optional.empty()
			);
		}

		public Case shape(ShapeDefinition shape) {
			return new Case(
				this.when, Optional.of(shape), this.selectionDefinition, this.collisionDefinition, this.bodyDefinition, this.surfaceDefinition, this.randomOffset
			);
		}

		public Case selection(ShapeDefinition selection) {
			return new Case(
				this.when, this.shapeDefinition, Optional.of(selection), this.collisionDefinition, this.bodyDefinition, this.surfaceDefinition, this.randomOffset
			);
		}

		public Case collision(ShapeDefinition collision) {
			return new Case(
				this.when, this.shapeDefinition, this.selectionDefinition, Optional.of(collision), this.bodyDefinition, this.surfaceDefinition, this.randomOffset
			);
		}

		public Case body(ShapeDefinition body) {
			return new Case(
				this.when, this.shapeDefinition, this.selectionDefinition, this.collisionDefinition, Optional.of(body), this.surfaceDefinition, this.randomOffset
			);
		}

		public Case surface(ShapeDefinition surface) {
			return new Case(
				this.when, this.shapeDefinition, this.selectionDefinition, this.collisionDefinition, this.bodyDefinition, Optional.of(surface), this.randomOffset
			);
		}

		public Case randomOffset(boolean randomOffset) {
			return new Case(
				this.when, this.shapeDefinition, this.selectionDefinition, this.collisionDefinition, this.bodyDefinition, this.surfaceDefinition, Optional.of(randomOffset)
			);
		}

		private boolean matches(BlockState state) {
			return this.when.isEmpty() || this.when.get().matches(state);
		}
	}

	/**
	 * Joins the block's outline with its neighbor's in a direction, when that neighbor's file connects back.
	 */
	public record Connection(Optional<StatePropertiesPredicate> when, Optional<Direction> direction, Optional<String> property, Turn turn) {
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

		@Nullable
		public Direction resolve(BlockState state) {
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

	private record Facing(String property, Turn turn) {}
}
