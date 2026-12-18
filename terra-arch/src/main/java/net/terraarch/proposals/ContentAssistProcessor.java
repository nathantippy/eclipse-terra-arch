/*
 * Answers Ctrl+Space and a typed dot with completion proposals.
 * It asks the completion engine first and uses the older proposals only where that engine does not apply.
 */
package net.terraarch.proposals;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

import org.eclipse.core.filebuffers.FileBuffers;
import org.eclipse.core.filebuffers.ITextFileBuffer;
import org.eclipse.core.resources.IFile;
import org.eclipse.core.resources.ResourcesPlugin;
import org.eclipse.core.runtime.IPath;
import org.eclipse.core.runtime.ILog;
import org.eclipse.core.runtime.Platform;
import org.eclipse.jface.text.IDocument;
import org.eclipse.jface.text.ITextListener;
import org.eclipse.jface.text.ITextViewer;
import org.eclipse.jface.text.TextEvent;
import org.eclipse.jface.text.contentassist.CompletionProposal;
import org.eclipse.jface.text.contentassist.ICompletionProposal;
import org.eclipse.jface.text.contentassist.IContentAssistProcessor;
import org.eclipse.jface.text.contentassist.IContextInformation;
import org.eclipse.jface.text.contentassist.IContextInformationValidator;
import org.eclipse.swt.custom.StyledText;

import com.javanut.terraform.parse.ParseBuffer;
import com.javanut.terraform.structure.walker.GatherInBoundProposals;

import net.terraarch.TerraArchActivator;
import net.terraarch.assist.AssistProposalPath;
import net.terraarch.assist.CompletionEngine;
import net.terraarch.index.IndexModuleFile;

/**
 * Ctrl+Space (and auto-activation on a dot). References are completed by
 * {@link CompletionEngine} from the text in front of the cursor, the names of the whole project
 * folder and the provider schema (when the project is initialized). It does not wait for any
 * parse and it does not wait for the schema. A comment, a plain string, or an argument
 * name gets no proposal. A top-level block type name still uses the older tokenizer
 * based proposals.
 */
public class ContentAssistProcessor implements IContentAssistProcessor {

	private static final ILog logger = Platform.getLog(ContentAssistProcessor.class);

	/** The most the UI thread waits for proposals. */
	static final long LIMIT_MS = 250;
	private static final net.terraarch.assist.BoundedRunner RUNNER = new net.terraarch.assist.BoundedRunner("TerraArch-assist");
	private static volatile long lastTimeoutLog = 0;
	private ParseBuffer parseBuffer = new ParseBuffer();

	private GatherInBoundProposals<GatherUniqueVisitor> gp;
	private volatile String lastMessage;

	/** Time of the last engine call in microseconds. Read by the UI tests. */
	public static volatile long lastMicros = -1;

	@Override
	public ICompletionProposal[] computeCompletionProposals(final ITextViewer viewer, int cursorPosition) {
		lastMessage = null;
		try {
			addCaretFix(viewer);
			IDocument document = viewer.getDocument();
			final String text = document.get();
			final File file = fileOf(document);
			final int cursor = cursorPosition;
			long t0 = System.nanoTime();
			// never block typing: the work runs on a helper thread and the UI waits at most LIMIT_MS
			CompletionEngine.Result r = RUNNER.call(() -> AssistService.engine().compute(text, cursor, file), LIMIT_MS, null);
			lastMicros = (System.nanoTime() - t0) / 1000;
			if (r == null) { // too slow or still busy: skip, the editor keeps working
				long now = System.currentTimeMillis();
				if (now - lastTimeoutLog > 5000) {
					lastTimeoutLog = now;
					logger.warn("content assist took more than " + LIMIT_MS + " ms and was skipped");
				}
				return new ICompletionProposal[0];
			}
			trace(cursorPosition, r);
			AssistProposalPath.Choice path = AssistProposalPath.choose(text, cursor, r);
			if (path == AssistProposalPath.Choice.ENGINE) {
				lastMessage = r.items.isEmpty() ? r.note : null;
				List<ICompletionProposal> out = new ArrayList<>(r.items.size());
				for (CompletionEngine.Candidate c : r.items) {
					out.add(new CompletionProposal(c.text, r.replaceStart, r.replaceLength, c.text.length(), null,
							c.display, null, c.detail.isEmpty() ? null : c.detail));
				}
				return out.toArray(new ICompletionProposal[0]);
			}
			if (path == AssistProposalPath.Choice.NONE) {
				return new ICompletionProposal[0];
			}
			return legacyProposals(document, cursorPosition);
		} catch (Throwable t) {
			logger.error("computeCompletionProposals", t);
			return new ICompletionProposal[0];
		}
	}

	/** With -Dterraarch.assist.trace=FILE every call appends one line: offset, time, count, first names. For tests and support. */
	private static final String TRACE = System.getProperty("terraarch.assist.trace");

	private static void trace(int offset, CompletionEngine.Result r) {
		if (TRACE == null) {
			return;
		}
		try {
			StringBuilder sb = new StringBuilder();
			sb.append(System.currentTimeMillis()).append(" offset=").append(offset).append(" recognized=").append(r.recognized)
				.append(" micros=").append(lastMicros).append(" count=").append(r.items.size()).append(" first=");
			for (int i = 0; i < Math.min(8, r.items.size()); i++) {
				sb.append(i > 0 ? "," : "").append(r.items.get(i).text);
			}
			if (r.note != null) {
				sb.append(" note=").append(r.note);
			}
			sb.append(System.lineSeparator());
			java.nio.file.Files.write(java.nio.file.Paths.get(TRACE), sb.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8),
					java.nio.file.StandardOpenOption.CREATE, java.nio.file.StandardOpenOption.APPEND);
		} catch (Throwable t) {
			// tracing must never disturb typing
		}
	}

	/** The file on disk behind this document, or null. */
	private static File fileOf(IDocument document) {
		try {
			ITextFileBuffer buf = FileBuffers.getTextFileBufferManager().getTextFileBuffer(document);
			if (buf != null && buf.getLocation() != null) {
				IPath loc = buf.getLocation();
				File f = null;
				// a workspace path (/project/file.tf) or a path on disk
				IFile ifile = loc.segmentCount() >= 2 ? ResourcesPlugin.getWorkspace().getRoot().getFile(loc) : null;
				if (ifile != null && ifile.exists() && ifile.getLocation() != null) {
					f = ifile.getLocation().toFile();
				} else {
					f = loc.toFile();
				}
				if (f != null) {
					return f;
				}
			}
		} catch (Throwable t) {
			logger.warn("fileOf: " + t);
		}
		IndexModuleFile m = IndexModuleFile.extractModuleFileService(document);
		return m == null ? null : m.rawAbsoluteFile;
	}

	private ICompletionProposal[] legacyProposals(IDocument document, int cursorPosition) {
		final IndexModuleFile extractModuleFileService = IndexModuleFile.extractModuleFileService(document);
		if (null != extractModuleFileService) {
			final byte[] bytes = document.get().getBytes();
			// the older proposals parse the whole text, so they also run under the time limit
			ICompletionProposal[] found = RUNNER.call(() -> {
				GatherInBoundProposals<GatherUniqueVisitor> g = new GatherInBoundProposals<GatherUniqueVisitor>(
						extractModuleFileService.module,
						cursorPosition,
						new GatherUniqueVisitor(cursorPosition),
						false, TerraArchActivator.getDefault().sdmm);
				new ParseBuffer().tokenizeDocument(bytes, g);
				gp = g;
				int count = g.guv().proposals.size();
				return g.guv().proposals.toArray(new ICompletionProposal[count]);
			}, LIMIT_MS, null);
			if (found != null) {
				return found;
			}
		}
		return new ICompletionProposal[0];
	}

	// note: in the future add this to other editors?
	public static void addCaretFix(final ITextViewer viewer) {
		try {
			// this is critical due to a bug in eclipse, after content assent used by the mouse
			// the caret is no longer painted, to reolve this we must reset it.
			final StyledText textWidget = viewer.getTextWidget();
			viewer.addTextListener(new ITextListener() {
				@Override
				public void textChanged(TextEvent event) {
					textWidget.setCaret(textWidget.getCaret());
					viewer.removeTextListener(this);
				}
			});
		} catch (Throwable t) {
			logger.error("addCaretFix", t);
		}
	}

	@Override
	public IContextInformation[] computeContextInformation(ITextViewer viewer, int offset) {
		GatherInBoundProposals<GatherUniqueVisitor> g = gp;
		if (g == null) {
			return null;
		}
		return g.guv().context.toArray(new IContextInformation[g.guv().context.size()]);
	}

	@Override
	public char[] getCompletionProposalAutoActivationCharacters() {
		// eg  var. local. aws_s3_bucket. 
		return new char[] { '.', '_' };
	}

	@Override
	public char[] getContextInformationAutoActivationCharacters() {
		return null;
	}

	@Override
	public String getErrorMessage() {
		return lastMessage;
	}

	@Override
	public IContextInformationValidator getContextInformationValidator() {
		return new IContextInformationValidator() {

			@Override
			public boolean isContextInformationValid(int arg0) {
				return true;
			}

			@Override
			public void install(IContextInformation arg0, ITextViewer arg1, int arg2) {
			}
		};
	}

}
