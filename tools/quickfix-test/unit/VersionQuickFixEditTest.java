package net.terraarch.quickfix;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;

import org.junit.Test;

import net.terraarch.quickfix.VersionQuickFixEdit.Edit;

/**
 * Spec rule quickfix.versions: a quick fix sets the required Terraform version
 * or the provider version to the value that the marker names.
 *
 * {@link VersionQuickFixEdit#editFor} is the decision both quick-fix {@code run}
 * methods use before {@code IDocument.replace}. Each test applies that edit
 * (replace offset..offset+length with newText) and checks the file text.
 * No Eclipse.
 */
public class VersionQuickFixEditTest {

	static final String TF_VERSION = "~> 1.0.0";
	static final String PROVIDER = "aws";
	static final String PROV_VERSION = "4.0";

	static final String RESOURCE = "resource \"x\" \"y\" {\n}\n";

	static final String TF_INSERT =
			  "terraform {\n"
			+ "  required_version = \"~> 1.0.0\"\n"
			+ "}\n";

	static final String TF_SPLICE =
			  "terraform {\n"
			+ "  required_version = \"~> 1.0.0\"\n";

	static final String PROV_NEW_FULL =
			  "terraform {\n"
			+ "  required_providers {\n"
			+ "    aws = {\n"
			+ "      source = \"hashicorp/aws\"\n"
			+ "      version = \"~> 4.0\"\n"
			+ "    }\n"
			+ "  }\n"
			+ "}\n";

	static final String PROV_NEW_INTO_TF =
			  "terraform {\n"
			+ "  required_providers {\n"
			+ "    aws = {\n"
			+ "      source = \"hashicorp/aws\"\n"
			+ "      version = \"~> 4.0\"\n"
			+ "    }\n"
			+ "  }\n";

	static final String PROV_NEW_INTO_REQ =
			  "required_providers {\n"
			+ "    aws = {\n"
			+ "      source = \"hashicorp/aws\"\n"
			+ "      version = \"~> 4.0\"\n"
			+ "    }\n";

	static final String PROV_OLD_FULL =
			  "terraform {\n"
			+ "  required_providers {\n"
			+ "    aws = \"~> 4.0\"\n"
			+ "    }\n"
			+ "  }\n";

	static final String PROV_OLD_INTO_TF =
			  "terraform {\n"
			+ "  required_providers {\n"
			+ "    aws = \"~> 4.0\"\n"
			+ "    }\n";

	/** Same splice as {@code IDocument.replace(offset, length, newText)}. */
	static String apply(String body, Edit edit) {
		assertNotNull(edit);
		return body.substring(0, edit.offset) + edit.newText + body.substring(edit.offset + edit.length);
	}

	static void assertEdit(String body, Edit edit, int offset, int length, String newText, String result) {
		assertNotNull(edit);
		assertEquals(offset, edit.offset);
		assertEquals(length, edit.length);
		assertEquals(newText, edit.newText);
		assertEquals(result, apply(body, edit));
	}

	// r[verify quickfix.versions]
	@Test
	public void terraformFixInsertsBlockWhenTerraformIsMissing() {
		Edit edit = VersionQuickFixEdit.editFor(RESOURCE, null, TF_VERSION, false);
		assertEdit(RESOURCE, edit, 0, 0, TF_INSERT, TF_INSERT + RESOURCE);
	}

	// r[verify quickfix.versions]
	@Test
	public void terraformFixSplicesRequiredVersionIntoExistingBlock() {
		String body = "x\nterraform {\n}\n";
		Edit edit = VersionQuickFixEdit.editFor(body, null, TF_VERSION, false);
		assertEdit(body, edit, 2, 12, TF_SPLICE, "x\n" + TF_SPLICE + "}\n");
	}

	// r[verify quickfix.versions]
	@Test
	public void terraformFixIgnoresExistingRequiredProviders() {
		String tail = "  required_providers {\n    aws = {\n      source = \"hashicorp/aws\"\n    }\n  }\n}\n";
		String body = "terraform {\n" + tail;
		Edit edit = VersionQuickFixEdit.editFor(body, null, TF_VERSION, false);
		assertEdit(body, edit, 0, 12, TF_SPLICE, TF_SPLICE + tail);
	}

	// r[verify quickfix.versions]
	@Test
	public void terraformFixInsertsAgainWhenVersionAlreadyMatches() {
		String tail = "  required_version = \"~> 1.0.0\"\n}\n";
		String body = "terraform {\n" + tail;
		Edit edit = VersionQuickFixEdit.editFor(body, null, TF_VERSION, false);
		assertEdit(body, edit, 0, 12, TF_SPLICE, TF_SPLICE + tail);
	}

	// r[verify quickfix.versions]
	@Test
	public void terraformFixTreatsCrlfOpenAsMissing() {
		String body = "terraform {\r\n}\r\n";
		Edit edit = VersionQuickFixEdit.editFor(body, null, TF_VERSION, false);
		assertEdit(body, edit, 0, 0, TF_INSERT, TF_INSERT + body);
	}

	// r[verify quickfix.versions]
	@Test
	public void terraformFixTreatsExtraSpaceBeforeBraceAsMissing() {
		String body = "terraform  {\n}\n";
		Edit edit = VersionQuickFixEdit.editFor(body, null, TF_VERSION, false);
		assertEdit(body, edit, 0, 0, TF_INSERT, TF_INSERT + body);
	}

	// r[verify quickfix.versions]
	@Test
	public void terraformFixIgnoresUseNew() {
		String body = "terraform {\n}\n";
		Edit withOld = VersionQuickFixEdit.editFor(body, null, TF_VERSION, false);
		Edit withNew = VersionQuickFixEdit.editFor(body, null, TF_VERSION, true);
		assertEdit(body, withOld, 0, 12, TF_SPLICE, TF_SPLICE + "}\n");
		assertEquals(withOld.offset, withNew.offset);
		assertEquals(withOld.length, withNew.length);
		assertEquals(withOld.newText, withNew.newText);
	}

	// r[verify quickfix.versions]
	@Test
	public void providerNewInsertsBlockWhenTerraformIsMissing() {
		Edit edit = VersionQuickFixEdit.editFor(RESOURCE, PROVIDER, PROV_VERSION, true);
		assertEdit(RESOURCE, edit, 0, 0, PROV_NEW_FULL, PROV_NEW_FULL + RESOURCE);
	}

	// r[verify quickfix.versions]
	@Test
	public void providerNewSplicesProvidersIntoTerraformWithoutProviders() {
		String tail = "  backend \"local\" {}\n}\n";
		String body = "x\nterraform {\n" + tail;
		Edit edit = VersionQuickFixEdit.editFor(body, PROVIDER, PROV_VERSION, true);
		assertEdit(body, edit, 2, 12, PROV_NEW_INTO_TF, "x\n" + PROV_NEW_INTO_TF + tail);
	}

	// r[verify quickfix.versions]
	@Test
	public void providerNewSplicesProviderIntoExistingRequiredProviders() {
		String before = "terraform {\n  ";
		String after = "    random = \"~> 1.0\"\n  }\n}\n";
		String body = before + "required_providers {\n" + after;
		Edit edit = VersionQuickFixEdit.editFor(body, PROVIDER, PROV_VERSION, true);
		assertEdit(body, edit, 14, 21, PROV_NEW_INTO_REQ, before + PROV_NEW_INTO_REQ + after);
	}

	// r[verify quickfix.versions]
	@Test
	public void providerNewInsertsAgainWhenVersionAlreadyMatches() {
		String before = "terraform {\n  ";
		String after = "    aws = {\n      source = \"hashicorp/aws\"\n      version = \"~> 4.0\"\n    }\n  }\n}\n";
		String body = before + "required_providers {\n" + after;
		Edit edit = VersionQuickFixEdit.editFor(body, PROVIDER, PROV_VERSION, true);
		assertEdit(body, edit, 14, 21, PROV_NEW_INTO_REQ, before + PROV_NEW_INTO_REQ + after);
	}

	// r[verify quickfix.versions]
	@Test
	public void providerOldInsertsBlockWhenTerraformIsMissing() {
		Edit edit = VersionQuickFixEdit.editFor(RESOURCE, PROVIDER, PROV_VERSION, false);
		assertEdit(RESOURCE, edit, 0, 0, PROV_OLD_FULL, PROV_OLD_FULL + RESOURCE);
	}

	// r[verify quickfix.versions]
	@Test
	public void providerOldSplicesProvidersIntoTerraformWithoutProviders() {
		String body = "x\nterraform {\n}\n";
		Edit edit = VersionQuickFixEdit.editFor(body, PROVIDER, PROV_VERSION, false);
		assertEdit(body, edit, 2, 12, PROV_OLD_INTO_TF, "x\n" + PROV_OLD_INTO_TF + "}\n");
	}

	// r[verify quickfix.versions]
	@Test
	public void providerOldSplicesAtTerraformEvenWhenProvidersExist() {
		String tail = "  required_providers {\n    aws = \"~> 4.0\"\n  }\n}\n";
		String body = "terraform {\n" + tail;
		Edit edit = VersionQuickFixEdit.editFor(body, PROVIDER, PROV_VERSION, false);
		assertEdit(body, edit, 0, 12, PROV_OLD_INTO_TF, PROV_OLD_INTO_TF + tail);
	}

	// r[verify quickfix.versions]
	@Test
	public void providerFixTreatsCrlfOpenAsMissing() {
		String body = "terraform {\r\n  required_providers {\r\n    aws = \"~> 4.0\"\r\n  }\r\n}\r\n";
		Edit edit = VersionQuickFixEdit.editFor(body, PROVIDER, PROV_VERSION, true);
		assertEdit(body, edit, 0, 0, PROV_NEW_FULL, PROV_NEW_FULL + body);
	}

	// r[verify quickfix.versions]
	@Test
	public void providerNewTreatsExtraSpaceInProvidersHeaderAsMissing() {
		String tail = "  required_providers  {\n    aws = \"~> 4.0\"\n  }\n}\n";
		String body = "terraform {\n" + tail;
		Edit edit = VersionQuickFixEdit.editFor(body, PROVIDER, PROV_VERSION, true);
		assertEdit(body, edit, 0, 12, PROV_NEW_INTO_TF, PROV_NEW_INTO_TF + tail);
	}
}
