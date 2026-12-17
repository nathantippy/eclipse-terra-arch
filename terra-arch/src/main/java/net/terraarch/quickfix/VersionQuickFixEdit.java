/*
 * Computes the text change for a version quick fix without touching the editor.
 * The quick fix then applies that offset, length, and new text to the document.
 */
package net.terraarch.quickfix;

/**
 * The text change a version quick fix would make.
 *
 * Plain values only: no Eclipse marker, document, or workbench. The quick-fix
 * {@code run} methods call {@link #editFor} and pass the three numbers to
 * {@code IDocument.replace}. A null provider means the Terraform
 * {@code required_version} fix. A provider name means the provider-version fix.
 * {@code useNew} chooses the 0.13 block form; it is ignored for the Terraform fix.
 *
 * The search strings are exact, including the line ending. A block that already
 * names the target version is still edited: this method does the same splice
 * the quick fix did before the extraction.
 */
public final class VersionQuickFixEdit {

	private VersionQuickFixEdit() {
	}

	/** One {@code IDocument.replace(offset, length, newText)}. */
	public static final class Edit {
		public final int offset;
		public final int length;
		public final String newText;

		public Edit(int offset, int length, String newText) {
			this.offset = offset;
			this.length = length;
			this.newText = newText;
		}
	}

	// r[impl quickfix.versions]
	public static Edit editFor(String body, String provider, String version, boolean useNew) {
		if (provider == null) {
			return terraformVersion(body, version);
		}
		return providerVersion(body, provider, version, useNew);
	}

	private static Edit terraformVersion(String body, String version) {
		/*
		   terraform {
			   required_providers {
			     aws = ">= 2.52.0"
			   }
			   required_version = "~> 0.12.0"
		   }
		    */ //if terraform {is found use it else inject the full body.

		String open = "terraform {\n";
		int pos = body.indexOf(open);

		String newText;
		int offset = 0;
		int length = 0;

		if (pos == -1) {
			newText = "terraform {\n  required_version = \"" + version + "\"\n}\n";
		} else {
			//we have existing terraform block
			offset = pos;
			length = open.length();
			newText = "terraform {\n  required_version = \"" + version + "\"\n";
		}
		return new Edit(offset, length, newText);
	}

	private static Edit providerVersion(String body, String provider, String version, boolean useNew) {
		//for 12 use...
		/*
		   terraform {
			   required_providers {
			     aws = "~> 1.0"
			   }
			 }
		   */

		//for 13 and greater we must use this format
		/*
		    terraform {
			   required_providers {
			     mycloud = {
			       source  = "mycorp/mycloud"  #  "hashicorp/aws"
			       version = "~> 1.0"
			     }
			   }
			 }
		   */
		String terraformBlock = "terraform {\n";
		int terraformPos = body.indexOf(terraformBlock);

		String newText = "";
		int offset = 0;
		int length = 0;

		if (useNew) {
			String src = "hashicorp/" + provider;

			String requiredProvidersBlock = "required_providers {\n";

			if (-1 == terraformPos) {
				newText = "terraform {\n  required_providers {\n    " + provider + " = {\n" +
						"      source = \"" + src + "\"\n" +
						"      version = \"~> " + version + "\"\n" +
						"    }\n  }\n}\n";
			} else {

				int reqPovPos = body.indexOf(requiredProvidersBlock);
				if (-1 == reqPovPos) {

					newText = "terraform {\n  required_providers {\n    " + provider + " = {\n" +
							"      source = \"" + src + "\"\n" +
							"      version = \"~> " + version + "\"\n" +
							"    }\n  }\n";
					offset = terraformPos;
					length = terraformBlock.length();

				} else {

					newText = "required_providers {\n    " + provider + " = {\n" +
							"      source = \"" + src + "\"\n" +
							"      version = \"~> " + version + "\"\n" +
							"    }\n";
					offset = reqPovPos;
					length = requiredProvidersBlock.length();

				}
			}
		} else {
			//use old v12 style
			if (-1 == terraformPos) {
				newText = "terraform {\n  required_providers {\n    " + provider + " = " +
						"\"~> " + version + "\"\n" +
						"    }\n  }\n";


			} else {
				newText = "terraform {\n  required_providers {\n    " + provider + " = " +
						"\"~> " + version + "\"\n" +
						"    }\n";
				offset = terraformPos;
				length = terraformBlock.length();

			}
		}
		return new Edit(offset, length, newText);
	}
}
