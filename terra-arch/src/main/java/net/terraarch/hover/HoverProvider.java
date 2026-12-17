/*
 * Shows the Eclipse nature label when the pointer rests on a nature id in a project file.
 */
package net.terraarch.hover;

import org.eclipse.core.resources.IProjectNatureDescriptor;
import org.eclipse.core.resources.IWorkspace;
import org.eclipse.core.resources.ResourcesPlugin;
import org.eclipse.jface.text.IRegion;
import org.eclipse.jface.text.ITextHover;
import org.eclipse.jface.text.ITextViewer;
import org.eclipse.jface.text.Region;

public class HoverProvider implements ITextHover {

    @Override
    public String getHoverInfo(ITextViewer textViewer, IRegion hoverRegion) {
    	//TODO: MM, this is logic for .project file to show nature description on hover. 
    
        
    	String contents= textViewer.getDocument().get();
        int offset= hoverRegion.getOffset();
        int endIndex= contents.indexOf("</nature>", offset);
        if (endIndex==-1) return "";
        int startIndex= contents.substring(0, offset).lastIndexOf("<nature>");
        if (startIndex==-1) return "";
        String selection = contents.substring(startIndex+"<nature>".length(), endIndex);

        IWorkspace workspace = ResourcesPlugin.getWorkspace();
        IProjectNatureDescriptor[] natureDescriptors= workspace.getNatureDescriptors();
        for (int i= 0; i < natureDescriptors.length; i++) {
            if (natureDescriptors[i].getNatureId().equals(selection))
                return natureDescriptors[i].getLabel();
        }
        return "";
    }

    @Override
    public IRegion getHoverRegion(ITextViewer textViewer, int offset) {
        return new Region(offset, 0);
    }
}