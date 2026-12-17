/*
 * Chooses the folder whose names a file refers to.
 * A test file with no config of its own uses the parent folder. Other files use their own folder.
 */
package net.terraarch.assist;

import java.io.File;

/**
 * Picks the folder whose names a file refers to. A test file (for example tests/app.tftest.hcl)
 * talks about the resources, variables and modules of the configuration above it, so for a test
 * file in a folder without configuration files this is the parent folder. Every other file uses
 * its own folder. Pure Java.
 */
public final class ModuleFolders {

	private ModuleFolders() {
	}

	public static boolean isTestFile(File f) {
		String n = f.getName();
		return n.endsWith(".tftest.hcl") || n.endsWith(".tofutest.hcl") || n.endsWith(".tftest.json")
				|| n.endsWith(".tofutest.json") || n.endsWith(".tfmock.hcl") || n.endsWith(".tofumock.hcl");
	}

	private static boolean hasConfig(File dir) {
		File[] list = dir == null ? null : dir.listFiles();
		if (list == null) {
			return false;
		}
		for (File x : list) {
			String n = x.getName();
			if (x.isFile() && (n.endsWith(".tf") || n.endsWith(".tofu") || n.endsWith(".tf.json") || n.endsWith(".tofu.json"))) {
				return true;
			}
		}
		return false;
	}

	/** The folder to index for this file. */
	public static File configFolderFor(File file) {
		File parent = file.getAbsoluteFile().getParentFile();
		if (parent != null && isTestFile(file) && !hasConfig(parent)) {
			File up = parent.getParentFile();
			if (up != null && hasConfig(up)) {
				return up;
			}
		}
		return parent;
	}
}
