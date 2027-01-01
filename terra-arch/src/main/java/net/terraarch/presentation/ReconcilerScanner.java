/*
 * Turns parse tokens into the colored spans of the editor.
 * When a parse stops early, the text after that point keeps its last good colors.
 */
package net.terraarch.presentation;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

import org.eclipse.core.runtime.preferences.IEclipsePreferences;
import org.eclipse.core.runtime.preferences.InstanceScope;
import org.eclipse.jface.text.IDocument;
import org.eclipse.jface.text.TextAttribute;
import org.eclipse.jface.text.rules.IToken;
import org.eclipse.jface.text.rules.ITokenScanner;
import org.eclipse.jface.text.rules.Token;
import org.eclipse.swt.graphics.Color;
import org.eclipse.swt.widgets.Display;


import com.javanut.terraform.parse.ParseBuffer;
import com.javanut.terraform.parse.doc.DocumentTokenMap;
import com.javanut.terraform.parse.doc.ProviderConstraintImpl;
import com.javanut.terraform.parse.doc.ThemeColors;
import com.javanut.terraform.parse.doc.TokenCollector;
import com.javanut.terraform.parse.doc.TokenSelector;
import com.javanut.terraform.parse.doc.TypeColors;
import com.javanut.terraform.structure.StructureDataModule;
import java.io.File;
import com.javanut.terraform.structure.ConfigFiles;
import com.javanut.terraform.structure.JsonConfigReader;
import com.javanut.terraform.structure.JsonConfigSink;

import net.terraarch.TerraArchActivator;
import net.terraarch.index.IndexModuleFile;
import net.terraarch.preferences.TerraPreferences;

public final class ReconcilerScanner implements ITokenScanner {
	
		private List<TokenSelector> tokenList;
		private int pos;
		private int len;
		private int off;
		private int end;
		private int size;
		private ParseBuffer buffer = new ParseBuffer();
		private IndexModuleFile activeFileServce;
		private Object lock = new Object();
		private final AtomicBoolean adjustBounds = new AtomicBoolean();
		// Last token list from a parse that ran to the end of the file, and the document size then.
		// While the user types an open string or block, the parse stops early. The text after that
		// point then keeps its last good colors (moved by the size change) and does not go plain.
		private List<TokenSelector> lastGoodTokens;
		private int lastGoodSize;
		private IDocument lastGoodDoc; // the tail is used only for the same document
		private boolean lastParseClean;

		@Override
		public int getTokenLength() {
			//System.out.println("                        len: "+len);
			return len;
		}

		@Override
		public int getTokenOffset() {
			//System.out.println("         off: "+off);
			return off;
		}

		@Override
		public IToken nextToken() {
			synchronized(lock) {
				if (pos>=tokenList.size()) {
					if (off+len<end) {
						
						off = off+len;
						len = 1;//(size-off);//1;//NOTE: old design (size-off); //we are marking the reset of the file as unknown in red
						end = off+len;//adjust end so we send EOF next time
						return new Token(new TextAttribute(new Color(Display.getCurrent(), LocalRGB.get(TypeColors.UNDEFINED))));
					} else {	
						return Token.EOF;
					}
				}
				TokenSelector block = tokenList.get(pos++);
				len = block.stop - block.start;
				off = block.start;	
				if (len+off > end) {
					len = end-off;//coorect and sure we do not pass end...  required to prevent arg error in eclipse paint
				}
				
				Token result = TokenProvider.get(block.getTokenId());
//				if (null==result) {
//					throw new NullPointerException("no token in TokenBlock at "+(pos-1)+" in array of "+tokens.size());
//				}
				//System.out.println("token: "+ ((TextAttribute)result.getData()).getForeground()  );
				return result;
			}
		}

		@Override
		public void setRange(IDocument doc, int start, int length) {	
			synchronized(lock) {		
				try {
					long now = System.currentTimeMillis();
					activeFileServce = IndexModuleFile.extractModuleFileService(doc);
					boolean colorMatches = true;
					
					boolean moduleIsUnchanged = true;
				
					final ThemeColors textColors = ThemeColors.values()[TerraArchActivator.getDefault().getTextColorsId() ];
					
			//TODO: AAAAAAAAAA testing performance without the cache..		
			//		if (null!=DocumentTokenMap.cacheBody 
			//				&& DocumentTokenMap.cacheBody.equals(documentBody) 
			//				&& (colorMatches = (DocumentTokenMap.cachedResults.textColor() == textColors))
			//				&& ((null==activeFileServce) || (moduleIsUnchanged = (activeFileServce.lastCallUpdate()==DocumentTokenMap.cacheModuleLastUpdate)))
			//				) {
			//			return DocumentTokenMap.cachedResults;
			//		}
					
					adjustBounds.set((!colorMatches) || (!moduleIsUnchanged));		
					
					byte[] data = doc.get().getBytes();	
					final int dataSize = data.length;

					
					StructureDataModule structureDataModule = null;
					String fileStart = null;
					
					if (null != activeFileServce) {
						structureDataModule = activeFileServce.module;
						fileStart = activeFileServce.rawAbsoluteFile.toString();
					}
										
					boolean isDisabled = false;
					
					ProviderConstraintImpl providerConstraintImpl = new ProviderConstraintImpl(
							TerraArchActivator.getDefault().storageCache()
					);
														
					TokenCollector results = parse(textColors, data,
							                       structureDataModule, fileStart, isDisabled,
							                       providerConstraintImpl);
									

					
					IEclipsePreferences node = InstanceScope.INSTANCE.getNode(TerraArchActivator.PLUGIN_ID);			
					//get key but if its not there then use the demo key.

					
					
					//does not process if one is already in progress
					if (null!=results) {
						
						
						//due to module or other global changes we should ignore range and paint it all
						//this is uncommon but important when background services have made changes
						if (adjustBounds.get()) {
							start = 0;
							length = dataSize;
						}
						
						off = start;
						len = 0;
						end = length>0 ? start+length : 0;	//protect against odd errors upon renderng							
						size = dataSize;
						
						//System.out.println("repaint "+off+"->"+end+" size: "+size);
						
						List<TokenSelector> blocks = results.tokenBlocks();
						if (lastParseClean) {
							lastGoodTokens = blocks; // a new list for each parse, so no copy is needed
							lastGoodSize = dataSize;
							lastGoodDoc = doc;
						} else {
							blocks = withLastGoodTail(blocks, dataSize, null != lastGoodTokens && lastGoodDoc == doc);
						}

						int i = 0;
						while (i<blocks.size() && (blocks.get(i)).stop<start) {
							i++;			
						}
						
						pos = i;
						tokenList = blocks;					
						
					}
				
				}catch (Throwable t) {
					t.printStackTrace();
					Reconciler.logger.error("unknown failure ",t);
				
				}
			}
		}

		// r[impl parse.clean-paint]
		private TokenCollector parse(final ThemeColors textColors, byte[] data, StructureDataModule structureDataModule,
				String fileStart, boolean isDisabled, ProviderConstraintImpl providerConstraintImpl) {
			
			DocumentTokenMap dtm = new DocumentTokenMap(structureDataModule, isDisabled, providerConstraintImpl);
			dtm.activeTextColor(textColors);
							
			//NOTE: no need to call file start because this is only used once and created new.
			if (null != fileStart) {
				dtm.fileStart(null, fileStart);
			}						
			
			if (fileStart != null && ConfigFiles.isJsonConfigName(new File(fileStart).getName())) {
				return parseJson(data);
			}
			final boolean isClean = buffer.tokenizeDocument(data, dtm);
			lastParseClean = isClean;
			//System.out.println("start paint "+activeFileServce.file+" module "+activeFileServce.module.toString());
			TokenCollector results = null!=dtm ? dtm.tc : null;
			return results;
		}

		/**
		 * Puts the tokens of a parse that stopped early in order with no overlap. When addTail is
		 * true (same document), also adds the last good tokens after the end of the new tokens.
		 * The old tokens move by the change in document size. Only tokens that
		 * start after the last new token and end inside the document are added.
		 */
		// r[impl editor.json]
		private TokenCollector parseJson(byte[] data) {
			final TokenCollector tc = new TokenCollector();
			final int[] lastStop = new int[] { 0 };
			final boolean isClean = JsonConfigReader.read(data, new JsonConfigSink() {
				private void emit(int colorOrdinal, int start, int stop, int lineNumber) {
					if (stop <= start || start < 0 || stop > data.length) {
						return;
					}
					int s = Math.max(start, lastStop[0]);
					if (stop <= s) {
						return;
					}
					tc.tokenBlocks().add(new TokenSelector(Math.max(0, lineNumber - 1), s, stop, colorOrdinal));
					lastStop[0] = stop;
				}
				@Override
				public void onToken(int kind, int start, int stop, int lineNumber) {
					int color;
					switch (kind) {
					case TOKEN_BLOCK: color = TypeColors.BLOCK.ordinal(); break;
					case TOKEN_LABEL: color = TypeColors.BLOCK_LABEL.ordinal(); break;
					case TOKEN_KEY: color = TypeColors.IDENT_ASSIGN.ordinal(); break;
					case TOKEN_STRING: color = TypeColors.TEXT.ordinal(); break;
					case TOKEN_NUMBER:
					case TOKEN_LITERAL: color = TypeColors.NUMBER_OR_LITERAL.ordinal(); break;
					case TOKEN_COMMENT: color = TypeColors.COMMENT.ordinal(); break;
					case TOKEN_REF: color = TypeColors.IDENT_USAGE.ordinal(); break;
					default: return;
					}
					emit(color, start, stop, lineNumber);
				}
				@Override
				public void onError(String message, int start, int stop, int lineNumber) {
					int endPos = Math.max(stop, Math.min(start + 1, data.length));
					emit(TypeColors.UNDEFINED.ordinal(), start, endPos, lineNumber);
				}
			});
			lastParseClean = isClean;
			return tc;
		}

		private List<TokenSelector> withLastGoodTail(List<TokenSelector> blocks, int dataSize, boolean addTail) {
			final int delta = dataSize - lastGoodSize;
			// After an early stop, closing tokens can be added out of order (for example a
			// rainbow token for an open brace at the end). The text viewer needs tokens in
			// order with no overlap, else it paints nothing. So sort by start and drop overlaps.
			List<TokenSelector> merged = new ArrayList<>(blocks);
			merged.sort((x, y) -> Integer.compare(x.start, y.start)); // stable: the first token of a range stays
			int w = 0;
			int newStop = 0;
			for (TokenSelector t : merged) {
				if (t.start >= newStop) {
					merged.set(w++, t);
					newStop = t.stop;
				}
			}
			while (merged.size() > w) {
				merged.remove(merged.size()-1);
			}
			if (!addTail) {
				return merged;
			}
			for (TokenSelector t : lastGoodTokens) {
				int s = t.start + delta;
				int e = t.stop + delta;
				if (s >= newStop && s >= 0 && e <= dataSize) {
					merged.add(new TokenSelector(t.lineNumber-1, s, e, t.getTokenId()));
					newStop = e;
				}
			}
			return merged;
		}
	}
