/*
 * Walks field uses and definitions and reports each span that matches a rename request.
 * The reported span is the text the rename will replace.
 */
package net.terraarch.refactor.rename;

import com.javanut.pronghorn.util.AppendableBuilderReader;
import com.javanut.terraform.parse.FieldNamesParse;

public class RenameFieldGatherParse extends FieldNamesParse{

	
	private final FileChangeVisitor fileChangeVisitor;
	private final RenameRequests requests;
	
	
	public RenameFieldGatherParse(RenameRequests requests, FileChangeVisitor fileChangeVisitor) {
		super();
		
		this.requests = requests;
		this.fileChangeVisitor = fileChangeVisitor;
	}


	@Override
	protected void usageLocal(int endPos, AppendableBuilderReader value) {		
		requests.vistLocalReplacements(r -> {
			if (value.isEqual(r.oldName)) {
				fileChangeVisitor.newChange(endPos-value.byteLength(), value.byteLength(), r.newName);
			}
		});
	}

	@Override
	protected void usageVariable(int endPos, AppendableBuilderReader value) {
		requests.vistVarReplacements(r -> {
			if (value.isEqual(r.oldName)) {
				fileChangeVisitor.newChange(endPos-value.byteLength(), value.byteLength(), r.newName);
			}
		});
	}

	@Override
	protected void usageModule(int parts, int resourceEndPos, AppendableBuilderReader resource, int endPos, AppendableBuilderReader value) {
		requests.vistModuleNameReplacements(r -> {
			// Module replacements store a null namespace. For module.<name>.<output>
			// the name is parts == 1 (resource is the word "module"). parts == 2 is the
			// output, so a null namespace must not match that token.
			if (value.isEqual(r.oldName) && (r.namespace == null ? parts == 1 : resource.isEqual(r.namespace))) {
				fileChangeVisitor.newChange(endPos-value.byteLength(), value.byteLength(), r.newName);
			}
		});
	}

	@Override
	protected void usageData(int parts, int resourceEndPos, AppendableBuilderReader resource, int endPos, AppendableBuilderReader value) {
		requests.vistDataNameReplacements(r -> {
			if (value.isEqual(r.oldName) && resource.isEqual(r.namespace)) {
				fileChangeVisitor.newChange(endPos-value.byteLength(), value.byteLength(), r.newName);
			}					
		});
	}


	@Override
	protected void usageResource(int resourceEndPos, AppendableBuilderReader resource, int endPos, AppendableBuilderReader value) {
		requests.vistResourceNameReplacements(r -> {
			if (value.isEqual(r.oldName) && resource.isEqual(r.namespace)) {
				fileChangeVisitor.newChange(endPos-value.byteLength(), value.byteLength(), r.newName);
			}					
		});
	}

	@Override
	protected void definitionLocal(int endPos, AppendableBuilderReader value) {
		requests.vistLocalReplacements(r -> {
			if (value.isEqual(r.oldName)) {
				fileChangeVisitor.newChange(endPos-value.byteLength(), value.byteLength(), r.newName);
			}
		});
	}

	@Override
	protected void definitionVariable(int endPos, AppendableBuilderReader value) {
		requests.vistVarReplacements(r -> {
			if (value.isEqual(r.oldName)) {
				fileChangeVisitor.newChange(endPos-value.byteLength(), value.byteLength(), r.newName);
			}
		});
	}

	@Override
	protected void definitionModule(int endPos, AppendableBuilderReader value) {
		requests.vistModuleNameReplacements(r -> {
			if (value.isEqual(r.oldName)) {
				fileChangeVisitor.newChange(endPos-value.byteLength(), value.byteLength(), r.newName);
			}
		});
	}

	@Override
	protected void definitionData(int resourceEndPos, AppendableBuilderReader resource, int endPos, AppendableBuilderReader value) {
		requests.vistDataNameReplacements(r -> {
			if (value.isEqual(r.oldName) && resource.isEqual(r.namespace)) {
				fileChangeVisitor.newChange(endPos-value.byteLength(), value.byteLength(), r.newName);
			}
		});
	}

	@Override
	protected void definitionResource(int resourceEndPos, AppendableBuilderReader resource, int endPos, AppendableBuilderReader value) {
		requests.vistResourceNameReplacements(r -> {
			if (value.isEqual(r.oldName) && resource.isEqual(r.namespace)) {
				
				fileChangeVisitor.newChange(endPos-value.byteLength(), value.byteLength(), r.newName);
				
			}
		});
	}

	@Override
	protected void usageProvider(int resourceEndPos, AppendableBuilderReader resource, int endPos, AppendableBuilderReader value) {
		requests.vistProviderNameReplacements(r -> {
			if (value.isEqual(r.oldName) && resource.isEqual(r.namespace)) {
				fileChangeVisitor.newChange(endPos-value.byteLength(), value.byteLength(), r.newName);
			}
		});
	}

	@Override
	protected void definitionProvider(int parts, int resourceEndPos, AppendableBuilderReader resource, int endPos, AppendableBuilderReader value) {
		//if (2==parts) {
			requests.vistProviderNameReplacements(r -> {
				if (value.isEqual(r.oldName) && resource.isEqual(r.namespace)) {
					fileChangeVisitor.newChange(endPos-value.byteLength(), value.byteLength(), r.newName);
				}
			});
	//	}
		
	}
	
	
}
