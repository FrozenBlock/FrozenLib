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

package net.frozenblock.lib.embedding.mixin.mod_compat.starlight;

import java.util.List;
import java.util.Set;
import net.frozenblock.lib.embedding.impl.mod_compat.CompatHooks;
import net.frozenblock.lib.platform.ModLoader;
import org.jetbrains.annotations.Nullable;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

public final class EmbeddingStarlightMixinPlugin implements IMixinConfigPlugin {
	private static final String STARLIGHT_MOD_ID = "scalablelux";
	private static final String MOONRISE_MOD_ID = "moonrise";

	@Override
	public void onLoad(String mixinPackage) {}

	@Override
	public @Nullable String getRefMapperConfig() {
		return null;
	}

	@Override
	public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
		final String modId = getModId(targetClassName);
		if (!ModLoader.isModLoaded(modId)) return false;

		CompatHooks.checkTarget(modId, targetClassName);
		return true;
	}

	private static String getModId(String targetClassName) {
		return targetClassName.startsWith("ca.spottedleaf.moonrise.") ? MOONRISE_MOD_ID : STARLIGHT_MOD_ID;
	}

	@Override
	public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {}

	@Override
	public @Nullable List<String> getMixins() {
		return null;
	}

	@Override
	public void preApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {}

	@Override
	public void postApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
		CompatHooks.checkApplied(getModId(targetClassName), targetClassName, targetClass, mixinInfo);
	}
}
