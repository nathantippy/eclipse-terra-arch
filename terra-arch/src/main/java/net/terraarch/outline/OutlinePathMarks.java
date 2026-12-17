/*
 * Finds which outline rows lead to the active item.
 * The label painter uses that set to mark the path without a new search on each row.
 */
package net.terraarch.outline;

import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

import com.javanut.terraform.parse.BlockType;
import com.javanut.terraform.structure.IndexNode;
import com.javanut.terraform.structure.IndexNodeDefinition;
import com.javanut.terraform.structure.StructureDataModule;

/**
 * Marks the trail inside the outline tree.
 *
 * The outline is a top-down tree. A top-level row is a definition. Its children are the
 * usages inside that definition. A child row is again expandable: it shows the usages
 * inside the definition that the row refers to. So a deep row can reach the active item
 * through a chain of definitions.
 *
 * This class finds, once for each active item, the set of definitions that contain the
 * active item directly or through a chain. A row is then marked in O(1):
 *   MATCH = the row is a use of the active item (underline and bold).
 *   PATH  = the row has the active item somewhere below it (bold).
 *
 * The result holds copied keys and no IndexNode objects, because the parser re-uses those
 * objects. It has no SWT code, so it is easy to unit test. It never touches the
 * full-file parse.
 */
public final class OutlinePathMarks {

	public enum Mark { NONE, PATH, MATCH }

	public static final OutlinePathMarks EMPTY = new OutlinePathMarks(null, new HashSet<Key>(), false, 0);

	/** Stop the upward search after this time. The marks found so far are still used. */
	public static final long DEFAULT_BUDGET_NANOS = 150_000_000L;

	private final Key active;
	private final Set<Key> pathDefs;
	private final boolean truncated;
	private final long nanosUsed;

	private OutlinePathMarks(Key active, Set<Key> pathDefs, boolean truncated, long nanosUsed) {
		this.active = active;
		this.pathDefs = pathDefs;
		this.truncated = truncated;
		this.nanosUsed = nanosUsed;
	}

	public boolean isEmpty() {
		return active == null;
	}

	/** true if the time budget stopped the search before it was complete. */
	public boolean isTruncated() {
		return truncated;
	}

	public long nanosUsed() {
		return nanosUsed;
	}

	public int pathDefinitionCount() {
		return pathDefs.size();
	}

	/** The key of the active item, or null. Used to recompute after a re-parse. */
	public Key activeKey() {
		return active;
	}

	public static OutlinePathMarks compute(StructureDataModule sdm, IndexNode item) {
		if (null == item || null == item.type() || null == item.name()) {
			return EMPTY;
		}
		return compute(sdm, Key.of(item.type(), item.category(), item.name()), DEFAULT_BUDGET_NANOS);
	}

	// r[impl outline.path-marks]
	public static OutlinePathMarks compute(StructureDataModule sdm, Key activeKey, long budgetNanos) {
		if (null == sdm || null == activeKey) {
			return EMPTY;
		}
		final long start = System.nanoTime();
		final long deadline = budgetNanos >= Long.MAX_VALUE - start ? Long.MAX_VALUE : start + budgetNanos;
		final Set<Key> found = new HashSet<Key>();
		final ArrayDeque<Key> queue = new ArrayDeque<Key>();
		final boolean[] stopped = new boolean[1];
		try {
			queue.add(activeKey);
			while (!queue.isEmpty() && !stopped[0]) {
				final Key k = queue.poll();
				StructureDataModule.visitDefUsages(sdm, k.type, k.category, k.name, usage -> {
					IndexNodeDefinition parent = usage.getParentDef();
					if (null != parent && null != parent.type() && null != parent.name()) {
						Key pk = Key.of(parent.type(), parent.category(), parent.name());
						if (found.add(pk)) {
							queue.add(pk);
						}
					}
					return true;
				});
				if (System.nanoTime() > deadline) {
					stopped[0] = !queue.isEmpty();
				}
			}
		} catch (Throwable t) {
			//the parser may re-use nodes while we read. A partial answer is fine.
			stopped[0] = true;
		}
		return new OutlinePathMarks(activeKey, found, stopped[0], System.nanoTime() - start);
	}

	/**
	 * @param topLevel true for a top-level row (a definition), false for a usage row below it
	 * @param looped true if the row is a "LOOPS to" row, which has no children
	 */
	public Mark markFor(BlockType type, byte[] category, byte[] name, boolean topLevel, boolean looped) {
		if (null == active || null == type || null == name || looped) {
			return Mark.NONE;
		}
		Key probe = Key.probe(type, category, name);
		if (!topLevel && active.equals(probe)) {
			return Mark.MATCH;
		}
		return pathDefs.contains(probe) ? Mark.PATH : Mark.NONE;
	}

	/**
	 * true if the row has the active item somewhere below it (PATH), including a MATCH row that is
	 * also a container of the item (a loop). Looped rows have no children, so they are never containers.
	 */
	public boolean containsActive(BlockType type, byte[] category, byte[] name, boolean looped) {
		if (null == active || null == type || null == name || looped) {
			return false;
		}
		return pathDefs.contains(Key.probe(type, category, name));
	}

	/** Identity of a definition or a use of it: type, category (only if the type has one) and name. */
	public static final class Key {
		final BlockType type;
		final byte[] category;
		final byte[] name;
		private final int hash;

		private Key(BlockType type, byte[] category, byte[] name) {
			this.type = type;
			this.category = category;
			this.name = name;
			int h = 31 * type.hashCode() + Arrays.hashCode(name);
			if (null != category) {
				h = 31 * h + Arrays.hashCode(category);
			}
			this.hash = h;
		}

		/** Copies the arrays, because the parser re-uses its nodes. */
		public static Key of(BlockType type, byte[] category, byte[] name) {
			byte[] cat = null;
			if (type.isCatigorized) {
				cat = null == category ? new byte[0] : category.clone();
			}
			return new Key(type, cat, name.clone());
		}

		/** Key for a look up only. It keeps the arrays and must not be stored. */
		static Key probe(BlockType type, byte[] category, byte[] name) {
			byte[] cat = null;
			if (type.isCatigorized) {
				cat = null == category ? new byte[0] : category;
			}
			return new Key(type, cat, name);
		}

		@Override
		public int hashCode() {
			return hash;
		}

		@Override
		public boolean equals(Object o) {
			if (this == o) {
				return true;
			}
			if (!(o instanceof Key)) {
				return false;
			}
			Key k = (Key) o;
			return type == k.type && Arrays.equals(name, k.name) && Arrays.equals(category, k.category);
		}

		@Override
		public String toString() {
			return type + ":" + (null == category ? "" : new String(category) + ".") + new String(name);
		}
	}
}
