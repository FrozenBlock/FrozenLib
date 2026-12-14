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

package net.frozenblock.lib.embedding.api.family;

import com.mojang.datafixers.util.Pair;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import java.util.Optional;

import net.frozenblock.lib.embedding.api.entry.EmbedEntry;
import net.frozenblock.lib.embedding.api.family_old.EmbedEntry;
import net.frozenblock.lib.resource.impl.FormatCodecs;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.util.Util;

/**
 * The blocks an embed family grants one role: {@code true} for any block, a list of entries, or {@code {"allow": ..., "deny": ...}}.
 * Denied blocks never get the role, whatever other files grant.
 */
public record EmbedGrant(boolean any, Optional<HolderSet<EmbedEntry>> allow, Optional<HolderSet<EmbedEntry>> deny) {
	public static final EmbedGrant NONE = new EmbedGrant(false, Optional.empty(), Optional.empty());
	static final EmbedGrant ANY = new EmbedGrant(true, Optional.empty(), Optional.empty());
	private static final Codec<Boolean> TRUE = Codec.BOOL.validate(
		any -> any ? DataResult.success(true) : DataResult.error(() -> "Expected true or a list of entries, not false")
	);
	private static final Codec<EmbedGrant> ALLOW = allow(TRUE);
	private static final Codec<EmbedGrant> OBJECT = object("allow", TRUE);
	public static final Codec<EmbedGrant> CODEC = FormatCodecs.byInput(
		input -> input.asMapOpt().isSuccess() && input.get("id").result().isEmpty() ? OBJECT : ALLOW,
		grant -> grant.deny.isEmpty() ? ALLOW : OBJECT
	);

	static Codec<EmbedGrant> object(String allowKey, Codec<Boolean> any) {
		final Codec<Pair<Optional<EmbedGrant>, Optional<HolderSet<EmbedEntry>>>> fields = RecordCodecBuilder.create(instance -> instance.group(
			allow(any).optionalFieldOf(allowKey).forGetter(Pair::getFirst),
			EmbedEntry.HOLDER_SET_CODEC.optionalFieldOf("deny").forGetter(Pair::getSecond)
		).apply(instance, Pair::of));
		return FormatCodecs.checked(fields, found -> found.getFirst().isPresent() || found.getSecond().isPresent()
			? DataResult.success(found)
			: DataResult.error(() -> "A grant needs \"" + allowKey + "\" or \"deny\"")
		).xmap(
			found -> {
				final EmbedGrant allowed = found.getFirst().orElse(NONE);
				return new EmbedGrant(allowed.any, allowed.allow, found.getSecond());
			},
			grant -> Pair.of(
				Optional.of(new EmbedGrant(grant.any, grant.allow, Optional.empty())),
				grant.deny
			)
		);
	}

	private static Codec<EmbedGrant> allow(Codec<Boolean> any) {
		final Codec<EmbedGrant> all = any.xmap(value -> value ? ANY : NONE, EmbedGrant::any);
		final Codec<EmbedGrant> entries = EmbedEntry.HOLDER_SET_CODEC
			.xmap(allowed -> new EmbedGrant(false, Optional.of(allowed), Optional.empty()), EmbedGrant::allow);
		return FormatCodecs.checked(
			FormatCodecs.byInput(input -> input.asBoolean().isSuccess() ? all : entries, grant -> grant.any ? all : entries),
			grant -> grant.any && !grant.allow.isEmpty()
				? DataResult.error(() -> "A grant can't be both true and a list")
				: DataResult.success(grant)
		);
	}
}
