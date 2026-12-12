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

package net.frozenblock.lib.embedding.impl;

import java.util.Arrays;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;
import lombok.experimental.UtilityClass;
import net.frozenblock.lib.embedding.api.Embed;
import net.frozenblock.lib.embedding.impl.view.EmbedViews;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;

@ApiStatus.Internal
@UtilityClass
public final class CellPartContext {
	private static final AtomicInteger OPEN_COUNT = new AtomicInteger();
	private static final EmbedThreadLocal<Frame> FRAME = EmbedThreadLocal.create();
	private static final int SET_FAILED = 0;
	private static final int SET_DONE = 1;
	private static final int SET_SUSPENDED = 2;
	private static final int SET_OUTSIDE = 3;

	public static boolean isOpen() {
		return OPEN_COUNT.getPlain() != 0;
	}

	public static void run(Level level, BlockPos pos, Embed part, Runnable action) {
		call(level, pos, part, () -> {
			action.run();
			return null;
		});
	}

	public static <T> T call(Level level, BlockPos pos, Embed part, Supplier<T> action) {
		return call(new Frame(level, pos.immutable(), part, true, FRAME.get()), action);
	}

	public static <T> T callProvisional(Level level, BlockPos pos, Embed part, Supplier<T> action) {
		return call(new Frame(level, pos.immutable(), part, false, FRAME.get()), action);
	}

	private static <T> T call(Frame frame, Supplier<T> action) {
		open(frame);
		try {
			return action.get();
		} finally {
			close(frame);
		}
	}

	private static void open(Frame frame) {
		FRAME.set(frame);
		OPEN_COUNT.incrementAndGet();
		EmbedViews.onOpened();
	}

	private static void close(Frame frame) {
		FRAME.set(frame.outer);
		OPEN_COUNT.decrementAndGet();
		EmbedViews.onClosed();
	}

	public static int closeLeaked() {
		int closed = 0;
		for (Frame frame = FRAME.get(); frame != null; frame = FRAME.get()) {
			close(frame);
			closed++;
		}
		return closed;
	}

	public static @Nullable Frame owner(Level level, BlockPos pos) {
		if (!isOpen()) return null;

		final Frame frame = FRAME.get();
		return frame != null && frame.own && frame.suspended == 0 && frame.level == level && frame.pos.equals(pos) ? frame : null;
	}

	public static BlockState stateAt(Level level, BlockPos pos, BlockState original) {
		if (!isOpen()) return original;

		final Frame frame = FRAME.get();
		if (frame == null || frame.suspended > 0 || frame.level != level) return original;
		if (frame.pos.equals(pos)) return frame.own ? frame.state : original;

		if (frame.lines) {
			if (!adjacent(frame.pos, pos)) return original;

			final CellLines.Seen seen = CellLines.seen(level, frame.pos, frame.pos.getY() + frame.height, pos, original, frame.reader);
			if (seen != null) {
				if (!seen.hidden()) return seen.state();
				return seen.part() == null ? Blocks.AIR.defaultBlockState() : original;
			}

			if (frame.height > 0D && pos.getY() == frame.pos.getY()) {
				final Embed peer = EmbeddedBlocksImpl.peer(level, pos, original, frame.height);
				if (peer != null) return peer.state();
			}
			return original;
		}

		if (frame.height <= 0D || Math.abs(pos.getY() - frame.pos.getY()) > 1) return original;

		final Embed peer = peer(frame, level, pos, original);
		if (peer != null) return peer.state();

		return CellPartRules.kin(original, frame.reader) ? Blocks.AIR.defaultBlockState() : original;
	}

	public static @Nullable Embed lineTarget(Level level, BlockPos pos, BlockState state) {
		if (!isOpen()) return null;

		final Frame frame = FRAME.get();
		if (frame == null || frame.suspended > 0 || frame.level != level || frame.pos.equals(pos)) return null;

		final BlockState primary = level.getChunkAt(pos).getBlockState(pos);
		if (CellPartRules.kin(primary, state)) return null;

		if (frame.lines) {
			if (!adjacent(frame.pos, pos) || !CellPartRules.kin(state, frame.reader)) return null;

			final CellLines.Seen seen = CellLines.seen(level, frame.pos, frame.pos.getY() + frame.height, pos, primary, frame.reader);
			return seen != null && !seen.hidden() ? seen.part() : null;
		}

		if (frame.height <= 0D || Math.abs(pos.getY() - frame.pos.getY()) > 1) return null;

		final Embed peer = peer(frame, level, pos, primary);
		return peer != null && CellPartRules.kin(state, peer.state()) ? peer : null;
	}

	private static boolean adjacent(BlockPos origin, BlockPos pos) {
		return Math.abs(pos.getY() - origin.getY()) <= 1 && Math.abs(pos.getX() - origin.getX()) + Math.abs(pos.getZ() - origin.getZ()) == 1;
	}

	public static <T> T readingLines(LevelReader level, BlockPos pos, BlockState state, Supplier<T> action) {
		if (!(level instanceof Level world) || !CellLines.isLine(state) || reads(world, pos, state)) return action.get();
		if (!EmbeddedBlocksImpl.linesNeedContext(world, pos, state)) return action.get();
		return call(new Frame(world, pos.immutable(), new Embed(state), false, FRAME.get()), action);
	}

	/**
	 * Opens a frame for a line block's own code at a tile without wrapping it. Every call must be closed by {@link #endLines} with the
	 * same position object.
	 */
	public static void beginLines(LevelReader level, BlockPos pos, BlockState state) {
		if (!(level instanceof Level world) || !CellLines.isLine(state)) return;

		if (isOpen()) {
			final Frame top = FRAME.get();
			if (top != null && top.lineCall == pos && top.suspended == 0) {
				top.lineReentries++;
				return;
			}
			if (reads(world, pos, state)) return;
		}

		if (!EmbeddedBlocksImpl.linesNeedContext(world, pos, state)) return;

		final Frame frame = new Frame(world, pos.immutable(), new Embed(state), false, FRAME.get());
		frame.lineCall = pos;
		open(frame);
	}

	public static void endLines(BlockPos pos) {
		if (!isOpen()) return;

		final Frame top = FRAME.get();
		if (top == null || top.lineCall != pos || top.suspended > 0) return;

		if (top.lineReentries > 0) {
			top.lineReentries--;
			return;
		}
		close(top);
	}

	private static boolean reads(Level level, BlockPos pos, BlockState state) {
		if (!isOpen()) return false;

		final Frame frame = FRAME.get();
		return frame != null && frame.suspended == 0 && frame.level == level && frame.pos.equals(pos) && CellPartRules.kin(frame.reader, state);
	}

	public static double heightAt(Level level, BlockPos pos, BlockState kin) {
		if (isOpen()) {
			for (Frame frame = FRAME.get(); frame != null; frame = frame.outer) {
				if (frame.level == level && frame.pos.equals(pos) && CellPartRules.kin(frame.reader, kin)) return pos.getY() + frame.height;
			}
		}

		return levelOf(level, pos, level.getChunkAt(pos).getBlockState(pos));
	}

	public static double levelOf(Level level, BlockPos pos, BlockState state) {
		if (isOpen()) {
			for (Frame frame = FRAME.get(); frame != null; frame = frame.outer) {
				if (frame.level == level && frame.pos.equals(pos) && frame.reader == state) return pos.getY() + frame.height;
			}
		}

		if (level.getChunkAt(pos).getBlockState(pos) == state) return pos.getY();

		for (Embed part : EmbeddedBlocksImpl.get(level, pos)) {
			if (part.state() == state) return pos.getY() + part.offset().y;
		}

		return pos.getY();
	}

	private static @Nullable Embed peer(Frame frame, Level level, BlockPos pos, BlockState primary) {
		final Embed peer = EmbeddedBlocksImpl.peer(level, pos, primary, frame.height);
		if (peer == null) return null;

		return pos.getY() == frame.pos.getY() || CellPartRules.kin(peer.state(), frame.reader) ? peer : null;
	}

	public static boolean restsOn(BlockGetter level, BlockPos pos, Direction direction) {
		if (direction != Direction.UP || !isOpen() || !(level instanceof Level world)) return false;

		final Frame frame = FRAME.get();
		return frame != null
			&& frame.suspended == 0
			&& frame.level == world
			&& frame.height > 0D
			&& frame.pos.getX() == pos.getX()
			&& frame.pos.getZ() == pos.getZ()
			&& frame.pos.getY() - 1 == pos.getY();
	}

	public static boolean hangsFrom(BlockGetter level, BlockPos pos, Direction direction) {
		if (direction != Direction.DOWN || !isOpen() || !(level instanceof Level world)) return false;

		final Frame frame = FRAME.get();
		return frame != null
			&& frame.suspended == 0
			&& frame.level == world
			&& frame.hanging
			&& frame.pos.getX() == pos.getX() && frame.pos.getZ() == pos.getZ() && frame.pos.getY() + 1 == pos.getY();
	}

	public static void offsetSpawn(Level level, Entity entity) {
		if (!isOpen()) return;

		final Frame frame = FRAME.get();
		if (frame == null || frame.suspended > 0 || frame.level != level || frame.offset.equals(Vec3.ZERO)) return;

		if (new AABB(frame.pos).inflate(1.0E-3).contains(entity.position())) entity.setPos(entity.position().add(frame.offset));
	}

	public static boolean heldByHost(LevelReader level, BlockPos pos, BlockState state) {
		if (!isOpen() || !(level instanceof Level world)) return false;

		final Frame frame = owner(world, pos);
		return frame != null && frame.part != null && frame.part.state() == state && CellPartRules.heldByHost(frame.part);
	}

	public static AABB offsetBox(Level level, AABB box) {
		if (!isOpen()) return box;

		final Frame frame = FRAME.get();
		if (frame == null || frame.suspended > 0 || frame.level != level || frame.offset.equals(Vec3.ZERO) || !box.intersects(new AABB(frame.pos))) return box;

		return box.move(frame.offset);
	}

	public static boolean isRunning() {
		if (!isOpen()) return false;

		final Frame frame = FRAME.get();
		return frame != null && frame.suspended == 0;
	}

	public static boolean inCell(Level level, BlockPos pos) {
		if (!isOpen()) return false;

		for (Frame frame = FRAME.get(); frame != null; frame = frame.outer) {
			if (frame.level == level && frame.pos.equals(pos)) return true;
		}

		return false;
	}

	/**
	 * Starts a {@code Level.setBlock} made while a part's context is open, redirecting it to the part or line peer it targets. Every call
	 * on a thread with an open context must be closed by {@link #endSet}.
	 *
	 * @return whether vanilla's {@code setBlock} should continue
	 */
	public static boolean beginSet(Level level, BlockPos pos, BlockState state, @Block.UpdateFlags int flags, boolean inBounds) {
		final Frame frame = FRAME.get();
		if (frame == null) return inBounds;

		if (!inBounds) {
			frame.pushSet(SET_OUTSIDE);
			return false;
		}

		final Frame owner = owner(level, pos);
		if (owner != null) {
			frame.pushSet(EmbeddedBlocksImpl.setInContext(level, owner, state, flags) ? SET_DONE : SET_FAILED);
			return false;
		}

		final Embed peer = lineTarget(level, pos, state);
		if (peer != null) {
			frame.pushSet(EmbeddedBlocksImpl.setPeer(level, pos, peer, state, flags) ? SET_DONE : SET_FAILED);
			return false;
		}

		frame.suspended++;
		frame.pushSet(SET_SUSPENDED);
		return true;
	}

	public static boolean endSet(boolean result) {
		final Frame frame = FRAME.get();
		if (frame == null || frame.sets == 0) return result;

		return switch (frame.popSet()) {
			case SET_SUSPENDED -> {
				frame.suspended--;
				yield result;
			}
			case SET_DONE -> true;
			case SET_FAILED -> false;
			default -> result;
		};
	}

	public static <T> T suspended(Supplier<T> action) {
		final Frame frame = isOpen() ? FRAME.get() : null;
		if (frame == null) return action.get();

		frame.suspended++;
		try {
			return action.get();
		} finally {
			frame.suspended--;
		}
	}

	public static void suspend(Runnable action) {
		suspended(() -> {
			action.run();
			return null;
		});
	}

	public static final class Frame {
		private final Level level;
		private final BlockPos pos;
		private final boolean own;
		private final Vec3 offset;
		private final double height;
		private final boolean hanging;
		private final BlockState reader;
		private final boolean lines;
		@Nullable private final Frame outer;
		@Nullable private Embed part;
		private BlockState state;
		private int suspended;
		@Nullable private int[] setStack;
		private int sets;
		@Nullable private BlockPos lineCall;
		private int lineReentries;

		private Frame(Level level, BlockPos pos, Embed part, boolean own, @Nullable Frame outer) {
			this.level = level;
			this.pos = pos;
			this.own = own;
			this.offset = part.offset();
			this.height = CellPartRules.isResting(part) ? part.offset().y : 0D;
			this.hanging = CellPartRules.isHanging(part);
			this.reader = part.state();
			this.lines = CellLines.isLine(part.state());
			this.part = part;
			this.state = part.state();
			this.outer = outer;
		}

		public BlockPos pos() {
			return this.pos;
		}

		private void pushSet(int set) {
			if (this.setStack == null) {
				this.setStack = new int[4];
			} else if (this.sets == this.setStack.length) {
				this.setStack = Arrays.copyOf(this.setStack, this.sets * 2);
			}
			this.setStack[this.sets++] = set;
		}

		private int popSet() {
			return this.setStack[--this.sets];
		}

		public @Nullable Embed part() {
			return this.part;
		}

		/**
		 * @return the state the tile has for the frame's code: its embed's, or what replaced it
		 */
		public BlockState state() {
			return this.state;
		}

		public void changed(Embed part) {
			this.part = part;
			this.state = part.state();
		}

		public void removed(BlockState state) {
			this.part = null;
			this.state = state;
		}
	}
}
