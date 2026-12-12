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

package net.frozenblock.lib.embedding.impl.command;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import java.util.ArrayList;
import java.util.List;
import lombok.experimental.UtilityClass;
import net.frozenblock.lib.embedding.api.Embed;
import net.frozenblock.lib.embedding.api.EmbedRole;
import net.frozenblock.lib.embedding.api.EmbeddedFluids;
import net.frozenblock.lib.embedding.impl.CellPartRules;
import net.frozenblock.lib.embedding.impl.EmbedRulesImpl;
import net.frozenblock.lib.embedding.impl.EmbeddedBlocksImpl;
import net.frozenblock.lib.embedding.impl.fluid.LoggedFluidReactions;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import org.jetbrains.annotations.ApiStatus;

@ApiStatus.Internal
@UtilityClass
public final class EmbedCommand {
	private static final int SHOWN_PROBLEMS = 20;

	public static LiteralArgumentBuilder<CommandSourceStack> buildSubCommand() {
		return Commands.literal("embed")
			.then(Commands.literal("explain")
				.then(Commands.argument("pos", BlockPosArgument.blockPos())
					.executes(context -> explain(context.getSource(), BlockPosArgument.getLoadedBlockPos(context, "pos")))))
			.then(Commands.literal("problems").executes(context -> problems(context.getSource())));
	}

	private static int explain(CommandSourceStack source, BlockPos pos) {
		final ServerLevel level = source.getLevel();
		final List<String> lines = new ArrayList<>();
		lines.add("Tile " + pos.getX() + " " + pos.getY() + " " + pos.getZ());

		final BlockState encased = EmbeddedBlocksImpl.encased(level, pos);
		final BlockState host = level.getBlockState(pos);
		lines.add((encased != null ? "Casing: " : "Host: ") + host);
		lines.addAll(EmbedRulesImpl.describe(host));
		if (encased != null) {
			lines.add("Encased: " + encased);
			lines.addAll(EmbedRulesImpl.describe(encased));
		}

		final FluidState fluid = EmbeddedFluids.getLogged(level, pos);
		if (!fluid.isEmpty()) {
			lines.add("Embedded fluid: " + fluid.getType().builtInRegistryHolder().key().identifier() + " (" + EmbedRulesImpl.logMode(host, fluid.getType()) + ")");
		}

		final List<Embed> parts = EmbeddedBlocksImpl.get(level, pos);
		final Embed top = CellPartRules.top(host, parts);
		for (Embed part : parts) {
			final EmbedRole role = role(part);
			final BlockState against = role == EmbedRole.ON_TOP ? support(host, parts, part) : host;
			lines.add("Embed (" + role.getSerializedName() + "): " + part.state());
			lines.add("  " + EmbedRulesImpl.grant(part.state(), against, role));
			if (part.equals(top)) lines.add("  it is the topmost member");
		}
		final FluidState held = level.getFluidState(pos);
		if (!held.isEmpty()) {
			final boolean converts = LoggedFluidReactions.mayConvert(level, pos, host, held.getType());
			lines.add("Its " + held.getType().builtInRegistryHolder().key().identifier() + " freezes, hardens or quenches with the block kept inside: " + (converts ? "yes" : "no"));
		}

		for (String line : lines) source.sendSuccess(() -> Component.literal(line), false);
		return parts.size() + 1;
	}

	private static int problems(CommandSourceStack source) {
		final List<String> problems = EmbedRulesImpl.problems();
		if (problems.isEmpty()) {
			source.sendSuccess(() -> Component.literal("Embed families loaded with no problems"), false);
			return 0;
		}
		source.sendSuccess(() -> Component.literal("Embed families: " + problems.size() + " problem(s)"), false);
		for (int i = 0; i < Math.min(SHOWN_PROBLEMS, problems.size()); i++) {
			final String problem = problems.get(i);
			source.sendSuccess(() -> Component.literal("- " + problem), false);
		}
		if (problems.size() > SHOWN_PROBLEMS) source.sendSuccess(() -> Component.literal("(the rest are in the server log)"), false);
		return problems.size();
	}

	private static EmbedRole role(Embed part) {
		if (CellPartRules.isAttached(part)) return EmbedRole.ON_SIDE;
		if (CellPartRules.isResting(part)) return EmbedRole.ON_TOP;
		if (CellPartRules.isHanging(part)) return EmbedRole.UNDER;
		if (CellPartRules.isLayer(part)) return EmbedRole.LAYER;
		return EmbedRole.INSIDE;
	}

	private static BlockState support(BlockState host, List<Embed> parts, Embed part) {
		BlockState support = host;
		double height = 0D;
		for (Embed other : parts) {
			if (other == part || !CellPartRules.isResting(other)) continue;

			if (other.offset().y < part.offset().y && other.offset().y > height) {
				height = other.offset().y;
				support = other.state();
			}
		}

		return support;
	}
}
