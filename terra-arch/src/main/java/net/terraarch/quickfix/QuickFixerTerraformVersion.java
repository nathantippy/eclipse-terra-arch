/*
 * Offers a quick fix that writes a required Terraform version into the marked file.
 * The edit inserts or updates the terraform block.
 */
package net.terraarch.quickfix;

import org.eclipse.core.resources.IFile;
import org.eclipse.core.resources.IMarker;
import org.eclipse.core.resources.IWorkspaceRoot;
import org.eclipse.core.resources.ResourcesPlugin;
import org.eclipse.core.runtime.ILog;
import org.eclipse.core.runtime.IPath;
import org.eclipse.core.runtime.Platform;
import org.eclipse.jface.dialogs.MessageDialog;
import org.eclipse.jface.text.BadLocationException;
import org.eclipse.jface.text.IDocument;
import org.eclipse.ui.IMarkerResolution;
import org.eclipse.ui.IMarkerResolutionGenerator;
import org.eclipse.ui.IWorkbench;
import org.eclipse.ui.IWorkbenchWindow;
import org.eclipse.ui.PlatformUI;
import org.eclipse.ui.texteditor.IDocumentProvider;

import net.terraarch.TerraArchActivator;
import net.terraarch.index.IndexModuleFile;
import net.terraarch.menu.JumpToDef;

public class QuickFixerTerraformVersion implements IMarkerResolutionGenerator  {

	public static class TerraformVersion implements IMarkerResolution {
		public static final ILog logger = Platform.getLog(TerraformVersion.class); 

		final String version;
		public TerraformVersion(String version) {
			this.version = version;
		}
		
		@Override
		public String getLabel() {
			return "terraform{ required_version = \""+version+"\"}";
		}

		@Override
		// r[impl quickfix.versions]
		public void run(IMarker marker) {
				
			try {	  
				
			    IPath path = marker.getResource().getLocation();	   	    	       	   
		    	IWorkspaceRoot ws = ResourcesPlugin.getWorkspace().getRoot();
		  		IFile iFile = ws.getFileForLocation(path); 					
				IWorkbench workbench = PlatformUI.getWorkbench();				
				IWorkbenchWindow activeWorkbenchWindow = workbench.getActiveWorkbenchWindow();
				JumpToDef.visitFileEditor(activeWorkbenchWindow .getActivePage(),iFile,editor->{
				
					
					   IDocumentProvider dp = editor.getDocumentProvider();
					   IDocument doc = dp.getDocument(editor.getEditorInput());

					   
					   String body = doc.get();
					   JsonVersionQuickFixEdit.Edit jsonEdit = com.javanut.terraform.structure.ConfigFiles.isJsonConfigName(iFile.getName())
						   ? JsonVersionQuickFixEdit.editFor(body, null, version, false) : null;
					   VersionQuickFixEdit.Edit edit = jsonEdit != null
						   ? new VersionQuickFixEdit.Edit(jsonEdit.offset, jsonEdit.length, jsonEdit.newText)
						   : VersionQuickFixEdit.editFor(body, null, version, false);
					   try {
						   doc.replace(edit.offset, edit.length, edit.newText);
						   editor.selectAndReveal(edit.offset, edit.newText.length());
						   dp.changed(doc);
					   } catch (BadLocationException e) {
						   throw new RuntimeException(e);
					   }			   
					   
					  				
				});
					
	    	} catch (Exception e) {
	    		logger.warn("Terraform quick fix error: ",e);
	    	}
	    
		}
		
	}
	
	
	@Override
	public IMarkerResolution[] getResolutions(IMarker arg0) {

		String[] versions = ProviderVersionChoice.terraformVersions();
		IMarkerResolution[] resolutions = new IMarkerResolution[versions.length];
		int i = 0;
		while (i < versions.length) {
			resolutions[i] = new TerraformVersion(versions[i]);
			i++;
		}
		return resolutions;
	}

}
