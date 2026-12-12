package net.frozenblock.lib.block.impl.shape.load;

import it.unimi.dsi.fastutil.objects.Reference2ObjectOpenHashMap;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import net.frozenblock.lib.block.api.shape.BlockShapeOverride;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.properties.Property;
import org.jetbrains.annotations.ApiStatus;

@ApiStatus.Internal
public record Problems(
	Map<ResourceKey<BlockShapeOverride>, ByBlock> missingProblems,
	Map<ResourceKey<BlockShapeOverride>, ByBlock> reachesTooFarProblems
) {

	public static Problems create() {
		return new Problems(new Reference2ObjectOpenHashMap<>(), new Reference2ObjectOpenHashMap<>());
	}

	public static void value(Property<?> property, String name, String value, List<String> values) {
		if (property.getValue(value).isEmpty()) values.add("value \"" + value + "\" for property \"" + name + "\"");
	}

	public static void reportReachesTooFar(ResourceKey<BlockShapeOverride> key, Block block, Set<String> far, String what, List<String> problems) {
		if (far.isEmpty()) return;
		problems.add(key.identifier() + ": " + BuiltInRegistries.BLOCK.getKey(block) + " has a " + what + " reaching more than a block past its own block in "
			+ far.size() + " state(s), such as " + far.iterator().next() + "; it is cut there");
	}

	public ByBlock missingProblemsFor(ResourceKey<BlockShapeOverride> key) {
		return this.missingProblems.computeIfAbsent(key, k -> new ByBlock(new Reference2ObjectOpenHashMap<>()));
	}

	public Consumer<String> missingProblemReporterFor(ResourceKey<BlockShapeOverride> key, Block block) {
		final List<String> missingProblems = this.missingProblemsFor(key).problemsFor(block);
		return missingProblems::add;
	}

	public ByBlock reachesTooFarProblemsFor(ResourceKey<BlockShapeOverride> key) {
		return this.reachesTooFarProblems.computeIfAbsent(key, k -> new ByBlock(new Reference2ObjectOpenHashMap<>()));
	}

	public Consumer<String> reachesTooFarReporterFor(ResourceKey<BlockShapeOverride> key, Block block) {
		final List<String> reachesTooFarProblems = this.reachesTooFarProblemsFor(key).problemsFor(block);
		return reachesTooFarProblems::add;
	}

	public record ByBlock(Map<Block, List<String>> problemsByBlock) {

		public List<String> problemsFor(Block block) {
			return this.problemsByBlock.computeIfAbsent(block, b -> new ArrayList<>());
		}

		public void report(Block block, String report) {
			this.problemsFor(block).add(report);
		}
	}
}
