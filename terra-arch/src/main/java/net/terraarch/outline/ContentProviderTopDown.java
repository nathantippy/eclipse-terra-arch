/*
 * Gives the outline tree its top rows and its child rows.
 * It reads those rows from the parsed module so the view keeps a stable order.
 */
package net.terraarch.outline;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import org.eclipse.jface.viewers.ITreeContentProvider;

import com.javanut.pronghorn.util.Appendables;
import com.javanut.terraform.structure.IndexNodeUsage;
import com.javanut.terraform.structure.StructureDataModule;

public class ContentProviderTopDown implements ITreeContentProvider  {

// TODO:  AAAAAA,  check for lock case in the edit loop.
// TODO:  AAAAAA, relese with tf 1.0 version.	
	
	public final StructureDataModule sdm;
	
	public ContentProviderTopDown(StructureDataModule sdm) {
		this.sdm = sdm;
	}	

	@Override
	public Object[] getElements(Object ignore) {

		final List<OutlineRows.Row> rows = OutlineRows.topLevel(sdm);
		final OutlineNode[] results = new OutlineNode[rows.size()];
		for (int i = 0; i < rows.size(); i++) {
			results[i] = new OutlineNode(null, rows.get(i).node);
		}
 		return results;
	}
	
	@Override
	public Object getParent(Object node) {
		return ((OutlineNode)node).parent;
	}

	
	@Override
	public boolean hasChildren(Object node) {
		if (node instanceof OutlineNode) {
			OutlineNode outlineNode = (OutlineNode)node;
			return OutlineRows.hasChildren(sdm, rowOf(outlineNode));
		} else {
			throw new UnsupportedOperationException("unsupported class: "+node.getClass());
		}
	}
	
	@Override
	public Object[] getChildren(Object node) {
		//System.out.println("call to has children: "+obj);
		//NOTE: this apears to be the logic for the reverse tree..
		if (node instanceof OutlineNode) {
			OutlineNode parentOutlineNode = (OutlineNode)node;
			List<OutlineRows.Row> rows = OutlineRows.children(sdm, rowOf(parentOutlineNode));
			OutlineNode[] results = new OutlineNode[rows.size()];
			for (int i = 0; i < rows.size(); i++) {
				results[i] = new OutlineNode(parentOutlineNode, rows.get(i).node);
			}
			return results;
		} else {
			throw new UnsupportedOperationException(" unsupported class: "+node.getClass() );
		}
	}

	private static OutlineRows.Row rowOf(OutlineNode outlineNode) {
		return OutlineRows.forNode(outlineNode.type, outlineNode.category, outlineNode.name,
				outlineNode.editorOffsetPosition, outlineNode.isLooped, outlineNode.loopLength, outlineNode.node);
	}

	public static StringBuilder buildIndexOfCount(StructureDataModule sdm, final IndexNodeUsage indexNodeUsage) {
		final AtomicInteger count = new AtomicInteger();
		 final AtomicInteger instance = new AtomicInteger();
		 StructureDataModule.visitDefUsages(sdm, indexNodeUsage.type(), indexNodeUsage.category(), indexNodeUsage.name(), v-> {
			count.incrementAndGet();
			if (indexNodeUsage == v) {
				instance.set(count.intValue());
			}
			return true;
		 });

		 StringBuilder instanceId = new StringBuilder();
		 if (count.get()>1) {
			 Appendables.appendValue( 
					instanceId.append("("),count.get()).append(")");
		 }
		return instanceId;
	}

}
