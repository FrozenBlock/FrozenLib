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

package net.frozenblock.lib.block.client.impl.shape;

import java.util.Locale;
import net.frozenblock.lib.block.impl.shape.OrientedShape;
import net.frozenblock.lib.block.impl.shape.TurnedSlides;
import net.mehvahdjukaar.candlelight.api.ClientOnly;
import net.minecraft.client.Minecraft;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.gizmos.TextGizmo;
import net.minecraft.util.Util;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;

@ClientOnly
@ApiStatus.Internal
public final class CollisionDebug implements TurnedSlides.Watcher {
	private static final int TURNED = 0xFFFF9A1F;
	private static final int OWN_BOX = 0xFF35E1FF;
	private static final int MOVE_BOX = 0x8035E1FF;
	private static final int ASKED = 0xFFFFFFFF;
	private static final int VANILLA = 0xFF8C8C8C;
	private static final int MADE = 0xFF4CFF4C;
	private static final int ALIGNED_FACE = 0xFFFF4040;
	private static final int TURNED_SIDE = 0xFFFF9A1F;
	private static final int STEEP_FACE = 0xFF4DA6FF;
	private static final int SET_SQUARE = 0xFFB4F6FF;
	private static final double SCALE = 4D;
	private static final long SHOWN = 4_000_000_000L;
	private static final long WATCHED = 1_000_000_000L;
	private static final CollisionDebug INSTANCE = new CollisionDebug();
	private volatile long drawn;
	@Nullable private volatile Move last;

	private CollisionDebug() {}

	@Override
	public void moved(Entity entity, AABB box, Vec3 movement, Vec3 vanilla, Vec3 moved, double[] met, double @Nullable [] contacts, boolean slipping) {
		final long now = Util.getNanos();
		if (now - this.drawn > WATCHED) {
			TurnedSlides.watch(null);
			return;
		}
		if (entity != Minecraft.getInstance().getCameraEntity()) return;
		this.last = new Move(now, box, movement, vanilla, moved, contacts == null ? new double[1] : contacts.clone(), slipping);
	}

	public static void drawTurned(OrientedShape shape) {
		shape.forAllEdges((x1, y1, z1, x2, y2, z2) -> Gizmos.line(new Vec3(x1, y1, z1), new Vec3(x2, y2, z2), TURNED, 2.5F).setAlwaysOnTop());
	}

	public static void drawMoves() {
		final long now = Util.getNanos();
		INSTANCE.drawn = now;
		TurnedSlides.watch(INSTANCE);
		final Entity camera = Minecraft.getInstance().getCameraEntity();
		if (camera == null) return;
		Gizmos.cuboid(camera.getBoundingBox(), GizmoStyle.stroke(OWN_BOX, 2F)).setAlwaysOnTop();

		final Move move = INSTANCE.last;
		if (move == null || now - move.time > SHOWN) return;
		final AABB box = move.box;
		final Vec3 foot = new Vec3((box.minX + box.maxX) * 0.5D, box.minY + 0.02D, (box.minZ + box.maxZ) * 0.5D);
		Gizmos.cuboid(box, GizmoStyle.stroke(MOVE_BOX, 1F)).setAlwaysOnTop();
		arrow(foot, move.asked, ASKED);
		arrow(foot.add(0D, 0.04D, 0D), move.vanilla, VANILLA);
		arrow(foot.add(0D, 0.08D, 0D), move.made, MADE);

		final double[] contacts = move.contacts;
		for (int i = 0, count = (int) contacts[0]; i < count; i++) {
			final int at = 1 + i * 7;
			final Vec3 from = new Vec3(contacts[at], contacts[at + 1] + 0.15D, contacts[at + 2]);
			final int kind = (int) contacts[at + 6];
			final int color = kind == 0 ? ALIGNED_FACE : kind == 1 ? TURNED_SIDE : STEEP_FACE;
			Gizmos.arrow(from, from.add(contacts[at + 3] * 0.6D, contacts[at + 4] * 0.6D, contacts[at + 5] * 0.6D), color, 3F).setAlwaysOnTop();
			if (kind != 0) setSquare(box, contacts[at], contacts[at + 1], contacts[at + 2], contacts[at + 3], contacts[at + 5]);
		}

		final Vec3 look = camera.getLookAngle();
		final double flat = Math.sqrt(look.x * look.x + look.z * look.z);
		final Vec3 ahead = flat < 1.0E-4D ? Vec3.ZERO : new Vec3(look.x / flat, 0D, look.z / flat);
		final Vec3 label = camera.position().add(ahead.scale(1.4D)).add(0D, 1.1D, 0D);
		final String text = String.format(
			Locale.ROOT, "asked %.3f   vanilla %.3f   moved %.3f   faces met %d%s", across(move.asked), across(move.vanilla), across(move.made), (int) contacts[0],
			move.slipping ? String.format(Locale.ROOT, "   slipping %.3f down", -move.made.y) : ""
		);
		Gizmos.billboardText(text, label, TextGizmo.Style.forColorAndCentered(0xFFFFFFFF).withScale(0.18F)).setAlwaysOnTop();
	}

	private static void setSquare(AABB box, double x, double y, double z, double normalX, double normalZ) {
		final double length = Math.sqrt(normalX * normalX + normalZ * normalZ);
		if (length < 1.0E-6D) return;

		final double half = Math.min(box.maxX - box.minX, box.maxZ - box.minZ) * 0.5D;
		final double alongX = normalX / length * half;
		final double alongZ = normalZ / length * half;
		final double height = box.maxY - box.minY;
		final Vec3[] corners = new Vec3[8];

		for (int corner = 0; corner < 8; corner++) {
			final double first = (corner & 1) == 0 ? -1D : 1D;
			final double second = (corner & 2) == 0 ? -1D : 1D;
			corners[corner] = new Vec3(x + alongX * first - alongZ * second, y + ((corner & 4) == 0 ? 0D : height), z + alongZ * first + alongX * second);
		}

		for (int corner = 0; corner < 8; corner++) {
			for (int bit = 1; bit < 8; bit <<= 1) {
				if ((corner & bit) == 0) Gizmos.line(corners[corner], corners[corner | bit], SET_SQUARE, 2F).setAlwaysOnTop();
			}
		}
	}

	private static void arrow(Vec3 foot, Vec3 move, int color) {
		final Vec3 level = new Vec3(move.x, 0D, move.z);
		if (level.lengthSqr() < 1.0E-10D) return;

		Gizmos.arrow(foot, foot.add(level.scale(SCALE)), color, 2.5F).setAlwaysOnTop();
	}

	private static double across(Vec3 move) {
		return Math.sqrt(move.x * move.x + move.z * move.z);
	}

	private record Move(long time, AABB box, Vec3 asked, Vec3 vanilla, Vec3 made, double[] contacts, boolean slipping) {}
}
