/*
 * Builds the outline rows for the outline view from the parsed structure.
 * It sorts those rows the same way each time so the view does not jump.
 */
package net.terraarch.outline;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import com.javanut.terraform.parse.BlockType;
import com.javanut.terraform.structure.IndexNode;
import com.javanut.terraform.structure.IndexNodeDefinition;
import com.javanut.terraform.structure.StructureDataModule;

/**
 * Rows of the outline tree, and the editor span for one row.
 *
 * The class has no Eclipse, SWT, or JFace types.
 * {@link ContentProviderTopDown} calls it for the tree.
 * {@link OutlineNode} calls it for the span.
 */
public final class OutlineRows {

	private OutlineRows() {
	}

	/** One ancestor in the outline. Used to detect a loop. */
	public interface Chain {
		BlockType type();
		byte[] name();
		byte[] category();
		Chain parent();
	}

	/** Result of the parent walk in {@link OutlineNode}. */
	public static final class LoopMark {
		public final boolean isLooped;
		public final int loopLength;

		public LoopMark(boolean isLooped, int loopLength) {
			this.isLooped = isLooped;
			this.loopLength = loopLength;
		}
	}

	/**
	 * One outline row.
	 * {@code definition} is true when the row is a block, and false when it is a use.
	 */
	public static final class Row implements Chain {
		public final BlockType type;
		public final byte[] category;
		public final byte[] name;
		public final int editorOffsetPosition;
		public final boolean isLooped;
		public final int loopLength;
		public final boolean definition;
		public final IndexNode node;
		public final Row parent;

		Row(BlockType type, byte[] category, byte[] name, int editorOffsetPosition,
				boolean isLooped, int loopLength, boolean definition, IndexNode node, Row parent) {
			this.type = type;
			this.category = category;
			this.name = name;
			this.editorOffsetPosition = editorOffsetPosition;
			this.isLooped = isLooped;
			this.loopLength = loopLength;
			this.definition = definition;
			this.node = node;
			this.parent = parent;
		}

		@Override
		public BlockType type() {
			return type;
		}

		@Override
		public byte[] name() {
			return name;
		}

		@Override
		public byte[] category() {
			return category;
		}

		@Override
		public Chain parent() {
			return parent;
		}
	}

	/** The span {@code selectPositionInEditor} passes to the editor. */
	public static final class Span {
		public final int start;
		public final int length;
		public final boolean enabled;

		public Span(int start, int length, boolean enabled) {
			this.start = start;
			this.length = length;
			this.enabled = enabled;
		}
	}

	/**
	 * Same parent walk as the old {@link OutlineNode} constructor.
	 * A row loops when an ancestor has the same type and name.
	 * A categorized type also compares the category.
	 */
	public static LoopMark loopMark(Chain parent, BlockType type, byte[] name, byte[] category) {
		boolean foundLoop = false;
		Chain temp = parent;
		int depth = 0;
		while (null != temp && !foundLoop) {
			depth++;
			if (temp.type() == type) {
				if (Arrays.equals(temp.name(), name)) {
					if (temp.type().isCatigorized) {
						foundLoop = Arrays.equals(temp.category(), category);
					} else {
						foundLoop = true;
					}
				}
			}
			temp = temp.parent();
		}
		return new LoopMark(foundLoop, depth);
	}

	/**
	 * Length of the text the editor selects.
	 * A block selects the name only.
	 * A use selects the label prefix, the category when the type has one, and the name.
	 */
	public static int itemLength(boolean definition, BlockType type, byte[] category, byte[] name) {
		int prefix = 0;
		if (!definition) {
			prefix = type.categoryLength + (type.isCatigorized ? category.length + 1 : 0);
		}
		return prefix + name.length;
	}

	/** Same order as {@link OutlineNode#compareTo}. */
	public static int compare(IndexNode left, IndexNode right) {
		if (null == left.getParentDef()) {
			return left.toString().compareTo(right.toString());
		}
		return Integer.compare(left.editorOffsetPosition, right.editorOffsetPosition);
	}

	// r[impl outline.view]
	public static Span selectionSpan(boolean definition, BlockType type, byte[] category, byte[] name,
			int editorOffsetPosition) {
		int length = itemLength(definition, type, category, name);
		return new Span(editorOffsetPosition - length, length, editorOffsetPosition >= 0);
	}

	// r[impl outline.view]
	public static Span selectionSpan(Row row) {
		return selectionSpan(row.definition, row.type, row.category, row.name, row.editorOffsetPosition);
	}

	// r[impl outline.view]
	public static List<Row> topLevel(StructureDataModule sdm) {
		final List<Row> results = new ArrayList<Row>();
		sdm.visitRecords(sdr -> {
			sdr.visitNodeDefs(def -> {
				results.add(newRow(null, def));
				return true;
			});
			return true;
		});
		Collections.sort(results, (left, right) -> compare(left.node, right.node));
		return results;
	}

	// r[impl outline.view]
	public static List<Row> children(StructureDataModule sdm, Row parent) {
		List<Row> results = new ArrayList<Row>();
		if (!parent.isLooped) {
			StructureDataModule.visitUsagesInsideDefinition(sdm, parent.type, parent.category, parent.name, usage -> {
				results.add(newRow(parent, usage));
				return true;
			});
		}
		Collections.sort(results, (left, right) -> compare(left.node, right.node));
		return results;
	}

	// r[impl outline.view]
	public static boolean hasChildren(StructureDataModule sdm, Row row) {
		if (row.isLooped) {
			return false;
		}
		return StructureDataModule.hasUsagesInsideDefinition(sdm, row.type, row.category, row.name);
	}

	/**
	 * A row for a node the outline already holds.
	 * The parent chain is empty. {@link OutlineNode} still walks the real chain.
	 */
	static Row forNode(BlockType type, byte[] category, byte[] name, int editorOffsetPosition,
			boolean isLooped, int loopLength, IndexNode node) {
		return new Row(type, category, name, editorOffsetPosition, isLooped, loopLength,
				node instanceof IndexNodeDefinition, node, null);
	}

	private static Row newRow(Row parent, IndexNode node) {
		LoopMark mark = loopMark(parent, node.type(), node.name(), node.category());
		return new Row(node.type(), node.category(), node.name(), node.editorOffsetPosition,
				mark.isLooped, mark.loopLength, node instanceof IndexNodeDefinition, node, parent);
	}
}
