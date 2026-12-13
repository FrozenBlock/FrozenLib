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

package net.frozenblock.lib.block.impl.shape;

import it.unimi.dsi.fastutil.doubles.DoubleList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;
import lombok.experimental.UtilityClass;
import net.frozenblock.lib.embedding.impl.EmbedThreadLocal;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;

/**
 * Moves entities against turned boxes as vanilla moves them against its own boxes, with the entity's box turned to face each turned
 * box. Faces steeper than 45 degrees can't be stood on; entities slide down them.
 */
@ApiStatus.Internal
@UtilityClass
public final class TurnedSlides {
	private static final EmbedThreadLocal<Motion> MOTION = EmbedThreadLocal.withInitial(Motion::new);
	private static final AtomicLong MARKS = new AtomicLong();
	private static final double SPARE = Math.sqrt(2D) - 1D;
	private static final double SKIN = 1.0E-7D;
	private static final double SETTLED = 1.0E-9D;
	private static final double STEEP = Math.sqrt(0.5D);
	private static final double PROBE = 1.0E-3D;
	private static final double DESCENT = 0.0625D;
	private static final int DESCENTS = 64;
	private static final int SLIDES = 4;
	private static final int SIDE = 0;
	private static final int SLIP = 1;
	private static final int MET = 4;
	private static final int ALIGNED = 0;
	private static final int TURNED = 1;
	private static final int STEEP_FACE = 2;
	private static final int CONTACT = 7;
	private static final int FACE = 4;
	private static final int FACES = 8;
	private static final int FOUND = 16;
	private static final int PLANES = 8;
	private static final int RECORDS = PLANES + SLIDES;
	private static final int HEIGHTS = 32;
	@Nullable private static volatile Watcher watcher;

	public static void watch(@Nullable Watcher watcher) {
		TurnedSlides.watcher = watcher;
	}

	static Motion motion() {
		return MOTION.get();
	}

	/**
	 * Starts an entity's move; until {@link #move}, overlap tests gather what the move may meet.
	 */
	public static void begin(AABB box, Vec3 movement) {
		final Motion motion = MOTION.get();
		motion.limited = false;
		motion.limitedAcross = false;
		motion.tiltedBelow = false;
		motion.tilted = false;
		motion.turnedNear = false;

		if (motion.seenCount > 0) {
			Arrays.fill(motion.seen, 0, motion.seenCount, null);
			motion.seenCount = 0;
		}

		motion.mark = motion.marks + ++motion.moves;
		motion.sweptMinX = Math.min(box.minX, box.minX + movement.x);
		motion.sweptMinY = Math.min(box.minY, box.minY + movement.y);
		motion.sweptMinZ = Math.min(box.minZ, box.minZ + movement.z);
		motion.sweptMaxX = Math.max(box.maxX, box.maxX + movement.x);
		motion.sweptMaxY = Math.max(box.maxY, box.maxY + movement.y);
		motion.sweptMaxZ = Math.max(box.maxZ, box.maxZ + movement.z);
		motion.sweeping = true;
		motion.gathering = true;
		motion.reach = reach(box);
	}

	private static double reach(AABB box) {
		return SPARE * Math.min(box.maxX - box.minX, box.maxZ - box.minZ) * 0.5D;
	}

	/**
	 * Starts watching whether the overlap tests that follow meet turned boxes.
	 */
	public static void watchFooting() {
		MOTION.get().testedTurned = false;
	}

	/**
	 * Whether the entity, moved across, would drop at least {@code height} before landing, sliding down faces too steep to stand on.
	 * Replaces vanilla's answer to the sneak-edge check when turned boxes are near.
	 *
	 * @param falls vanilla's answer
	 */
	public static boolean fallsAtLeast(Entity entity, double moveX, double moveZ, double height, boolean falls) {
		final Motion motion = MOTION.get();
		if (!motion.testedTurned) return falls;

		final AABB moved = entity.getBoundingBox().move(moveX, 0D, moveZ);
		final AABB around = moved.inflate(height + SKIN, 0D, height + SKIN).expandTowards(0D, -height - SKIN, 0D);
		motion.prepare(gather(entity, around, motion));
		if (overlaps(moved, motion)) return falls;

		return descent(moved, height, motion) >= height - SKIN;
	}

	private static List<VoxelShape> gather(Entity entity, AABB around, Motion motion) {
		final boolean was = motion.gathering;
		final boolean sweeping = motion.sweeping;
		final double reached = motion.reach;
		motion.gathering = true;
		motion.sweeping = false;
		motion.reach = reach(entity.getBoundingBox());
		try {
			return Entity.collectAllColliders(entity, entity.level(), around);
		} finally {
			motion.gathering = was;
			motion.sweeping = sweeping;
			motion.reach = reached;
		}
	}

	private static double descent(AABB box, double height, Motion motion) {
		final double[] faces = motion.faces;
		final double[] planes = motion.planes;
		final double[] way = motion.way;
		AABB at = box;
		double fallen = 0D;
		for (int i = 0; i < DESCENTS && height - fallen > SKIN; i++) {
			final double drop = Math.min(height - fallen, DESCENT);
			final double probe = Math.max(drop, PROBE);
			final double fraction = first(at, 0D, -probe, 0D, motion, faces);
			if (Double.isNaN(fraction) || probe * fraction > drop) {
				at = at.move(0D, -drop, 0D);
				fallen += drop;
				continue;
			}

			at = at.move(0D, -probe * fraction, 0D);
			fallen += probe * fraction;
			if (standable(faces)) return fallen;
			int count = 0;
			for (int face = 0, found = (int) faces[0]; face < found && count < PLANES; face++, count++) {
				System.arraycopy(faces, 1 + face * FACE, planes, count * 3, 3);
			}

			way[0] = 0D;
			way[1] = -1D;
			way[2] = 0D;
			clip(way, planes, count);
			if (!(way[1] < -1.0E-6D)) return fallen;

			final double length = Math.min(height - fallen, DESCENT) / -way[1];
			final double wayX = way[0] * length;
			final double wayY = way[1] * length;
			final double wayZ = way[2] * length;
			final double slid = first(at, wayX, wayY, wayZ, motion, faces);
			final double part = Double.isNaN(slid) ? 1D : slid;
			if (part <= 0D) return fallen;

			at = at.move(wayX * part, wayY * part, wayZ * part);
			fallen -= wayY * part;
		}

		return fallen;
	}

	private static boolean overlaps(AABB box, Motion motion) {
		for (int i = 0; i < motion.turnedCount; i++) if (motion.turned[i].intersects(box)) return true;

		final double[] boxes = motion.boxes;
		for (int i = 0, end = motion.boxCount * 6; i < end; i += 6) {
			if (boxes[i] < box.maxX - SKIN && boxes[i + 3] > box.minX + SKIN && boxes[i + 1] < box.maxY - SKIN && boxes[i + 4] > box.minY + SKIN
				&& boxes[i + 2] < box.maxZ - SKIN && boxes[i + 5] > box.minZ + SKIN) {
				return true;
			}
		}

		return false;
	}

	/**
	 * @param collided the move vanilla's collisions allow
	 */
	public static Vec3 move(Entity entity, Vec3 movement, Vec3 collided) {
		final Motion motion = MOTION.get();
		motion.gathering = false;
		motion.sweeping = false;
		if (!motion.limited && !motion.turnedNear) return collided;

		final boolean tilted = motion.tilted;
		final boolean tiltedBelow = motion.tiltedBelow;
		final boolean near = motion.turnedNear;
		final boolean limitedAcross = motion.limitedAcross;
		motion.limited = false;
		motion.limitedAcross = false;
		motion.tiltedBelow = false;
		motion.tilted = false;
		motion.turnedNear = false;

		final AABB box = entity.getBoundingBox();
		final boolean across = movement.x != 0D || movement.z != 0D;
		final boolean blocked = across && (limitedAcross || near && meets(box.move(0D, collided.y, 0D), movement.x, movement.z, motion));
		final boolean landed = tiltedBelow && movement.y <= 0D && collided.y != movement.y;
		final boolean rose = tilted && movement.y <= 0D && collided.y > 0D;
		final float step = entity.maxUpStep();
		final boolean grounded = entity.onGround() || movement.y < 0D && collided.y != movement.y;
		final boolean keepsDown = tilted && grounded && movement.y <= 0D && step > 0F && (tiltedBelow || collided.y == movement.y);
		if (!blocked && !landed && !rose && !(keepsDown && (collided.x != 0D || collided.z != 0D))) return collided;

		final AABB around = around(box, movement, tilted, grounded ? Math.max(step, 0F) : 0F, keepsDown ? step : 0F);
		final List<VoxelShape> colliders = gather(entity, around, motion);
		motion.prepare(colliders);

		final Watcher watching = entity.level().isClientSide() ? watcher : null;
		final double[] faces = motion.faces;
		final double fall = movement.y < 0D && (blocked || landed || rose) ? Shapes.collide(Direction.Axis.Y, box, colliders, movement.y) : 0D;
		final boolean slips = landed && movement.y < 0D && fall != movement.y && tooSteep(box.move(0D, fall, 0D), movement.y - fall, motion, faces);
		final boolean steepStep = (landed || rose) && !slips && collided.y > fall + SKIN && tooSteep(box.move(collided), fall - collided.y, motion, faces);
		Vec3 moved = collided;
		double[] met = null;
		double[] contacts = null;
		boolean slipping = false;
		if (blocked || slips || steepStep) {
			met = motion.met;
			contacts = watching == null ? null : new double[1 + RECORDS * CONTACT];
			final boolean[] state = motion.state;
			state[0] = false;
			state[1] = false;
			final Vec3 slid = slideMove(box, movement, colliders, motion, grounded && !slips ? step : 0F, contacts, fall, slips, tilted);
			if (slips || steepStep || state[0] || across(slid) > across(collided) + 1.0E-9D) {
				moved = slid;
				slipping = state[1];
				if (entity instanceof Sliding sliding) sliding.frozenLib$slidAlong(met, slipping);
			} else {
				met[0] = 0D;
			}
		}

		final Vec3 result = keepsDown && !slips ? keepDown(box, moved, motion, step) : moved;
		if (watching != null && met != null) watching.moved(entity, box, movement, collided, result, met, contacts, slipping);

		return result;
	}

	private static boolean meets(AABB box, double moveX, double moveZ, Motion motion) {
		final OrientedShape[] seen = motion.seen;
		for (int i = 0, count = motion.seenCount; i < count; i++) {
			for (OrientedBox turned : seen[i].boxes()) {
				if (!Double.isNaN(turned.along(box, moveX, 0D, moveZ, null))) return true;
			}
		}

		return false;
	}

	private static AABB around(AABB box, Vec3 movement, boolean tilted, float up, float down) {
		final double length = Math.sqrt(movement.x * movement.x + movement.z * movement.z);
		final double unitX = length > 0D ? movement.x / length : 0D;
		final double unitZ = length > 0D ? movement.z / length : 0D;
		final double slip = tilted && movement.y < 0D ? -movement.y : 0D;
		final double lowX = (unitX <= 0D ? -length : -length * Math.abs(unitZ)) - slip;
		final double highX = (unitX >= 0D ? length : length * Math.abs(unitZ)) + slip;
		final double lowZ = (unitZ <= 0D ? -length : -length * Math.abs(unitX)) - slip;
		final double highZ = (unitZ >= 0D ? length : length * Math.abs(unitX)) + slip;
		final double below = Math.max(-movement.y, Math.min(down, length)) + PROBE;
		final double above = Math.max(movement.y, up);
		return new AABB(
			box.minX + lowX - SKIN,
			box.minY - below - SKIN,
			box.minZ + lowZ - SKIN,
			box.maxX + highX + SKIN,
			box.maxY + above + SKIN,
			box.maxZ + highZ + SKIN
		);
	}

	/**
	 * @return {@code met} copied into {@code into} if it fits, else into a new array
	 */
	public static double[] keep(double[] met, double @Nullable [] into) {
		final int length = 1 + (int) met[0] * MET;
		final double[] kept = into != null && into.length >= length ? into : new double[Math.max(length, 1 + RECORDS * MET)];
		System.arraycopy(met, 0, kept, 0, length);
		return kept;
	}

	/**
	 * Clips an entity's velocity against the faces its move met, bouncing it back by the clipped part.
	 *
	 * @param met the face count, then per face its kind and outward direction as x, y and z
	 * @return the new velocity as x, y and z, valid until the next call on this thread
	 */
	public static double[] speed(double speedX, double speedY, double speedZ, double[] met, double bounce) {
		final Motion motion = MOTION.get();
		final double[] speed = motion.speed;
		final double[] planes = motion.planes;
		final double[] sides = motion.sides;
		speed[0] = speedX;
		speed[1] = speedY;
		speed[2] = speedZ;

		int slips = 0;
		int count = 0;
		for (int i = 0, records = (int) met[0]; i < records; i++) {
			final int at = 1 + i * MET;
			if ((int) met[at] == SLIP) {
				if (slips == PLANES) continue;
				planes[slips * 3] = met[at + 1];
				planes[slips * 3 + 1] = met[at + 2];
				planes[slips * 3 + 2] = met[at + 3];
				slips++;
			} else if (count < PLANES) {
				sides[count * 2] = met[at + 1];
				sides[count * 2 + 1] = met[at + 3];
				count++;
			}
		}
		if (slips > 0) clip(speed, planes, slips);

		final double[] way = motion.way;
		way[0] = speed[0];
		way[1] = speed[2];
		if (count > 0) level(way, sides, count);

		speed[0] = way[0] + (way[0] - speedX) * bounce;
		speed[1] = speed[1] + (speed[1] - speedY) * bounce;
		speed[2] = way[1] + (way[1] - speedZ) * bounce;

		return speed;
	}

	private static void record(double[] met, int kind, double outX, double outY, double outZ) {
		final int count = (int) met[0];
		if (count >= (met.length - 1) / MET) return;

		final int at = 1 + count * MET;
		met[at] = kind;
		met[at + 1] = outX;
		met[at + 2] = outY;
		met[at + 3] = outZ;
		met[0] = count + 1;
	}

	private static void level(double[] move, double[] planes, int count) {
		if (keeps(move[0], move[1], planes, count)) return;

		double bestX = 0D;
		double bestZ = 0D;
		double best = 0D;
		for (int i = 0; i < count; i++) {
			final double outX = planes[i * 2];
			final double outZ = planes[i * 2 + 1];
			final double into = move[0] * outX + move[1] * outZ;
			if (into >= 0D) continue;

			final double x = move[0] - into * outX;
			final double z = move[1] - into * outZ;
			final double kept = x * x + z * z;
			if (kept > best && keeps(x, z, planes, count)) {
				bestX = x;
				bestZ = z;
				best = kept;
			}
		}

		move[0] = bestX;
		move[1] = bestZ;
	}

	private static boolean keeps(double x, double z, double[] planes, int count) {
		final double size = Math.sqrt(x * x + z * z);
		for (int i = 0; i < count; i++) {
			if (x * planes[i * 2] + z * planes[i * 2 + 1] < -SETTLED * size) return false;
		}

		return true;
	}

	private static boolean known(double[] planes, int count, double outX, double outZ) {
		for (int i = 0; i < count; i++) {
			if (planes[i * 2] * outX + planes[i * 2 + 1] * outZ > 1D - 1.0E-9D) return true;
		}

		return false;
	}

	private static void clip(double[] move, double[] planes, int count) {
		if (outside(move[0], move[1], move[2], planes, count)) return;

		double bestX = 0D;
		double bestY = 0D;
		double bestZ = 0D;
		double best = 0D;
		for (int i = 0; i < count; i++) {
			final double outX = planes[i * 3];
			final double outY = planes[i * 3 + 1];
			final double outZ = planes[i * 3 + 2];
			final double into = move[0] * outX + move[1] * outY + move[2] * outZ;
			if (into >= 0D) continue;

			final double x = move[0] - into * outX;
			final double y = move[1] - into * outY;
			final double z = move[2] - into * outZ;
			final double kept = x * x + y * y + z * z;
			if (kept > best && outside(x, y, z, planes, count)) {
				bestX = x;
				bestY = y;
				bestZ = z;
				best = kept;
			}
		}

		for (int i = 0; i < count; i++) {
			for (int j = i + 1; j < count; j++) {
				double lineX = planes[i * 3 + 1] * planes[j * 3 + 2] - planes[i * 3 + 2] * planes[j * 3 + 1];
				double lineY = planes[i * 3 + 2] * planes[j * 3] - planes[i * 3] * planes[j * 3 + 2];
				double lineZ = planes[i * 3] * planes[j * 3 + 1] - planes[i * 3 + 1] * planes[j * 3];
				final double length = Math.sqrt(lineX * lineX + lineY * lineY + lineZ * lineZ);
				if (length < 1.0E-9D) continue;

				lineX /= length;
				lineY /= length;
				lineZ /= length;
				final double along = move[0] * lineX + move[1] * lineY + move[2] * lineZ;
				final double x = lineX * along;
				final double y = lineY * along;
				final double z = lineZ * along;
				final double kept = along * along;
				if (kept > best && outside(x, y, z, planes, count)) {
					bestX = x;
					bestY = y;
					bestZ = z;
					best = kept;
				}
			}
		}

		move[0] = bestX;
		move[1] = bestY;
		move[2] = bestZ;
	}

	private static boolean outside(double x, double y, double z, double[] planes, int count) {
		final double size = Math.sqrt(x * x + y * y + z * z);
		for (int i = 0; i < count; i++) {
			if (x * planes[i * 3] + y * planes[i * 3 + 1] + z * planes[i * 3 + 2] < -SETTLED * size) return false;
		}
		return true;
	}

	private static Vec3 slideMove(
		AABB box,
		Vec3 movement,
		List<VoxelShape> colliders,
		Motion motion,
		float step,
		double @Nullable [] contacts,
		double fall,
		boolean slips,
		boolean tilted
	) {
		final double[] met = motion.met;
		met[0] = 0D;
		if (contacts != null) contacts[0] = 0D;

		double y = movement.y < 0D ? fall : movement.y == 0D ? 0D : Shapes.collide(Direction.Axis.Y, box, colliders, movement.y);
		AABB lifted = box.move(0D, y, 0D);
		double slipX = 0D;
		double slipZ = 0D;
		if (slips) {
			final double[] down = slip(lifted, movement.y - y, motion, met, contacts);
			slipX = down[0];
			y += down[1];
			slipZ = down[2];
			lifted = lifted.move(down[0], down[1], down[2]);
		}

		final Vec3 slid = slide(lifted, movement.x, movement.z, motion, met, contacts);
		final Vec3 moved = new Vec3(slipX + slid.x, y, slipZ + slid.z);
		if (slips || step <= 0F || across(moved) >= across(movement) - 1.0E-9D) return moved;

		final AABB from = movement.y < 0D && y != movement.y ? lifted : box;
		final double[] tried = motion.tried;
		final double[] triedContacts = contacts == null ? null : new double[contacts.length];
		final float[] heights = motion.heights;
		for (int i = 0, count = stepHeights(from, colliders, motion, step, (float) y, movement.x, movement.z); i < count; i++) {
			final double up = Shapes.collide(Direction.Axis.Y, from, colliders, heights[i]);
			tried[0] = 0D;
			if (triedContacts != null) triedContacts[0] = 0D;
			final Vec3 stepped = slide(from.move(0D, up, 0D), movement.x, movement.z, motion, tried, triedContacts);
			if (across(stepped) > across(moved) + 1.0E-9D && !(tilted && tooSteep(from.move(stepped.x, up, stepped.z), -up, motion, motion.faces))) {
				System.arraycopy(tried, 0, met, 0, met.length);
				if (contacts != null) System.arraycopy(triedContacts, 0, contacts, 0, contacts.length);
				return new Vec3(stepped.x, from.minY - box.minY + up, stepped.z);
			}
		}

		return moved;
	}

	private static double[] slip(AABB from, double rest, Motion motion, double[] met, double @Nullable [] contacts) {
		final double[] faces = motion.faces;
		final double[] planes = motion.planes;
		final double[] left = motion.left;
		final double[] done = motion.done;
		left[0] = 0D;
		left[1] = rest;
		left[2] = 0D;
		done[0] = 0D;
		done[1] = 0D;
		done[2] = 0D;
		AABB box = from;
		int count = slipAlong(planes, 0, faces, box, met, contacts);
		boolean held = false;
		for (int i = 0; i < SLIDES; i++) {
			final double asked = left[0] * left[0] + left[1] * left[1] + left[2] * left[2];
			clip(left, planes, count);
			if (left[0] * left[0] + left[1] * left[1] + left[2] * left[2] <= asked * 1.0E-12D) {
				held = true;
				break;
			}

			final double fraction = first(box, left[0], left[1], left[2], motion, faces);
			final double part = Double.isNaN(fraction) ? 1D : fraction;
			final double stepX = left[0] * part;
			final double stepY = left[1] * part;
			final double stepZ = left[2] * part;
			box = box.move(stepX, stepY, stepZ);
			done[0] += stepX;
			done[1] += stepY;
			done[2] += stepZ;
			left[0] -= stepX;
			left[1] -= stepY;
			left[2] -= stepZ;
			if (Double.isNaN(fraction)) break;
			if (standable(faces)) {
				held = true;
				break;
			}
			count = slipAlong(planes, count, faces, box, met, contacts);
			if (left[0] * left[0] + left[1] * left[1] + left[2] * left[2] < 1.0E-14D) break;
		}

		motion.state[1] = !held;
		return done;
	}

	private static int slipAlong(double[] planes, int count, double[] faces, AABB box, double[] met, double @Nullable [] contacts) {
		for (int i = 0, found = (int) faces[0]; i < found && count < PLANES; i++) {
			final int at = 1 + i * FACE;
			final double outX = faces[at];
			final double outY = faces[at + 1];
			final double outZ = faces[at + 2];
			boolean known = false;
			for (int j = 0; j < count && !known; j++) known = planes[j * 3] * outX + planes[j * 3 + 1] * outY + planes[j * 3 + 2] * outZ > 1D - 1.0E-9D;
			if (known) continue;

			planes[count * 3] = outX;
			planes[count * 3 + 1] = outY;
			planes[count * 3 + 2] = outZ;
			count++;
			record(met, SLIP, outX, outY, outZ);
			if (contacts != null) contact(contacts, box, outX, outY, outZ, faces[at + 3] != 0D ? STEEP_FACE : ALIGNED);
		}

		return count;
	}

	private static int stepHeights(AABB from, List<VoxelShape> colliders, Motion motion, float step, float skip, double moveX, double moveZ) {
		final float[] heights = motion.heights;
		int count = 0;
		for (int i = 0, size = colliders.size(); i < size; i++) {
			final DoubleList coords = colliders.get(i).getCoords(Direction.Axis.Y);
			for (int j = 0, coordCount = coords.size(); j < coordCount; j++) {
				final float height = (float) (coords.getDouble(j) - from.minY);
				if (height < 0F || height <= skip) continue;
				if (height > step) break;

				count = height(heights, count, height);
			}
		}

		for (int i = 0; i < motion.turnedCount; i++) {
			final OrientedBox box = motion.turned[i];
			for (int pass = 0, passes = box.isTurnedAndLevel() ? 2 : 1; pass < passes; pass++) {
				final double rise = box.rise(from, moveX, moveZ, pass == 0);
				if (!(rise <= step)) continue;

				float height = (float) rise;
				if (height < rise) height = Math.nextUp(height);
				if (height > step || height <= skip) continue;

				count = height(heights, count, height);
			}
		}

		Arrays.sort(heights, 0, count);
		return count;
	}

	private static int height(float[] heights, int count, float height) {
		for (int i = 0; i < count; i++) if (heights[i] == height) return count;
		if (count == heights.length) return count;

		heights[count] = height;
		return count + 1;
	}

	private static Vec3 slide(AABB from, double moveX, double moveZ, Motion motion, double[] met, double @Nullable [] contacts) {
		final double[] faces = motion.faces;
		final double[] planes = motion.sides;
		final double[] way = motion.way;
		int count = 0;
		double left = 1D;
		AABB box = from;
		double doneX = 0D;
		double doneZ = 0D;
		for (int i = 0; i < SLIDES; i++) {
			way[0] = moveX;
			way[1] = moveZ;
			level(way, planes, count);
			final double stepX = way[0] * left;
			final double stepZ = way[1] * left;
			if (stepX * stepX + stepZ * stepZ < 1.0E-14D) break;

			final double fraction = first(box, stepX, 0D, stepZ, motion, faces);
			if (Double.isNaN(fraction)) {
				doneX += stepX;
				doneZ += stepZ;
				break;
			}

			box = box.move(stepX * fraction, 0D, stepZ * fraction);
			doneX += stepX * fraction;
			doneZ += stepZ * fraction;
			left *= 1D - fraction;
			boolean added = false;
			for (int face = 0, found = (int) faces[0]; face < found; face++) {
				final int at = 1 + face * FACE;
				final double outX = faces[at];
				final double outZ = faces[at + 2];
				final double length = Math.sqrt(outX * outX + outZ * outZ);
				if (length < 1.0E-6D) continue;

				final boolean turned = faces[at + 3] != 0D;
				if (turned) motion.state[0] = true;
				if (contacts != null) contact(contacts, box, outX, faces[at + 1], outZ, turned ? TURNED : ALIGNED);
				if (count == PLANES || known(planes, count, outX / length, outZ / length)) continue;

				planes[count * 2] = outX / length;
				planes[count * 2 + 1] = outZ / length;
				count++;
				record(met, SIDE, outX / length, 0D, outZ / length);
				added = true;
			}

			if (!added) break;
		}

		return new Vec3(doneX, 0D, doneZ);
	}

	private static void contact(double[] contacts, AABB box, double normalX, double normalY, double normalZ, int kind) {
		final int count = (int) contacts[0];
		if (count >= (contacts.length - 1) / CONTACT) return;

		final int at = 1 + count * CONTACT;
		contacts[at] = (box.minX + box.maxX) * 0.5D;
		contacts[at + 1] = box.minY;
		contacts[at + 2] = (box.minZ + box.maxZ) * 0.5D;
		contacts[at + 3] = normalX;
		contacts[at + 4] = normalY;
		contacts[at + 5] = normalZ;
		contacts[at + 6] = kind;
		contacts[0] = count + 1;
	}

	private static Vec3 keepDown(AABB box, Vec3 moved, Motion motion, float step) {
		final double across = Math.sqrt(across(moved));
		if (across < 1.0E-7D) return moved;
		final double reach = Math.min(step, across);
		final double[] faces = motion.faces;
		final double fraction = first(box.move(moved), 0D, -reach, 0D, motion, faces);
		if (Double.isNaN(fraction) || fraction <= 0D || !turned(faces) || !standable(faces)) return moved;
		return moved.add(0D, -reach * fraction, 0D);
	}

	/**
	 * @return whether the box, moving down, first meets only faces too steep to stand on, which {@code faces} receives
	 */
	private static boolean tooSteep(AABB box, double down, Motion motion, double[] faces) {
		return !Double.isNaN(first(box, 0D, Math.min(down, -PROBE), 0D, motion, faces)) && !standable(faces);
	}

	private static boolean standable(double[] faces) {
		for (int i = 0, count = (int) faces[0]; i < count; i++) {
			if (faces[2 + i * FACE] >= STEEP) return true;
		}
		return false;
	}

	private static boolean turned(double[] faces) {
		for (int i = 0, count = (int) faces[0]; i < count; i++) {
			if (faces[4 + i * FACE] != 0D) return true;
		}
		return false;
	}

	/**
	 * @param faces receives the face count, then per face its outward direction as x, y and z and 1 if turned or 0
	 * @return the fraction of the move at which the box first meets a face, or NaN if none
	 */
	private static double first(AABB box, double moveX, double moveY, double moveZ, Motion motion, double[] faces) {
		final double[] found = motion.found;
		final double[] normal = motion.normal;

		int count = 0;
		for (int i = 0; i < motion.turnedCount; i++) count = found(found, count, motion.turned[i].along(box, moveX, moveY, moveZ, normal), normal, 1D);

		final double[] boxes = motion.boxes;
		for (int i = 0, end = motion.boxCount * 6; i < end; i += 6) count = found(found, count, along(box, moveX, moveY, moveZ, boxes, i, normal), normal, 0D);

		faces[0] = 0D;
		if (count == 0) return Double.NaN;

		double nearest = found[0];
		for (int i = 1; i < count; i++) nearest = Math.min(nearest, found[i * 5]);

		final double length = Math.sqrt(moveX * moveX + moveY * moveY + moveZ * moveZ);
		int kept = 0;
		for (int i = 0; i < count && kept < FACES; i++) {
			if ((found[i * 5] - nearest) * length > SKIN) continue;

			System.arraycopy(found, i * 5 + 1, faces, 1 + kept * FACE, FACE);
			kept++;
		}

		faces[0] = kept;
		return nearest;
	}

	private static int found(double[] found, int count, double fraction, double[] normal, double turned) {
		if (Double.isNaN(fraction)) return count;

		int at = count;
		if (count == FOUND) {
			at = 0;
			for (int i = 1; i < count; i++) {
				if (found[i * 5] > found[at * 5]) at = i;
			}
			if (!(fraction < found[at * 5])) return count;
		}

		found[at * 5] = fraction;
		found[at * 5 + 1] = normal[0];
		found[at * 5 + 2] = normal[1];
		found[at * 5 + 3] = normal[2];
		found[at * 5 + 4] = turned;

		return at == count ? count + 1 : count;
	}

	private static double along(AABB box, double moveX, double moveY, double moveZ, double[] target, int at, double[] normal) {
		double enter = -Double.MAX_VALUE;
		double exit = Double.MAX_VALUE;
		double touch = -Double.MAX_VALUE;
		int axis = -1;
		double sign = 0D;

		for (int i = 0; i < 3; i++) {
			final double move = i == 0 ? moveX : i == 1 ? moveY : moveZ;
			final double min = i == 0 ? box.minX : i == 1 ? box.minY : box.minZ;
			final double max = i == 0 ? box.maxX : i == 1 ? box.maxY : box.maxZ;
			final double targetMin = target[at + i];
			final double targetMax = target[at + 3 + i];
			if (move == 0D) {
				if (max - SKIN <= targetMin || min + SKIN >= targetMax) return Double.NaN;
				continue;
			}

			final double near = (move > 0D ? targetMin - max + SKIN : targetMax - min - SKIN) / move;
			if (near > enter) {
				enter = near;
				axis = i;
				sign = move > 0D ? -1D : 1D;
			}
			touch = Math.max(touch, (move > 0D ? targetMin - max : targetMax - min) / move);
			exit = Math.min(exit, (move > 0D ? targetMax - min - SKIN : targetMin - max + SKIN) / move);
			if (enter >= exit) return Double.NaN;
		}

		if (axis < 0 || enter < 0D || enter > 1D || exit <= 0D) return Double.NaN;

		normal[0] = axis == 0 ? sign : 0D;
		normal[1] = axis == 1 ? sign : 0D;
		normal[2] = axis == 2 ? sign : 0D;

		return Math.max(touch, 0D);
	}

	private static double across(Vec3 move) {
		return move.x * move.x + move.z * move.z;
	}

	public interface Sliding {
		/**
		 * @param met the faces its move met, in {@link TurnedSlides#speed}'s format; only valid during the call
		 */
		void frozenLib$slidAlong(double[] met, boolean slipping);
	}

	/**
	 * Watches the moves of entities on the client that turned boxes cut short.
	 */
	public interface Watcher {
		/**
		 * Arrays are only valid during the call.
		 *
		 * @param box the entity's box before the move
		 * @param vanilla the move vanilla's collisions allow
		 * @param met the faces met, in {@link TurnedSlides#speed}'s format
		 * @param contacts the count, then per contact the box's bottom center, the face normal and its kind: 0 axis-aligned, 1 turned, 2 too steep
		 */
		void moved(Entity entity, AABB box, Vec3 movement, Vec3 vanilla, Vec3 moved, double[] met, double[] contacts, boolean slipping);
	}

	static final class Motion {
		boolean limited;
		boolean limitedAcross;
		boolean tiltedBelow;
		double sweptMinX;
		double sweptMinY;
		double sweptMinZ;
		double sweptMaxX;
		double sweptMaxY;
		double sweptMaxZ;
		boolean sweeping;
		boolean tilted;
		boolean turnedNear;
		boolean gathering;
		double reach;
		boolean testedTurned;
		/**
		 * Identifies the current move across all threads.
		 */
		long mark;
		private final long marks = MARKS.getAndAdd(1L << 40);
		private long moves;
		OrientedShape[] seen = new OrientedShape[8];
		int seenCount;
		@Nullable private VoxelShape lastShape;
		@Nullable private AABB lastSingle;
		final double[] faces = new double[1 + FACES * FACE];
		final double[] met = new double[1 + RECORDS * MET];
		final double[] tried = new double[1 + RECORDS * MET];
		final double[] found = new double[FOUND * 5];
		final double[] normal = new double[3];
		final double[] planes = new double[PLANES * 3];
		final double[] sides = new double[PLANES * 2];
		final double[] way = new double[3];
		final double[] left = new double[3];
		final double[] done = new double[3];
		final double[] speed = new double[3];
		final float[] heights = new float[HEIGHTS];
		final boolean[] state = new boolean[2];
		double[] boxes = new double[48 * 6];
		int boxCount;
		OrientedBox[] turned = new OrientedBox[16];
		int turnedCount;
		private final Shapes.DoubleLineConsumer adder = this::add;

		void prepare(List<VoxelShape> colliders) {
			this.boxCount = 0;
			this.turnedCount = 0;
			for (final VoxelShape collider : colliders) {
				if (collider instanceof OrientedShape oriented) {
					for (OrientedBox box : oriented.boxes()) {
						if (this.turnedCount == this.turned.length) this.turned = Arrays.copyOf(this.turned, this.turnedCount * 2);
						this.turned[this.turnedCount++] = box;
					}
				} else if (!collider.isEmpty()) {
					collider.forAllBoxes(this.adder);
				}
			}
		}

		void see(OrientedShape shape, boolean turned) {
			if (turned) this.turnedNear = true;
			if (this.seenCount == this.seen.length) this.seen = Arrays.copyOf(this.seen, this.seenCount * 2);
			this.seen[this.seenCount++] = shape;
		}

		/**
		 * @return the shape's only box, or null if it has more than one
		 */
		@Nullable AABB getShapeIfSingle(VoxelShape shape) {
			if (shape != this.lastShape) {
				this.lastSingle = OrientedShape.single(shape) ? shape.bounds() : null;
				this.lastShape = shape;
			}
			return this.lastSingle;
		}

		private void add(double minX, double minY, double minZ, double maxX, double maxY, double maxZ) {
			if ((this.boxCount + 1) * 6 > this.boxes.length) this.boxes = Arrays.copyOf(this.boxes, this.boxes.length * 2);

			final int at = this.boxCount++ * 6;
			this.boxes[at] = minX;
			this.boxes[at + 1] = minY;
			this.boxes[at + 2] = minZ;
			this.boxes[at + 3] = maxX;
			this.boxes[at + 4] = maxY;
			this.boxes[at + 5] = maxZ;
		}
	}
}
