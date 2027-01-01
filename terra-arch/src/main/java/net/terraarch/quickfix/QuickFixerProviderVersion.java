/*
 * Holds the edit that writes a required provider version into the marked file.
 * The version comes from .terraform.lock.hcl when that file names the provider.
 * If no lock file names it, the generator uses StorageCache.visitVersions.
 */
package net.terraarch.quickfix;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

import org.eclipse.core.resources.IContainer;
import org.eclipse.core.resources.IFile;
import org.eclipse.core.resources.IMarker;
import org.eclipse.core.resources.IProject;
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
	private String namedVersion;
	private List<String> offered = new ArrayList<String>();
	
	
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
					   JsonVersionQuickFixEdit.Edit jsonEdit = com.javanut.terraform.structure.ConfigFiles.isJsonConfigName(iFile.getName())
						   ? JsonVersionQuickFixEdit.editFor(body, provider, version, useNew) : null;
					   VersionQuickFixEdit.Edit edit = jsonEdit != null
						   ? new VersionQuickFixEdit.Edit(jsonEdit.offset, jsonEdit.length, jsonEdit.newText)
						   : VersionQuickFixEdit.editFor(body, provider, version, useNew);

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
		remember(readOffer(null));
	}

	private void remember(Offer offer) {
		this.namedVersion = offer.named;
		this.offered = offer.versions;
	}

	/**
	 * Reads .terraform.lock.hcl in the module folder.
	 * It also reads the project root lock file when that folder is different, or when the module file is missing.
	 * When a lock file names the provider, those versions are the choices.
	 * When none do, StorageCache.visitVersions is the old fallback.
	 */
	// r[impl quickfix.versions]
	private Offer readOffer(IMarker marker) {
		File moduleFolder = module == null ? null : module.moduleFolder;
		File projectRoot = projectRoot(marker, moduleFolder);
		String moduleText = readLock(moduleFolder);
		String projectText = null;
		if (projectRoot != null && (moduleText == null || !sameFile(moduleFolder, projectRoot))) {
			projectText = readLock(projectRoot);
		}
		LockFileVersions.Selection sel = LockFileVersions.select(moduleText, projectText, provider);
		if (sel.versions.isEmpty()) {
			return cacheOffer();
		}
		String named = ProviderVersionChoice.namedLockVersion(sel.moduleVersion, sel.versions);
		List<String> order = ProviderVersionChoice.resolutionVersions(named, sel.versions);
		storeLockVersions(order);
		return new Offer(named, order);
	}

	/**
	 * The old path. visitVersions adds nothing when H2 is missing.
	 * The marker then keeps the sentence that names no version.
	 */
	private Offer cacheOffer() {
		List<String> known = new ArrayList<String>();
		StorageCache storageCache = cache();
		if (storageCache != null) {
			try {
				storageCache.visitVersions(provider, known::add);
			} catch (Throwable t) {
				// A missing driver or a closed database must not block the marker.
			}
		}
		String named = ProviderVersionChoice.pick(known);
		List<String> one = new ArrayList<String>();
		if (named != null) {
			one.add(named);
		}
		return new Offer(named, one);
	}

	private void storeLockVersions(List<String> versions) {
		if (versions == null || versions.isEmpty()) {
			return;
		}
		StorageCache storageCache = cache();
		if (storageCache == null) {
			return;
		}
		try {
			long hash = storageCache.loadProviderVersionsHash(provider);
			storageCache.storeVersions(provider, hash, versions.toArray(new String[0]));
		} catch (Throwable t) {
			// storeVersions returns at once when H2 is missing. Other errors stay here.
		}
	}

	private static StorageCache cache() {
		try {
			TerraArchActivator plugin = TerraArchActivator.getDefault();
			if (plugin == null) {
				return null;
			}
			return plugin.storageCache();
		} catch (Throwable t) {
			return null;
		}
	}

	private static String readLock(File folder) {
		if (folder == null) {
			return null;
		}
		File file = new File(folder, ".terraform.lock.hcl");
		if (!file.isFile()) {
			return null;
		}
		try {
			return Files.readString(file.toPath());
		} catch (IOException e) {
			return null;
		}
	}

	private static boolean sameFile(File left, File right) {
		if (left == null || right == null) {
			return false;
		}
		try {
			return left.getCanonicalFile().equals(right.getCanonicalFile());
		} catch (IOException e) {
			return left.getAbsoluteFile().equals(right.getAbsoluteFile());
		}
	}

	private static File projectRoot(IMarker marker, File moduleFolder) {
		try {
			if (marker != null && marker.getResource() != null) {
				IProject project = marker.getResource().getProject();
				if (project != null && project.getLocation() != null) {
					return project.getLocation().toFile();
				}
			}
		} catch (Throwable t) {
			// The workspace may be closed.
		}
		try {
			if (moduleFolder == null) {
				return null;
			}
			IWorkspaceRoot root = ResourcesPlugin.getWorkspace().getRoot();
			IPath path = new org.eclipse.core.runtime.Path(moduleFolder.getAbsolutePath());
			IContainer container = root.getContainerForLocation(path);
			if (container == null || container.getProject() == null || container.getProject().getLocation() == null) {
				return null;
			}
			return container.getProject().getLocation().toFile();
		} catch (Throwable t) {
			return null;
		}
	}

	private static final class Offer {
		final String named;
		final List<String> versions;

		Offer(String named, List<String> versions) {
			this.named = named;
			this.versions = versions;
		}
	}

	public String markerMessage() {
		if (namedVersion == null) {
			return "Provider version constraint missing for '" + provider + "': add a version to required_providers";
		}
		return ProviderVersionChoice.markerText(provider, namedVersion);
	}
	
	@Override
	public IMarkerResolution[] getResolutions(IMarker arg0) {
		remember(readOffer(arg0));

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

		if (namedVersion == null || offered.isEmpty()) {
			return new IMarkerResolution[0];
		}
		IMarkerResolution[] out = new IMarkerResolution[offered.size()];
		for (int i = 0; i < offered.size(); i++) {
			out[i] = new ProviderVersion(provider, offered.get(i), useNew);
		}
		return out;
	}

}
