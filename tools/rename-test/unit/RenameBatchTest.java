package net.terraarch.refactor.rename;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import com.javanut.terraform.parse.ParseBuffer;

/**
 * Spec rule rename.batch: one RenameRequests changes each listed declaration
 * and each reference in the module folder.
 */
public class RenameBatchTest {

	static final String MAIN =
			  "variable \"x\" {\n"
			+ "  type = string\n"
			+ "}\n"
			+ "variable \"y\" {\n"
			+ "  type = string\n"
			+ "}\n"
			+ "variable \"xy\" {\n"
			+ "  type = string\n"
			+ "}\n"
			+ "locals {\n"
			+ "  name = var.x\n"
			+ "}\n"
			+ "resource \"aws_s3_bucket\" \"b\" {\n"
			+ "  bucket = local.name\n"
			+ "  tags = { note = \"x\" extra = var.xy }\n"
			+ "}\n"
			+ "resource \"aws_sqs_queue\" \"b\" {\n"
			+ "  name = var.y\n"
			+ "}\n"
			+ "data \"aws_ami\" \"ubuntu\" {\n"
			+ "  most_recent = true\n"
			+ "}\n"
			+ "provider \"aws\" {\n"
			+ "  alias = \"west\"\n"
			+ "}\n";

	static final String OTHER =
			  "output \"id\" {\n"
			+ "  value = aws_s3_bucket.b.id\n"
			+ "}\n"
			+ "output \"q\" {\n"
			+ "  value = aws_sqs_queue.b.id\n"
			+ "}\n"
			+ "output \"v\" {\n"
			+ "  value = var.x\n"
			+ "}\n"
			+ "output \"w\" {\n"
			+ "  value = var.y\n"
			+ "}\n"
			+ "output \"long\" {\n"
			+ "  value = var.xy\n"
			+ "}\n"
			+ "output \"n\" {\n"
			+ "  value = local.name\n"
			+ "}\n"
			+ "output \"ami\" {\n"
			+ "  value = data.aws_ami.ubuntu.id\n"
			+ "}\n"
			+ "resource \"aws_instance\" \"a\" {\n"
			+ "  provider = aws.west\n"
			+ "  ami = data.aws_ami.ubuntu.id\n"
			+ "}\n";

	static final String MAIN_RENAMED =
			  "variable \"var_new\" {\n"
			+ "  type = string\n"
			+ "}\n"
			+ "variable \"y\" {\n"
			+ "  type = string\n"
			+ "}\n"
			+ "variable \"xy\" {\n"
			+ "  type = string\n"
			+ "}\n"
			+ "locals {\n"
			+ "  local_new = var.var_new\n"
			+ "}\n"
			+ "resource \"aws_s3_bucket\" \"res_new\" {\n"
			+ "  bucket = local.local_new\n"
			+ "  tags = { note = \"x\" extra = var.xy }\n"
			+ "}\n"
			+ "resource \"aws_sqs_queue\" \"b\" {\n"
			+ "  name = var.y\n"
			+ "}\n"
			+ "data \"aws_ami\" \"image\" {\n"
			+ "  most_recent = true\n"
			+ "}\n"
			+ "provider \"aws\" {\n"
			+ "  alias = \"east\"\n"
			+ "}\n";

	static final String OTHER_RENAMED =
			  "output \"id\" {\n"
			+ "  value = aws_s3_bucket.res_new.id\n"
			+ "}\n"
			+ "output \"q\" {\n"
			+ "  value = aws_sqs_queue.b.id\n"
			+ "}\n"
			+ "output \"v\" {\n"
			+ "  value = var.var_new\n"
			+ "}\n"
			+ "output \"w\" {\n"
			+ "  value = var.y\n"
			+ "}\n"
			+ "output \"long\" {\n"
			+ "  value = var.xy\n"
			+ "}\n"
			+ "output \"n\" {\n"
			+ "  value = local.local_new\n"
			+ "}\n"
			+ "output \"ami\" {\n"
			+ "  value = data.aws_ami.image.id\n"
			+ "}\n"
			+ "resource \"aws_instance\" \"a\" {\n"
			+ "  provider = aws.east\n"
			+ "  ami = data.aws_ami.image.id\n"
			+ "}\n";

	static final String TWO_VAR_MAIN =
			  "variable \"x\" {\n"
			+ "  type = string\n"
			+ "}\n"
			+ "variable \"y\" {\n"
			+ "  type = string\n"
			+ "}\n"
			+ "variable \"xy\" {\n"
			+ "  type = string\n"
			+ "}\n"
			+ "locals {\n"
			+ "  both = var.x\n"
			+ "  other = var.y\n"
			+ "  keep = var.xy\n"
			+ "}\n";

	static final String TWO_VAR_OTHER =
			  "output \"x\" {\n"
			+ "  value = var.x\n"
			+ "}\n"
			+ "output \"y\" {\n"
			+ "  value = var.y\n"
			+ "}\n"
			+ "output \"xy\" {\n"
			+ "  value = var.xy\n"
			+ "}\n";

	static final String TWO_VAR_MAIN_RENAMED =
			  "variable \"a\" {\n"
			+ "  type = string\n"
			+ "}\n"
			+ "variable \"b\" {\n"
			+ "  type = string\n"
			+ "}\n"
			+ "variable \"xy\" {\n"
			+ "  type = string\n"
			+ "}\n"
			+ "locals {\n"
			+ "  both = var.a\n"
			+ "  other = var.b\n"
			+ "  keep = var.xy\n"
			+ "}\n";

	static final String TWO_VAR_OTHER_RENAMED =
			  "output \"x\" {\n"
			+ "  value = var.a\n"
			+ "}\n"
			+ "output \"y\" {\n"
			+ "  value = var.b\n"
			+ "}\n"
			+ "output \"xy\" {\n"
			+ "  value = var.xy\n"
			+ "}\n";

	static RenameRequests severalKindsForward() {
		RenameRequests requests = new RenameRequests();
		requests.addVariableReplacement("x", "var_new");
		requests.addResourceReplacement("aws_s3_bucket", "b", "res_new");
		requests.addLocalReplacement("name", "local_new");
		requests.addDataReplacement("aws_ami", "ubuntu", "image");
		requests.addProviderReplacement("aws", "west", "east");
		return requests;
	}

	static RenameRequests severalKindsReverse() {
		RenameRequests requests = new RenameRequests();
		requests.addProviderReplacement("aws", "west", "east");
		requests.addDataReplacement("aws_ami", "ubuntu", "image");
		requests.addLocalReplacement("name", "local_new");
		requests.addResourceReplacement("aws_s3_bucket", "b", "res_new");
		requests.addVariableReplacement("x", "var_new");
		return requests;
	}

	static String[] renameModule(String main, String other, RenameRequests requests) {
		ParseBuffer buffer = new ParseBuffer();
		return new String[] {
				HeadlessRename.renameFile(buffer, "/module/main.tf", main, requests),
				HeadlessRename.renameFile(buffer, "/module/other.tf", other, requests)
		};
	}

	@Test
	// r[verify rename.batch]
	public void oneOperationRenamesEachDeclarationAndEachReference() {
		String[] renamed = renameModule(MAIN, OTHER, severalKindsForward());
		assertEquals(MAIN_RENAMED, renamed[0]);
		assertEquals(OTHER_RENAMED, renamed[1]);
	}

	@Test
	// r[verify rename.batch]
	public void twoVariableRenamesChangeBothDeclarationsAndReferences() {
		RenameRequests requests = new RenameRequests();
		requests.addVariableReplacement("x", "a");
		requests.addVariableReplacement("y", "b");
		String[] renamed = renameModule(TWO_VAR_MAIN, TWO_VAR_OTHER, requests);
		assertEquals(TWO_VAR_MAIN_RENAMED, renamed[0]);
		assertEquals(TWO_VAR_OTHER_RENAMED, renamed[1]);
	}

	@Test
	// r[verify rename.batch]
	public void replacementOrderDoesNotChangeTheResult() {
		String[] forward = renameModule(MAIN, OTHER, severalKindsForward());
		assertEquals(MAIN_RENAMED, forward[0]);
		assertEquals(OTHER_RENAMED, forward[1]);
		String[] reverse = renameModule(MAIN, OTHER, severalKindsReverse());
		assertEquals(MAIN_RENAMED, reverse[0]);
		assertEquals(OTHER_RENAMED, reverse[1]);
	}
}
