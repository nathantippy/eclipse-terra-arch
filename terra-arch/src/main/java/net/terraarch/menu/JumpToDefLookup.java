/*
 * Finds the declaration span for the caret before any editor is opened.
 * The jump command then opens the file named by that span.
 */
package net.terraarch.menu;

import java.io.File;

import com.javanut.terraform.parse.ParseBuffer;
import com.javanut.terraform.parse.BlockType;
import com.javanut.terraform.structure.ConfigFiles;
import com.javanut.terraform.structure.JsonConfigReader;
import com.javanut.terraform.structure.JsonConfigSink;
import com.javanut.terraform.structure.GatherProposals;
import com.javanut.terraform.structure.GatheredFieldType;
import com.javanut.terraform.structure.IndexNodeDefinition;
import com.javanut.terraform.structure.RecordVisitor;
import com.javanut.terraform.structure.StructureDataFile;
import com.javanut.terraform.structure.StructureDataModule;
import com.javanut.terraform.structure.StructureDataModuleManager;
import com.javanut.terraform.structure.walker.GatherInBoundProposals;
import com.javanut.terraform.structure.walker.GatherSelection;
import com.javanut.pronghorn.util.AppendableBuilderReader;

/**
 * The declaration Jump To Definition would open, before the editor is touched.
 *
 * No Eclipse editor, file, or workbench types. {@code JumpToDef.execute}
 * calls {@link #lookup} and then {@code TerraArchActivator.getIFile} on the
 * record in the hit. {@code filePath} is the declaring file's path relative to
 * the module folder when the file sits inside that folder (so {@code a.tf}
 * stays {@code a.tf}). {@code start} and {@code length} are
 * {@code blockPositionStart} and {@code blockPositionEnd - blockPositionStart},
 * the same two numbers passed to {@code selectAndReveal}. {@code sdr} is the
 * record whose {@code lookupDef} matched, so the command does not scan again.
 */
public final class JumpToDefLookup {

	private JumpToDefLookup() {
	}

	/** One declaration span. {@code null} from {@link #lookup} means nothing was found. */
	public static final class Hit {
		public final String filePath;
		public final int start;
		public final int length;
		public final StructureDataFile sdr;

		public Hit(String filePath, int start, int length, StructureDataFile sdr) {
			this.filePath = filePath;
			this.start = start;
			this.length = length;
			this.sdr = sdr;
		}
	}

	/**
	 * GatherSelection stops the scan (it returns false). The command keeps scanning
	 * (it returns true) and then reads the first gathered field. Same two overrides.
	 */
	private static final class KeepScanning extends GatherSelection {
		@Override
		public boolean foundInDocument(GatherProposals<?> that, int endPos,
				AppendableBuilderReader value, int preBytes, GatheredFieldType type) {
			super.foundInDocument(that, endPos, value, preBytes, type);
			return true;
		}

		@Override
		public boolean foundInDocument(GatherProposals<?> that, int typeEndPos,
				AppendableBuilderReader typeValue, int endPos, AppendableBuilderReader value,
				int preBytes, GatheredFieldType type) {
			super.foundInDocument(that, typeEndPos, typeValue, endPos, value, preBytes, type);
			return true;
		}
	}

	// r[impl menu.jump-to-def]
	// r[impl menu.jump-to-def] r[impl editor.json]
	public static Hit lookupForFile(StructureDataModule module, File file, byte[] bodyBytes, int cursorPosition) {
		if (file != null && ConfigFiles.isJsonConfigName(file.getName())) {
			return lookupJson(module, bodyBytes, cursorPosition);
		}
		return lookup(module, bodyBytes, cursorPosition);
	}

	// r[impl menu.jump-to-def] r[impl editor.json]
	public static Hit lookupJson(StructureDataModule module, byte[] bodyBytes, int cursorPosition) {
		if (module == null || bodyBytes == null || cursorPosition < 0 || cursorPosition > bodyBytes.length) {
			return null;
		}
		final BlockType[] hitType = new BlockType[1];
		final byte[][] hitCat = new byte[1][];
		final byte[][] hitName = new byte[1][];
		JsonConfigReader.read(bodyBytes, new JsonConfigSink() {
			@Override
			public void onReference(BlockType type,
					byte[] category, int catLen, int catStart, int catEnd,
					byte[] name, int nameLen, int nameStart, int nameEnd,
					byte[] attr, int attrLen, int attrStart, int attrEnd,
					int lineNumber) {
				if (hitType[0] != null || type == null || name == null || nameLen <= 0) {
					return;
				}
				boolean inName = cursorPosition >= nameStart && cursorPosition <= nameEnd;
				boolean inCat = catLen > 0 && cursorPosition >= catStart && cursorPosition <= catEnd;
				if (inName || inCat) {
					hitType[0] = type;
					if (catLen > 0) {
						hitCat[0] = java.util.Arrays.copyOf(category, catLen);
					}
					hitName[0] = java.util.Arrays.copyOf(name, nameLen);
				}
			}
		});
		if (hitType[0] == null || hitName[0] == null) {
			return null;
		}
		final Hit[] found = new Hit[1];
		module.visitRecords(new RecordVisitor<StructureDataFile>() {
			@Override
			public boolean accept(StructureDataFile sdr) {
				IndexNodeDefinition def = (!hitType[0].isCatigorized || hitCat[0] == null)
						? sdr.lookupDef(hitType[0], hitName[0])
						: sdr.lookupDef(hitType[0], hitCat[0], hitName[0]);
				if (def != null) {
					found[0] = new Hit(pathWithinModule(module, sdr.getFile()), def.blockPositionStart(), def.blockPositionEnd() - def.blockPositionStart(), sdr);
					return false;
				}
				return true;
			}
		});
		return found[0];
	}

	public static Hit lookup(StructureDataModule module, byte[] bodyBytes, int cursorPosition) {
		final GatherSelection visitor = new KeepScanning();
		final boolean collectDefinitions = true; // we only go to def if this is a usage

		// allow for sloppy selection, if the cursor is too far left move it right
		if (isFirstPart(bodyBytes, cursorPosition)) {
			cursorPosition = moveToSecondPart(bodyBytes, cursorPosition);
		}

		GatherInBoundProposals<GatherSelection> gp = new GatherInBoundProposals<GatherSelection>(
				module,
				cursorPosition,
				visitor,
				collectDefinitions, StructureDataModuleManager.instance);

		// scanning the document for exactly what element we are looking at now.
		if (!new ParseBuffer().tokenizeDocument(bodyBytes, gp)) {
			return null;
		}
		final GatheredFieldType type = visitor.getType();
		if (null == type) {
			return null;
		}

		final Hit[] found = new Hit[1];
		RecordVisitor<StructureDataFile> selectPos = new RecordVisitor<StructureDataFile>() {
			@Override
			public boolean accept(StructureDataFile sdr) {
				IndexNodeDefinition def;
				if (null == type.blockType || !type.blockType.isCatigorized) {
					def = sdr.lookupDef(type.blockType, visitor.getNameValue().getBytes());
				} else {
					def = sdr.lookupDef(type.blockType, visitor.getTypeValue().getBytes(), visitor.getNameValue().getBytes());
				}
				if (def != null) {
					found[0] = new Hit(
							pathWithinModule(module, sdr.getFile()),
							def.blockPositionStart(),
							def.blockPositionEnd() - def.blockPositionStart(),
							sdr);
					return false; // stop looking since we found it.
				}
				return true; // keep looking in the next file
			}
		};
		try {
			module.visitRecords(selectPos);
		} catch (Exception e) {
			e.printStackTrace();
		}
		return found[0];
	}

	/**
	 * Path of {@code file} relative to the module folder. An absolute path is kept
	 * when the file is not inside that folder, so the command can still open it.
	 */
	static String pathWithinModule(StructureDataModule module, File file) {
		String abs = file.getAbsolutePath();
		File folder = module.moduleFolder;
		if (null != folder) {
			String root = folder.getAbsolutePath();
			String prefix = root.endsWith(File.separator) ? root : root + File.separator;
			if (abs.startsWith(prefix)) {
				return abs.substring(prefix.length());
			}
		}
		return abs;
	}

	// if there is no dot to the left, or the token before the dot is exactly "data",
	// the cursor is on the first part.
	public static boolean isFirstPart(byte[] bodyBytes, int cursorPosition) {
		if (cursorPosition >= bodyBytes.length) { // this happens at times
			return false; // cursor is out of bounds so this is not the first part.
		}

		int p = cursorPosition;
		while (p >= 0 && isValidIdentityChar(bodyBytes[p])) {
			p--;
		}
		if (p >= 0 && '.' == bodyBytes[p]) {
			// check for data
			if (p >= 4) {
				if (bodyBytes[p - 4] == 'd' && bodyBytes[p - 3] == 'a' && bodyBytes[p - 2] == 't' && bodyBytes[p - 1] == 'a') {
					if (p == 4) {
						return true;
					} else {
						if (isValidIdentityChar(bodyBytes[p - 5])) { // if identity just ends in data
							return false;
						} else {
							return true;
						}
					}
				} else {
					return false; // not first because we have dot but no data
				}
			} else {
				return false; // not first because we have no room.
			}
		} else {
			// not data and no dot
			return true;
		}
	}

	private static boolean isValidIdentityChar(int c) {
		return (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z') || (c >= '0' && c <= '9') || (c == '_');
	}

	public static int moveToSecondPart(byte[] bodyBytes, int cursorPosition) {
		int j = cursorPosition;
		while (j < bodyBytes.length && isValidIdentityChar(bodyBytes[j])) {
			j++;
		}

		if (j < bodyBytes.length - 1 && '.' == bodyBytes[j]) {
			return j + 1;
		}
		return cursorPosition;
	}
}
