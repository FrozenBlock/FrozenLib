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

package net.frozenblock.lib.embedding.impl.mod_compat;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import lombok.experimental.UtilityClass;
import net.frozenblock.lib.FrozenLibEarlyConstants;
import net.frozenblock.lib.platform.ModLoader;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;
import org.objectweb.asm.Handle;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.InvokeDynamicInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.spongepowered.asm.mixin.MixinEnvironment;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;
import org.spongepowered.asm.mixin.transformer.IMixinTransformer;
import org.spongepowered.asm.mixin.transformer.ext.Extensions;
import org.spongepowered.asm.mixin.transformer.ext.IExtension;
import org.spongepowered.asm.mixin.transformer.ext.ITargetClassContext;

// As this is used in a mixin plugin, just remember we CANNOT reference or import ANY Mojang/Minecraft-related classes.
// TODO: could we have some comments on what's happening here?
@ApiStatus.Internal
@UtilityClass
public final class CompatHooks {
	private static final Set<String> INJECTORS = Set.of(
		"Lorg/spongepowered/asm/mixin/injection/Inject;",
		"Lorg/spongepowered/asm/mixin/injection/Redirect;",
		"Lorg/spongepowered/asm/mixin/injection/ModifyVariable;",
		"Lorg/spongepowered/asm/mixin/injection/ModifyArg;",
		"Lorg/spongepowered/asm/mixin/injection/ModifyArgs;",
		"Lorg/spongepowered/asm/mixin/injection/ModifyConstant;",
		"Lcom/llamalad7/mixinextras/injector/wrapoperation/WrapOperation;",
		"Lcom/llamalad7/mixinextras/injector/wrapmethod/WrapMethod;",
		"Lcom/llamalad7/mixinextras/injector/ModifyExpressionValue;",
		"Lcom/llamalad7/mixinextras/injector/ModifyReturnValue;",
		"Lcom/llamalad7/mixinextras/injector/ModifyReceiver;",
		"Lcom/llamalad7/mixinextras/injector/WrapWithCondition;",
		"Lcom/llamalad7/mixinextras/injector/v2/WrapWithCondition;"
	);
	private static final Set<String> REPORTED = ConcurrentHashMap.newKeySet();
	private static final Map<String, List<Late>> LATE = new ConcurrentHashMap<>();
	private static final IExtension LATE_CHECK = new LateCheck();
	@Nullable private static LateHooks lateHooks;
	private static boolean lookedUp;

	public static void checkTarget(String mod, String targetClassName) {
		final String file = targetClassName.replace('.', '/') + ".class";
		if (CompatHooks.class.getClassLoader().getResource(file) != null) return;
		report(mod, "has no class " + targetClassName.replace('/', '.') + " to hook");
	}

	public static void checkApplied(String mod, String targetClassName, ClassNode target, IMixinInfo mixin) {
		final ClassNode source;
		try {
			source = mixin.getClassNode(0);
		} catch (RuntimeException exception) {
			return;
		}
		for (MethodNode handler : source.methods) {
			final AnnotationNode injector = injector(handler);
			if (injector == null || called(target, handler.name)) continue;
			final Late late = new Late(mod, simpleName(mixin.getClassName()), handler.name);
			if (!targetsPresent(target, injector)) {
				late.report(targetClassName);
			} else if (checkLast()) {
				LATE.computeIfAbsent(target.name, key -> new CopyOnWriteArrayList<>()).add(late);
			}
		}
	}

	private static synchronized boolean checkLast() {
		if (!lookedUp) {
			lookedUp = true;
			lateHooks = LateHooks.find();
		}
		return lateHooks != null && lateHooks.runLast();
	}

	private static @Nullable AnnotationNode injector(MethodNode method) {
		final AnnotationNode visible = injector(method.visibleAnnotations);
		return visible != null ? visible : injector(method.invisibleAnnotations);
	}

	private static @Nullable AnnotationNode injector(@Nullable List<AnnotationNode> annotations) {
		if (annotations == null) return null;

		for (AnnotationNode annotation : annotations) {
			final AnnotationNode injector = unwrap(annotation);
			if (injector != null) return injector;
		}

		return null;
	}

	private static @Nullable AnnotationNode unwrap(AnnotationNode annotation) {
		if (INJECTORS.contains(annotation.desc)) return annotation;
		return value(annotation, "original") instanceof AnnotationNode original ? unwrap(original) : null;
	}

	private static boolean targetsPresent(ClassNode target, AnnotationNode injector) {
		final List<Object> ats = list(value(injector, "at"));
		for (Object selector : list(value(injector, "method"))) {
			if (!(selector instanceof String text)) continue;

			for (MethodNode method : target.methods) {
				if (!selects(method.name, method.desc, member(text), '(')) continue;
				if (ats.isEmpty()) return true;

				for (Object at : ats) {
					if (at instanceof AnnotationNode node && present(method, node)) return true;
				}
			}
		}

		return false;
	}

	private static boolean present(MethodNode method, AnnotationNode at) {
		final Object kind = value(at, "value");
		final Object target = value(at, "target");
		if (!(target instanceof String text) || !(kind instanceof String type)) return true;

		final boolean invoke = type.equals("INVOKE") || type.equals("INVOKE_ASSIGN");
		final boolean field = type.equals("FIELD");
		if (!invoke && !field) return true;

		final String member = member(text);
		for (AbstractInsnNode instruction = method.instructions.getFirst(); instruction != null; instruction = instruction.getNext()) {
			if (invoke && instruction instanceof MethodInsnNode call && selects(call.name, call.desc, member, '(')) return true;
			if (field && instruction instanceof FieldInsnNode access && selects(access.name, ':' + access.desc, member, ':')) return true;
		}

		return false;
	}

	private static String member(String selector) {
		final int paren = selector.indexOf('(');
		final int colon = selector.indexOf(':');
		final int end = paren >= 0 ? paren : colon >= 0 ? colon : selector.length();
		return selector.substring(Math.max(selector.lastIndexOf(';', end), selector.lastIndexOf('.', end)) + 1);
	}

	private static boolean selects(String name, String desc, String member, char split) {
		// FIXME: is this a good implementation? * can also be appended to the ends of method names to select multiple methods with the same name.
		if (member.indexOf('*') >= 0) return true;

		final int at = member.indexOf(split);
		return at < 0 ? name.equals(member) : name.equals(member.substring(0, at)) && desc.equals(member.substring(at));
	}

	private static @Nullable Object value(AnnotationNode annotation, String key) {
		if (annotation.values == null) return null;

		for (int i = 0; i + 1 < annotation.values.size(); i += 2) {
			if (key.equals(annotation.values.get(i))) return annotation.values.get(i + 1);
		}
		return null;
	}

	private static List<Object> list(@Nullable Object value) {
		if (value == null) return List.of();
		if (value instanceof List<?> values) return List.copyOf(values);
		return List.of(value);
	}

	private static boolean called(ClassNode target, String handler) {
		for (MethodNode method : target.methods) {
			if (partOf(method.name, handler)) continue;
			for (AbstractInsnNode instruction = method.instructions.getFirst(); instruction != null; instruction = instruction.getNext()) {
				if (instruction instanceof MethodInsnNode call && call.owner.equals(target.name) && partOf(call.name, handler)) return true;
				if (instruction instanceof InvokeDynamicInsnNode dynamic && references(dynamic, target.name, handler)) return true;
			}
		}

		return false;
	}

	private static boolean references(InvokeDynamicInsnNode dynamic, String owner, String handler) {
		if (dynamic.bsmArgs == null) return false;
		for (Object argument : dynamic.bsmArgs) {
			if (argument instanceof Handle reference && reference.getOwner().equals(owner) && partOf(reference.getName(), handler)) return true;
		}
		return false;
	}

	private static boolean partOf(String method, String handler) {
		return method.equals(handler) || method.endsWith('$' + handler) || method.contains('$' + handler + '$');
	}

	private static String simpleName(String className) {
		return className.substring(className.lastIndexOf('.') + 1);
	}

	private static void report(String mod, String problem) {
		if (!REPORTED.add(mod + ' ' + problem)) return;
		FrozenLibEarlyConstants.LOGGER.warn("FrozenLib embedding: {} {} {}. Embedding may not work fully with this version.", mod, version(mod), problem);
	}

	private static String version(String mod) {
		try {
			return ModLoader.getModById(mod).map(ModLoader.ModEntry::getVersion).orElse("");
		} catch (RuntimeException | LinkageError exception) {
			return "";
		}
	}

	private record Late(String mod, String mixin, String handler) {
		private void report(String targetClassName) {
			CompatHooks.report(
				this.mod,
				"gave " + this.mixin + "." + this.handler + " nothing to hook in " + targetClassName.replace('/', '.')
			);
		}
	}

	private record LateHooks(Extensions extensions, Field all, Field active) {
		private static @Nullable LateHooks find() {
			try {
				final Field all = Extensions.class.getDeclaredField("extensions");
				all.setAccessible(true);
				final Field active = Extensions.class.getDeclaredField("activeExtensions");
				active.setAccessible(true);
				final Object transformer = MixinEnvironment.getDefaultEnvironment().getActiveTransformer();
				return new LateHooks((Extensions) ((IMixinTransformer) transformer).getExtensions(), all, active);
			} catch (ReflectiveOperationException | RuntimeException | LinkageError exception) {
				FrozenLibEarlyConstants.LOGGER.debug("FrozenLib embedding: could not check late hooks", exception);
				return null;
			}
		}

		@SuppressWarnings("unchecked")
		private boolean runLast() {
			try {
				final List<IExtension> active = (List<IExtension>) this.active.get(this.extensions);
				if (!active.isEmpty() && active.getLast() == LATE_CHECK) return true;

				final List<IExtension> all = (List<IExtension>) this.all.get(this.extensions);
				all.remove(LATE_CHECK);
				all.add(LATE_CHECK);
				final List<IExtension> reordered = new ArrayList<>(active);
				reordered.remove(LATE_CHECK);
				reordered.add(LATE_CHECK);
				this.active.set(this.extensions, Collections.unmodifiableList(reordered));
				return true;
			} catch (ReflectiveOperationException | RuntimeException exception) {
				FrozenLibEarlyConstants.LOGGER.debug("FrozenLib embedding: could not check late hooks", exception);
				return false;
			}
		}
	}

	private static final class LateCheck implements IExtension {
		@Override
		public boolean checkActive(MixinEnvironment environment) {
			return true;
		}

		@Override
		public void preApply(ITargetClassContext context) {}

		@Override
		public void postApply(ITargetClassContext context) {
			final ClassNode target = context.getClassNode();
			final List<Late> pending = LATE.remove(target.name);
			if (pending == null) return;
			for (Late late : pending) {
				if (!called(target, late.handler())) late.report(target.name);
			}
		}

		@Override
		public void export(MixinEnvironment environment, String name, boolean force, ClassNode classNode) {}
	}
}
