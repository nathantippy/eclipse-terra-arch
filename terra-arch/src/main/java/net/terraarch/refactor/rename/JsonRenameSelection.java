/*
 * Finds the renameable name under the caret in a .tf.json or .tofu.json file.
 * RenameHandler uses it so Rename Field works with the caret inside a JSON editor.
 * The caret offset is a UTF-16 char offset. JsonConfigReader reports UTF-8 byte spans.
 */
package net.terraarch.refactor.rename;

import java.nio.charset.StandardCharsets;

import com.javanut.terraform.parse.BlockType;
import com.javanut.terraform.structure.GatheredFieldType;
import com.javanut.terraform.structure.JsonConfigReader;
import com.javanut.terraform.structure.JsonConfigSink;
import com.javanut.terraform.structure.walker.GatherProposalsAdapterData;
import com.javanut.terraform.structure.walker.GatherSelection;

// r[impl editor.json] r[impl rename.references]
public final class JsonRenameSelection {

	private JsonRenameSelection() {
	}

	/** Converts a UTF-16 char offset in the decoded text to a UTF-8 byte offset. */
	public static int charToByte(String text, int charOffset) {
		if (text == null) {
			return 0;
		}
		int c = Math.max(0, Math.min(charOffset, text.length()));
		return text.substring(0, c).getBytes(StandardCharsets.UTF_8).length;
	}

	/**
	 * Fills {@code visitor} with the variable, local, module, resource, data source,
	 * or provider alias at {@code charOffset}. Returns true when a renameable name is found.
	 * A malformed or over-limit file, or a caret that is not on a renameable name, returns false.
	 */
	public static boolean select(byte[] data, String text, int charOffset, GatherSelection visitor) {
		if (data == null || text == null || visitor == null) {
			return false;
		}
		final int bytePos = charToByte(text, charOffset);
		final Object[] hit = new Object[3]; // type, category, name
		final int[] hitEnd = new int[] { -1, -1 };

		boolean ok = JsonConfigReader.read(data, new JsonConfigSink() {
			@Override
			public void onDefinitionStart(BlockType type,
					byte[] category, int catLen, int catStart, int catEnd,
					byte[] name, int nameLen, int nameStart, int nameEnd,
					int blockStart, int lineNumber) {
				if (type == BlockType.PROVIDER) {
					return; // only the alias of a provider can be renamed
				}
				if (inside(bytePos, nameStart, nameEnd)) {
					take(hit, hitEnd, type, category, catLen, catEnd, name, nameLen, nameEnd);
				}
			}

			@Override
			public void onProviderAlias(byte[] provider, int providerLen, int providerEnd,
					byte[] alias, int aliasLen, int aliasStart, int aliasEnd, int lineNumber) {
				if (inside(bytePos, aliasStart, aliasEnd)) {
					take(hit, hitEnd, BlockType.PROVIDER, provider, providerLen, providerEnd, alias, aliasLen, aliasEnd);
				}
			}

			@Override
			public void onReference(BlockType type,
					byte[] category, int catLen, int catStart, int catEnd,
					byte[] name, int nameLen, int nameStart, int nameEnd,
					byte[] attr, int attrLen, int attrStart, int attrEnd,
					int lineNumber) {
				if (inside(bytePos, nameStart, nameEnd)) {
					take(hit, hitEnd, type, category, catLen, catEnd, name, nameLen, nameEnd);
				}
			}
		});
		if (!ok || hit[0] == null) {
			return false;
		}
		GatheredFieldType g = gathered((BlockType) hit[0]);
		if (g == null) {
			return false;
		}
		visitor.data.add(new GatherProposalsAdapterData(hitEnd[0], (String) hit[1], hitEnd[1], (String) hit[2], g));
		return true;
	}

	private static boolean inside(int pos, int start, int end) {
		return start >= 0 && end >= start && pos >= start && pos <= end;
	}

	private static void take(Object[] hit, int[] hitEnd, BlockType type,
			byte[] category, int catLen, int catEnd,
			byte[] name, int nameLen, int nameEnd) {
		if (hit[0] != null || type == null || name == null || nameLen <= 0) {
			return;
		}
		hit[0] = type;
		hit[1] = (category != null && catLen > 0) ? new String(category, 0, catLen, StandardCharsets.UTF_8) : null;
		hit[2] = new String(name, 0, nameLen, StandardCharsets.UTF_8);
		hitEnd[0] = catEnd;
		hitEnd[1] = nameEnd;
	}

	private static GatheredFieldType gathered(BlockType type) {
		switch (type) {
		case VARIABLE: return GatheredFieldType.VARIABLE;
		case LOCALS: return GatheredFieldType.LOCAL;
		case MODULE: return GatheredFieldType.MODULE_NAME;
		case RESOURCE: return GatheredFieldType.RESOURCE_NAME;
		case DATA: return GatheredFieldType.DATASOURCE_NAME;
		case PROVIDER: return GatheredFieldType.PROVIDER_NAME;
		default: return null;
		}
	}
}
