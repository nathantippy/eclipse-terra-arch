package net.terraarch.refactor.rename;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import com.javanut.terraform.parse.ParseBuffer;

/**
 * Applies the offset edits from {@link RenameFieldGatherParse} from the end of the
 * text backwards. {@code ParseBuffer.tokenizeDocument} is the same call
 * {@code RenameRefactor.collectChange} uses on each file.
 */
final class HeadlessRename {

	private HeadlessRename() {
	}

	static final class Edit {
		final int offset;
		final int length;
		final String text;

		Edit(int offset, int length, String text) {
			this.offset = offset;
			this.length = length;
			this.text = text;
		}
	}

	static String renameFile(ParseBuffer buffer, String absolutePath, String source, RenameRequests requests) {
		List<Edit> edits = new ArrayList<Edit>();
		RenameFieldGatherParse gather = new RenameFieldGatherParse(requests, (offset, length, text) -> {
			edits.add(new Edit(offset, length, text));
		});
		gather.fileStart(null, absolutePath);
		boolean clean = buffer.tokenizeDocument(source.getBytes(StandardCharsets.UTF_8), gather);
		if (!clean) {
			throw new AssertionError("tokenizeDocument stopped before the end of " + absolutePath);
		}
		return applyFromEnd(source, edits);
	}

	static String applyFromEnd(String source, List<Edit> edits) {
		edits.sort((left, right) -> Integer.compare(right.offset, left.offset));
		StringBuilder text = new StringBuilder(source);
		int previousStart = text.length();
		for (Edit edit : edits) {
			int end = edit.offset + edit.length;
			if (edit.offset < 0 || end > previousStart) {
				throw new AssertionError("edit " + edit.offset + "+" + edit.length + " overlaps or is past the text");
			}
			text.replace(edit.offset, end, edit.text);
			previousStart = edit.offset;
		}
		return text.toString();
	}
}
