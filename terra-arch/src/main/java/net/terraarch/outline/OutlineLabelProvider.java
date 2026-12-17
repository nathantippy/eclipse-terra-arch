/*
 * Paints the text and icons of outline rows.
 * It also marks the rows that lead to the item at the caret.
 */
package net.terraarch.outline;

import java.util.Arrays;
import java.util.concurrent.atomic.AtomicLong;

import org.eclipse.core.runtime.ILog;
import org.eclipse.core.runtime.Platform;
import org.eclipse.jface.resource.ImageRegistry;
import org.eclipse.jface.resource.FontDescriptor;
import org.eclipse.jface.resource.LocalResourceManager;
import org.eclipse.jface.viewers.DelegatingStyledCellLabelProvider.IStyledLabelProvider;
import org.eclipse.jface.viewers.IColorProvider;
import org.eclipse.jface.viewers.LabelProvider;
import org.eclipse.jface.viewers.StyledString;
import org.eclipse.jface.viewers.StyledString.Styler;
import org.eclipse.swt.SWT;
import org.eclipse.swt.graphics.Font;
import org.eclipse.swt.graphics.TextStyle;
import org.eclipse.swt.widgets.Control;
import org.eclipse.swt.graphics.Color;
import org.eclipse.swt.graphics.GC;
import org.eclipse.swt.graphics.Image;
import org.eclipse.swt.graphics.Rectangle;
import org.eclipse.swt.widgets.Display;

import com.javanut.terraform.parse.BlockType;
import com.javanut.terraform.parse.doc.ThemeColors;
import com.javanut.terraform.structure.IndexNode;
import com.javanut.terraform.structure.IndexNodeDefinition;
import com.javanut.terraform.structure.IndexNodeUsage;
import com.javanut.terraform.structure.StructureDataModule;

import net.terraarch.TerraArchActivator;

public class OutlineLabelProvider extends LabelProvider implements IColorProvider, IStyledLabelProvider {
	
	private static final Color FOUND_IN_COLOR   = new Color(191, 42, 106);
	private static final Color DEFINITION_COLOR = new Color(102, 102, 102);
	

	private static final ILog logger = Platform.getLog(OutlineLabelProvider.class);
	
	private final ImageRegistry ir;
	private final StructureDataModule sdm;
	
	
	public OutlineLabelProvider(ImageRegistry ir, StructureDataModule module) {
		this.ir = ir;
		this.sdm = module;
	}
	
	
	@Override
	public Image getImage(Object element) {
		try {
			Image result = Display.getDefault().getSystemImage(0);
			if (element instanceof OutlineNode) {
				OutlineNode node = (OutlineNode)element;
				
				if (null!=node.imageId()) {

					if (node.type.isCatigorized && 
						node.type!=BlockType.PROVIDER) { //providers may not always have categories
						if (null==node.category || node.category.length==0) {
							return result; //this catigorized node has no catigory
						}
					}
					
					boolean hasUsage = StructureDataModule.hasDefUsages(sdm,
												node.type, node.category, node.name);

					
					String imageId = node.imageId();
					if (!hasUsage) {
						imageId = imageId+"-TOP";
					}
					
				
					Image temp = ir.get(imageId);
					if (null==temp) {
						
						Image base = ir.get(node.imageId());
						if (null==base) {
							return result; //can not load images							
						}
						
						Rectangle bounds = base.getBounds();
						
						Display disp = Display.getDefault();
						Image img = new Image(disp, base.getImageData());
						GC gc = new GC(img);
			
						    
					    if (!hasUsage) {
						    //the TOP corner must be drawn last
						    gc.setForeground(new Color(208, 61,255)); 
						    gc.setBackground(new Color(208, 61,255)); 
						    gc.fillRectangle(0, 0, 4, bounds.height/2);
						  						   
						}

					    gc.dispose();
						temp = img;
						ir.put(imageId, temp);
					}
					result = temp;
				}
			}
			return result;
			
		} catch (Throwable t) {
			logger.error("getImage",t);
			return null;
		}
	}

	@Override
	public String getText(Object element) {
		try {
			if (element instanceof OutlineNode) {
				return ((OutlineNode)element).text(sdm);
			}
			return "unknown";
		} catch (Throwable t) {
			logger.error("getText",t);
			return "";
		}
	}

	@Override
	public Color getBackground(Object element) {
		
		boolean isDefinition = false;
		OutlineNode node = (OutlineNode)element;
		if (node.node instanceof IndexNodeDefinition) { //only at the top
			isDefinition = isDefinitionMatch((IndexNodeDefinition)node.node);
		}
		
		if (isDefinition) {			
			return DEFINITION_COLOR;
		}
		
		return null;//Display.getDefault().getSystemColor(SWT.COLOR_DARK_GREEN);
	}

	

	@Override
	public Color getForeground(Object element) {
		boolean isParent = false;
		OutlineNode node = (OutlineNode)element;
		if (node.node instanceof IndexNodeDefinition) { //only at the top
			isParent = isParentMatch((IndexNodeDefinition)node.node);
		} 
		//every row on the trail down to the active item is a container of it, so it is purple too
		if (!isParent && pathMarks.containsActive(node.type, node.category, node.name, node.isLooped)) {
			isParent = true;
		}

		if (isParent) {
			
			int colorId = TerraArchActivator.getDefault().getTextColorsId();
			ThemeColors colorEnum = ThemeColors.values()[colorId];
			
			switch (colorEnum) {
				case vivid:
					return FOUND_IN_COLOR;
				
				case muted:
					//TODO: B a more dem color for muted?
					return FOUND_IN_COLOR;
			
			}
		}
			
		
		return null;//Display.getDefault().getSystemColor(SWT.COLOR_WHITE);
	}

	/////////////////////////////////////////////////////////////////
	// Trail marks. The purple top-level mark (above) tells which top-level
	// rows hold the active item. These marks follow the trail down inside
	// an expanded row: PATH rows are bold and the MATCH row is bold and underlined.
	/////////////////////////////////////////////////////////////////

	private volatile OutlinePathMarks pathMarks = OutlinePathMarks.EMPTY;
	private Font boldFont; //set once by attach, null until then
	private LocalResourceManager fontManager;

	private final Styler pathStyler = new Styler() {
		@Override
		public void applyStyles(TextStyle textStyle) {
			if (null != boldFont) {
				textStyle.font = boldFont;
			}
		}
	};

	private final Styler matchStyler = new Styler() {
		@Override
		public void applyStyles(TextStyle textStyle) {
			if (null != boldFont) {
				textStyle.font = boldFont;
			}
			textStyle.underline = true;
			textStyle.underlineStyle = SWT.UNDERLINE_SINGLE;
		}
	};

	/** Call once with the tree. The bold font is made from the font of the tree and freed with the tree. */
	public void attach(Control tree) {
		try {
			fontManager = new LocalResourceManager(org.eclipse.jface.resource.JFaceResources.getResources(), tree);
			boldFont = fontManager.create(FontDescriptor.createFrom(tree.getFont()).setStyle(SWT.BOLD));
		} catch (Throwable t) {
			logger.error("unable to make the bold outline font", t);
			boldFont = null;
		}
	}

	/** Finds the rows to mark for this active item. Cheap: it only follows usages upward. */
	public void setActiveItem(IndexNode item) {
		try {
			pathMarks = OutlinePathMarks.compute(sdm, item);
		} catch (Throwable t) {
			logger.error("setActiveItem",t);
			pathMarks = OutlinePathMarks.EMPTY;
		}
	}

	/** Redo the marks for the same item after the module was parsed again. */
	public void refreshPathMarks() {
		try {
			OutlinePathMarks old = pathMarks;
			if (!old.isEmpty()) {
				pathMarks = OutlinePathMarks.compute(sdm, old.activeKey(), OutlinePathMarks.DEFAULT_BUDGET_NANOS);
			}
		} catch (Throwable t) {
			logger.error("refreshPathMarks",t);
		}
	}

	public OutlinePathMarks pathMarks() {
		return pathMarks;
	}

	public OutlinePathMarks.Mark markOf(Object element) {
		if (element instanceof OutlineNode) {
			OutlineNode node = (OutlineNode) element;
			return pathMarks.markFor(node.type, node.category, node.name, null == node.parent, node.isLooped);
		}
		return OutlinePathMarks.Mark.NONE;
	}

	@Override
	public StyledString getStyledText(Object element) {
		String text = getText(element);
		switch (markOf(element)) {
			case MATCH:
				return new StyledString(text, matchStyler);
			case PATH:
				return new StyledString(text, pathStyler);
			default:
				return new StyledString(text);
		}
	}

	//////////////////////////
	
	private final AtomicLong parentRev = new AtomicLong();
	private IndexNode activeItem;
	public long nextParentRev(IndexNode activeItem) {
		this.activeItem = activeItem;
		setActiveItem(activeItem);
		return parentRev.incrementAndGet();
	}
	private boolean isParentMatch(IndexNodeDefinition def) {
		return parentRev.get() == def.getParentRevId();
	}
	private boolean isDefinitionMatch(IndexNodeDefinition node) {
		IndexNode activeItemLocal = activeItem;
		if (null!=activeItemLocal && (activeItemLocal instanceof IndexNodeUsage) && activeItemLocal.type()==node.type()) {
			if (activeItemLocal.type().isCatigorized) {
				if (!Arrays.equals(activeItemLocal.category(), node.category())) {
					return false;
				}
			}			
			if (Arrays.equals(activeItemLocal.name(), node.name())) {
				return true;
			}
		}
		
		return false;
	}

	/* 
	private EnumMap<BLOCK_TYPES, IndexNode[]> parents = new EnumMap<BLOCK_TYPES, IndexNode[]>(BLOCK_TYPES.class);
	
	private boolean isParentMatch(IndexNodeDefinition def) {
		
		IndexNode[] result = parents.get(def.type());
		if (null!=result) {
			int x = result.length;
			
			if (def.type().isCatigorized) {
				
				while (--x>=0) {
					if (def.isEqual(result[x].category(), result[x].name()) ) {
						return true;
					};				
				}
				
			} else {
			
				while (--x>=0) {
					if (def.isEqual(result[x].name())) {
						return true;
					};				
				}
				
			}
		}
		
		return false;
	}



	public void clearParents() {
		parents.clear();
	}



	public void addParentDef(IndexNodeDefinition parentDef) {
		
		IndexNode[] results = parents.get(parentDef.type());
		
		if (null==results) {
			results = new IndexNode[] {parentDef};
			
		} else {
			IndexNode[] temp = new IndexNode[results.length+1];
			System.arraycopy(results, 0, temp, 0, results.length);
			temp[temp.length-1] = parentDef;
			results = temp;
		}
		parents.put(parentDef.type(), results);
		
	}
	*/
	
}
