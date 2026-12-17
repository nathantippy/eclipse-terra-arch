/*
 * Holds the edit that writes a required provider version into the marked file.
 * The generator looks up known versions, but that lookup is turned off, so it returns no fixes today.
 */
package net.terraarch.quickfix;

import java.util.ArrayList;
import java.util.List;

import org.eclipse.core.resources.IFile;
import org.eclipse.core.resources.IMarker;
import org.eclipse.core.resources.IWorkspaceRoot;
import org.eclipse.core.resources.ResourcesPlugin;
import org.eclipse.core.runtime.ILog;
import org.eclipse.core.runtime.IPath;
import org.eclipse.core.runtime.Platform;
import org.eclipse.jface.text.BadLocationException;
import org.eclipse.jface.text.IDocument;
import org.eclipse.ui.IMarkerResolution;
import org.eclipse.ui.IMarkerResolutionGenerator;
import org.eclipse.ui.IWorkbench;
import org.eclipse.ui.IWorkbenchWindow;
import org.eclipse.ui.PlatformUI;
import org.eclipse.ui.texteditor.IDocumentProvider;

import com.javanut.terraform.structure.StorageCache;
import com.javanut.terraform.structure.StructureDataModule;

import net.terraarch.TerraArchActivator;
import net.terraarch.index.IndexModuleFile;
import net.terraarch.menu.JumpToDef;

public class QuickFixerProviderVersion implements IMarkerResolutionGenerator {

	private final String provider;
	private final StructureDataModule module;
	private final String namedVersion;
	
	
	public static class ProviderVersion implements IMarkerResolution {

		public static final ILog logger = Platform.getLog(ProviderVersion.class); 
		final String provider;
		final String version;
		final boolean useNew;
		
		public ProviderVersion(String provider, String version, boolean useNew) {
			this.provider = provider;
			this.version = version;
			this.useNew = useNew;
		}
		
		@Override
		public String getLabel() {
			if (useNew) {
				return provider+" = { ... version = \"~> "+version+"\"  }  ";
			} else {
				return provider+" = \"~> "+version+"\"";
			}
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
					   //   module. isValidTerraformVersion
					   //TODO: B REFACTOR THIS INTO THE COMMON LIB
					   VersionQuickFixEdit.Edit edit = VersionQuickFixEdit.editFor(body, provider, version, useNew);

					   try {
						   doc.replace(edit.offset, edit.length, edit.newText);
						   editor.selectAndReveal(edit.offset, edit.newText.length());
						   dp.changed(doc);
					   } catch (BadLocationException e) {
						   throw new RuntimeException(e);
					   }			   
					   					  				
				});
					
	    	} catch (Exception e) {
	    	    logger.warn("provider version quick fix: ",e);
	    	}
		}
	}
	
	public QuickFixerProviderVersion(StructureDataModule module, String provider) {
		this.provider = provider;
		this.module = module;
		this.namedVersion = readNamedVersion(provider);
	}

	/**
	 * Reads the versions StorageCache already stores.
	 * The marker and the resolution both use this one value.
	 */
	static String readNamedVersion(String providerName) {
		List<String> known = new ArrayList<String>();
		TerraArchActivator plugin = TerraArchActivator.getDefault();
		StorageCache storageCache = plugin == null ? null : plugin.storageCache();
		if (storageCache != null) {
			storageCache.visitVersions(providerName, known::add);
		}
		return ProviderVersionChoice.pick(known);
	}

	public String markerMessage() {
		if (namedVersion == null) {
			return "Provider version constraint missing for '" + provider + "': add a version to required_providers";
		}
		return ProviderVersionChoice.markerText(provider, namedVersion);
	}
	
	@Override
	public IMarkerResolution[] getResolutions(IMarker arg0) {
		
		boolean is12 = false;		
		
		//only look for 12 if we have some constraints
		if (module.hasTerraformVersionConstraints()) {			
			int[] version12_x  = new int[] {0, 12, 0};
			//any version 12 will do we just need to find if one is valid
			int v = 33; //check all the known versions of 12
			while (--v >= 0 && !is12) {
				version12_x[2]=v;
				is12 |= module.isValidTerraformVersion("", version12_x);			
			}
		}
		
		boolean useNew = !is12;//if TF version >=13 but that is a moving target so we assume not 12

		if (namedVersion == null) {
			return new IMarkerResolution[0];
		}
		return new IMarkerResolution[] { new ProviderVersion(provider, namedVersion, useNew) };
	}

}
