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

package net.frozenblock.lib.embedding.api.family_old;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import net.frozenblock.lib.resource.impl.FormatCodecs;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;

/**
 * A block, {@code #tag}, {@code @family} or {@code $selector} named by an embed family file. A file is skipped when one of its
 * required entries doesn't exist.
 */
public record EmbedEntry(Type type, String value, boolean required) {
	private static final Codec<EmbedEntry> TEXT = Codec.STRING.comapFlatMap(EmbedEntry::read, EmbedEntry::describe);
	private static final Codec<EmbedEntry> OBJECT = RecordCodecBuilder.create(instance -> instance.group(
		TEXT.fieldOf("id").forGetter(entry -> entry),
		Codec.BOOL.optionalFieldOf("required", true).forGetter(EmbedEntry::required)
	).apply(instance, (entry, required) -> new EmbedEntry(entry.type, entry.value, required)));
	public static final Codec<EmbedEntry> CODEC = FormatCodecs.byInput(
		input -> input.asMapOpt().isSuccess() ? OBJECT : TEXT,
		entry -> entry.required ? TEXT : OBJECT
	);
	public static final Codec<List<EmbedEntry>> LIST = FormatCodecs.listOrSingle(CODEC);

	public static EmbedEntry block(Block block) {
		return block(BuiltInRegistries.BLOCK.getResourceKey(block).orElseThrow(() -> new IllegalArgumentException(block + " is not registered")));
	}

	public static EmbedEntry block(ResourceKey<Block> block) {
		return new EmbedEntry(Type.BLOCK, block.identifier().toString(), true);
	}

	public static EmbedEntry tag(TagKey<Block> tag) {
		return new EmbedEntry(Type.TAG, tag.location().toString(), true);
	}

	public static EmbedEntry family(Identifier family) {
		return new EmbedEntry(Type.FAMILY, family.toString(), true);
	}

	/**
	 * @param name A selector registered with {@link net.frozenblock.lib.embedding.api.EmbedSelectors EmbedSelectors}.
	 */
	public static EmbedEntry selector(String name) {
		return new EmbedEntry(Type.SELECTOR, name, true);
	}

	/**
	 * @return this entry, skipped without a problem when what it names doesn't exist
	 */
	public EmbedEntry optional() {
		return new EmbedEntry(this.type, this.value, false);
	}

	public Identifier id() {
		return Identifier.parse(this.value);
	}

	public String describe() {
		return this.type.prefix + this.value;
	}

	private static DataResult<EmbedEntry> read(String text) {
		final Type type = Type.of(text);
		final String value = text.substring(type.prefix.length());
		if (type == Type.SELECTOR) return DataResult.success(new EmbedEntry(type, value, true));
		return Identifier.read(value).map(id -> new EmbedEntry(type, id.toString(), true));
	}

	public enum Type {
		BLOCK(""),
		TAG("#"),
		FAMILY("@"),
		SELECTOR("$");
		private final String prefix;

		Type(String prefix) {
			this.prefix = prefix;
		}

		private static Type of(String text) {
			for (Type type : values()) if (type != BLOCK && text.startsWith(type.prefix)) return type;
			return BLOCK;
		}
	}
}
