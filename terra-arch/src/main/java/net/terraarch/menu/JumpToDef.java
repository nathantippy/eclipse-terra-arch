/*
 * Opens the declaration for the name under the caret.
 * It uses the lookup result and then selects that span in the editor.
 */
package net.terraarch.menu;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import org.eclipse.core.commands.AbstractHandler;
import org.eclipse.core.commands.ExecutionEvent;
import org.eclipse.core.commands.ExecutionException;
import org.eclipse.core.resources.IFile;
import org.eclipse.core.runtime.ILog;
import org.eclipse.core.runtime.Platform;
import org.eclipse.core.runtime.preferences.InstanceScope;
import org.eclipse.jface.text.IDocument;
import org.eclipse.jface.text.ITextSelection;
import org.eclipse.jface.viewers.ISelection;
import org.eclipse.ui.IEditorPart;
import org.eclipse.ui.IFileEditorInput;
import org.eclipse.ui.IWorkbenchPage;
import org.eclipse.ui.PartInitException;
import org.eclipse.ui.handlers.HandlerUtil;
import org.eclipse.ui.ide.IDE;
import org.eclipse.ui.internal.genericeditor.GenericEditorPlugin;
import org.eclipse.ui.texteditor.IDocumentProvider;
import org.eclipse.ui.texteditor.ITextEditor;

import com.javanut.terraform.structure.IndexNodeDefinition;
import com.javanut.terraform.structure.IndexNodeUsage;

import net.terraarch.TerraArchActivator;
import net.terraarch.menu.JumpToDefLookup.Hit;
import net.terraarch.index.IndexModuleFile;
import net.terraarch.outline.OutlineNode;
import net.terraarch.outline.TerraArchOutlineView;
import net.terraarch.util.FileUtils;

public class JumpToDef extends AbstractHandler {
	
	public static final ILog logger = Platform.getLog(JumpToDef.class);
	
	public JumpToDef() {
		this.setBaseEnabled(true);
	}

	@Override
	// r[impl menu.jump-to-def]
	public Object execute(ExecutionEvent event) throws ExecutionException {
		ISelection selection = HandlerUtil.getCurrentSelection(event);
		if (null != selection && !selection.isEmpty() && (selection instanceof ITextSelection)) {
			IDocumentProvider provider = ((ITextEditor) HandlerUtil.getActiveEditor(event)).getDocumentProvider();
			IDocument document = provider.getDocument(HandlerUtil.getActiveEditorInput(event));
			IndexModuleFile extractModuleFileService = IndexModuleFile.extractModuleFileService(document);

			if (null != extractModuleFileService) {
				int cursorPosition = ((ITextSelection) selection).getOffset();
				byte[] bodyBytes = document.get().getBytes();
				Hit hit = JumpToDefLookup.lookupForFile(extractModuleFileService.module, extractModuleFileService.rawAbsoluteFile, bodyBytes, cursorPosition);
				if (null != hit) {
					IFile iFile = TerraArchActivator.getIFile(hit.sdr);
					try {
						JumpToDef.selectPositionInEditor(null,
								HandlerUtil.getActiveWorkbenchWindowChecked(event).getActivePage(),
								iFile,
								hit.length,
								hit.start,
								true);
					} catch (ExecutionException e) {
						//logger.error("",e);
						e.printStackTrace();
					}
				}
			}
		}
		return null;
	}

	public static boolean visitFileEditor(IWorkbenchPage page, IFile file, Consumer<ITextEditor> consumer)
			{
		if (null==file) {
			throw new NullPointerException();
		}
		List<ITextEditor> eds = new ArrayList<>();
		
		//NOTE: this only finds one when its been opened and difs from disk.
		FileUtils.visitEditors(p-> {
			if ((p instanceof ITextEditor) && (p.getEditorInput() instanceof IFileEditorInput)) {
				IFileEditorInput input = (IFileEditorInput)p.getEditorInput();																						
				final IFile inputFile = input.getFile();
				
				if (inputFile.equals(file)) {
					((Consumer<ITextEditor>) (editor) -> {
								eds.add(editor);						
							}).accept((ITextEditor)p);
				}
			}
		});					
							
		if (!eds.isEmpty()) {
			consumer.accept(eds.get(0));
			return true; //using existing editor
		} else {
			//NOTE: we may get an ErrorEditorPart which is not an instance of ITextError					
			IEditorPart openEditor;
			try {
				openEditor = IDE.openEditor(page, file, false);
				if (openEditor instanceof ITextEditor) {
					consumer.accept((ITextEditor) openEditor);
				}
				return false;
			} catch (PartInitException e) {
				throw new RuntimeException(e);
			}
		}
	}

	public static boolean selectPositionInEditor(OutlineNode optionalContextNode, IWorkbenchPage page, IFile optionalIFile,
												 final int itemLen, final int startOfItem, final boolean enable) {
		
		try {
			if (null!=optionalIFile && enable) {
				
					Consumer<ITextEditor> consumer = new Consumer<ITextEditor>() {
						@Override
						public void accept(ITextEditor t) {
							if (null!=t) {
							//				//TODO: A  highlight occurence disabled here.
							//				//PreferenceConstants.EDITOR_MARK_OCCURRENCES
										InstanceScope.INSTANCE
											.getNode(GenericEditorPlugin.BUNDLE_ID) //TerraArchActivator.PLUGIN_ID)
											.putBoolean("org.eclipse.ui.genericeditor.togglehighlight", false);
										
										
										//https://help.eclipse.org/2020-06/index.jsp?topic=%2Forg.eclipse.platform.doc.isv%2Freference%2Fextension-points%2Forg_eclipse_ui_genericeditor_highlightReconcilers.html
										if (null!=optionalContextNode) {
											revealContext(optionalContextNode, itemLen, startOfItem, t);
										}
										t.selectAndReveal(startOfItem, itemLen);
										
										page.activate(t);
							}
						}
					};
				
					return JumpToDef.visitFileEditor(page, optionalIFile, consumer);
			}
		} catch (Throwable e) {
			logger.error("select position",e);
		}  //    */
		return true;
	}
	
	public static void revealContext(OutlineNode node, final int itemLen, final int startOfItem, ITextEditor editor) {
		if (node.parent!=null) {
			//be sure the context is showing if possible
			if (node.node instanceof IndexNodeUsage) {
				IndexNodeDefinition ind = node.node.getParentDef();
				//sanity check which should always be true
				if (node.parent.optionalIFile == TerraArchActivator.getIFile(ind.sdr())) {
					//this scrolls to the top and to the end of the usage
					//the second select might not have to move the doc as a result
					editor.selectAndReveal(ind.blockPositionStart(),
							               itemLen+startOfItem-ind.blockPositionStart());
				}
			}
		}
	}
}
