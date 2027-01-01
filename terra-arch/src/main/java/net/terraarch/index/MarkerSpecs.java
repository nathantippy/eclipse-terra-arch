/*
 * Lists the problem markers a parse should show, as plain values.
 * The marker writer turns each item into an Eclipse marker.
 */
package net.terraarch.index;

import java.util.ArrayList;
import java.util.List;

import com.javanut.terraform.parse.doc.DocumentTokenMap;
import com.javanut.terraform.parse.doc.TokenSelector;
import com.javanut.terraform.structure.JsonConfigReader;
import com.javanut.terraform.structure.JsonConfigSink;

/**
 * Which problem markers a parse should show.
 *
 * Plain values only: no Eclipse file, marker, or display. {@link DynamicMarkerSet#recordNewMarks}
 * turns each spec into the same marker call the method used to make directly.
 */
public final class MarkerSpecs {

	private MarkerSpecs() {
	}

	/** One problem marker: message, character range, and line. Line -1 means the marker has no line. */
	public static final class MarkerSpec {
		public final String message;
		public final int charStart;
		public final int charStop;
		public final int lineNumber;

		public MarkerSpec(String message, int charStart, int charStop, int lineNumber) {
			this.message = message;
			this.charStart = charStart;
			this.charStop = charStop;
			this.lineNumber = lineNumber;
		}

		@Override
		public String toString() {
			return "MarkerSpec[" + message + " " + charStart + ".." + charStop + " line " + lineNumber + "]";
		}
	}

	// r[impl editor.markers] r[impl parse.clean-paint]
	public static List<MarkerSpec> specsFor(byte[] data, DocumentTokenMap tokenMap, boolean parsedToEnd) {
		List<MarkerSpec> specs = new ArrayList<MarkerSpec>();

		tokenMap.tc.tokenBlocks().forEach(tb -> {
			    if (tb.hasErrorMessages() && null!=tb.selectedErrorMessage()  ) {
				   specs.add(new MarkerSpec(tb.selectedErrorMessage(), tb.start, tb.stop, tb.lineNumber));
				}}
				);

		// The parse stopped before the end of the file but gave no marker (for example an extra '}').
		// Show one marker where the parse stopped, so the file does not look clean.
		if (!parsedToEnd) {
			boolean anyVisible = false;
			TokenSelector last = null;
			for (TokenSelector tb : tokenMap.tc.tokenBlocks()) {
				last = tb;
				if (tb.hasErrorMessages() && null != tb.selectedErrorMessage()) {
					anyVisible = true;
					break;
				}
			}
			if (!anyVisible) {
				int start = (null == last) ? 0 : Math.min(last.stop, Math.max(0, data.length-1));
				int stop = Math.min(start+1, data.length);
				int line = (null == last) ? 1 : last.lineNumber;
				specs.add(new MarkerSpec(
						"Syntax error after this point: check for an extra or missing brace, bracket or quote",
						start, stop, line));
			}
		}

		return specs;
	}

	// r[impl editor.markers] r[impl editor.json]
	public static List<MarkerSpec> specsForJson(byte[] data) {
		final List<MarkerSpec> specs = new ArrayList<MarkerSpec>();
		JsonConfigReader.read(data, new JsonConfigSink() {
			@Override
			public void onError(String message, int start, int stop, int lineNumber) {
				specs.add(new MarkerSpec(message, start, stop, lineNumber));
			}
		});
		return specs;
	}
}
