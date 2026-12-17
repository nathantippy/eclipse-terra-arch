/*
 * Receives one text replacement while a rename walks a file.
 * The rename change collects those calls into the edits for that file.
 */
package net.terraarch.refactor.rename;

public interface FileChangeVisitor {

	public void newChange(int offset, int length, String newText);
	
}
