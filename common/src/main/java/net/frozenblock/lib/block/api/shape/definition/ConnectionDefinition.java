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

package net.frozenblock.lib.block.api.shape.definition;

import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Optional;
import net.frozenblock.lib.resource.impl.FormatCodecs;
import net.minecraft.advancements.predicates.StatePropertiesPredicate;
import net.minecraft.core.Direction;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.Property;
import org.jetbrains.annotations.Nullable;

// FIXME: could you explain the criteria for connections better? how can you define which blocks can connect to each other?
/**
 * Joins the block's outline with its neighbor's in a direction, when that neighbor's override connects back.
 */
public record ConnectionDefinition(
	Optional<StatePropertiesPredicate> when,
	Optional<Direction> direction,
	Optional<String> property,
	Turn turn
) {
	private static final String TO_KEY = "to";
	public static final Codec<ConnectionDefinition> CODEC = RecordCodecBuilder.<ConnectionDefinition>create(instance -> instance.group(
		StatePropertiesPredicate.CODEC.optionalFieldOf("when").forGetter(ConnectionDefinition::when),
		Facing.DIRECTION_OR_FACING_CODEC.fieldOf(TO_KEY).forGetter(ConnectionDefinition::target)
	).apply(instance, ConnectionDefinition::new)).validate(connection -> {
		if (connection.direction.isPresent() == connection.property.isPresent()) {
			return DataResult.error(() -> "Connections must have either a direction or a property name in field \"" + TO_KEY + "\", not none or both");
		}

		if (connection.direction.isPresent() && connection.turn != Turn.NONE) {
			return DataResult.error(() -> "Connections can only turn if using a property and not a direction");
		}

		return DataResult.success(connection);
	});

	private ConnectionDefinition(
		Optional<StatePropertiesPredicate> when,
		Either<Direction, Facing> target
	) {
		this(when, target.left(), target.right().map(Facing::property), target.right().map(Facing::turn).orElse(Turn.NONE));
	}

	public static ConnectionDefinition to(Direction direction) {
		return new ConnectionDefinition(Optional.empty(), Optional.of(direction), Optional.empty(), Turn.NONE);
	}

	public static ConnectionDefinition to(Property<Direction> property) {
		return new ConnectionDefinition(Optional.empty(), Optional.empty(), Optional.of(property.getName()), Turn.NONE);
	}

	public ConnectionDefinition turned(Turn turn) {
		return new ConnectionDefinition(this.when, this.direction, this.property, turn);
	}

	public ConnectionDefinition state(StatePropertiesPredicate.Builder state) {
		return new ConnectionDefinition(FormatCodecs.predicate(state), this.direction, this.property, this.turn);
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
			case Turn.NONE -> direction;
			case Turn.OPPOSITE -> direction.getOpposite();
			case Turn.CLOCKWISE -> direction.getAxis().isHorizontal() ? direction.getClockWise() : null;
			case Turn.COUNTER_CLOCKWISE -> direction.getAxis().isHorizontal() ? direction.getCounterClockWise() : null;
		};
	}

	private Either<Direction, Facing> target() {
		return this.direction.<Either<Direction, Facing>>map(Either::left)
			.orElseGet(() -> Either.right(new Facing(this.property.orElseThrow(), this.turn)));
	}

	private record Facing(String property, Turn turn) {
		private static final Codec<Facing> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			Codec.STRING.fieldOf("property").forGetter(Facing::property),
			Turn.CODEC.optionalFieldOf("turn", Turn.NONE).forGetter(Facing::turn)
		).apply(instance, Facing::new));
		private static final Codec<Either<Direction, Facing>> DIRECTION_OR_FACING_CODEC = Codec.either(Direction.CODEC, CODEC);
	}

	public enum Turn implements StringRepresentable {
		NONE("none"),
		OPPOSITE("opposite"),
		CLOCKWISE("clockwise"),
		COUNTER_CLOCKWISE("counter_clockwise");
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
}
