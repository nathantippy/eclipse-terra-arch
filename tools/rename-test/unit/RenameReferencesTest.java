package net.terraarch.refactor.rename;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import com.javanut.terraform.parse.ParseBuffer;

/**
 * Spec rule rename.references: a rename changes the declaration and each reference
 * in the two files of one module folder. The text comes from RenameFieldGatherParse.
 */
public class RenameReferencesTest {

	static final String VARIABLE_MAIN =
			  "variable \"x\" {\n"
			+ "  type = string\n"
			+ "}\n"
			+ "variable \"xy\" {\n"
			+ "  type = string\n"
			+ "}\n"
			+ "resource \"aws_s3_bucket\" \"keep\" {\n"
			+ "  bucket = var.x\n"
			+ "  tags = { note = \"x\" extra = var.xy }\n"
			+ "}\n";

	static final String VARIABLE_OTHER =
			  "output \"also\" {\n"
			+ "  value = var.x\n"
			+ "}\n"
			+ "output \"longer\" {\n"
			+ "  value = var.xy\n"
			+ "}\n";

	static final String VARIABLE_MAIN_RENAMED =
			  "variable \"renamed\" {\n"
			+ "  type = string\n"
			+ "}\n"
			+ "variable \"xy\" {\n"
			+ "  type = string\n"
			+ "}\n"
			+ "resource \"aws_s3_bucket\" \"keep\" {\n"
			+ "  bucket = var.renamed\n"
			+ "  tags = { note = \"x\" extra = var.xy }\n"
			+ "}\n";

	static final String VARIABLE_OTHER_RENAMED =
			  "output \"also\" {\n"
			+ "  value = var.renamed\n"
			+ "}\n"
			+ "output \"longer\" {\n"
			+ "  value = var.xy\n"
			+ "}\n";

	@Test
	// r[verify rename.references]
	public void variableDeclarationAndEachReferenceInTheModuleFolderChange() {
		RenameRequests requests = new RenameRequests();
		requests.addVariableReplacement("x", "renamed");
		ParseBuffer buffer = new ParseBuffer();
		assertEquals(VARIABLE_MAIN_RENAMED,
				HeadlessRename.renameFile(buffer, "/module/main.tf", VARIABLE_MAIN, requests));
		assertEquals(VARIABLE_OTHER_RENAMED,
				HeadlessRename.renameFile(buffer, "/module/other.tf", VARIABLE_OTHER, requests));
	}

	@Test
	// r[verify rename.references]
	public void resourceRenameChangesOnlyTheMatchingType() {
		String main =
				  "resource \"aws_s3_bucket\" \"b\" {\n"
				+ "  bucket = \"b\"\n"
				+ "}\n"
				+ "resource \"aws_sqs_queue\" \"b\" {\n"
				+ "  name = \"b\"\n"
				+ "}\n";
		String other =
				  "output \"s3\" {\n"
				+ "  value = aws_s3_bucket.b.id\n"
				+ "}\n"
				+ "output \"sqs\" {\n"
				+ "  value = aws_sqs_queue.b.id\n"
				+ "}\n";
		RenameRequests requests = new RenameRequests();
		requests.addResourceReplacement("aws_s3_bucket", "b", "bucket_new");
		ParseBuffer buffer = new ParseBuffer();
		assertEquals(
				  "resource \"aws_s3_bucket\" \"bucket_new\" {\n"
				+ "  bucket = \"b\"\n"
				+ "}\n"
				+ "resource \"aws_sqs_queue\" \"b\" {\n"
				+ "  name = \"b\"\n"
				+ "}\n",
				HeadlessRename.renameFile(buffer, "/module/main.tf", main, requests));
		assertEquals(
				  "output \"s3\" {\n"
				+ "  value = aws_s3_bucket.bucket_new.id\n"
				+ "}\n"
				+ "output \"sqs\" {\n"
				+ "  value = aws_sqs_queue.b.id\n"
				+ "}\n",
				HeadlessRename.renameFile(buffer, "/module/other.tf", other, requests));
	}

	@Test
	// r[verify rename.references]
	public void localDeclarationAndEachReferenceChange() {
		// definitionLocal and usageLocal rename when the name matches.
		String main = "locals {\n  name = \"name\"\n}\n";
		String other = "output \"n\" {\n  value = local.name\n}\n";
		RenameRequests requests = new RenameRequests();
		requests.addLocalReplacement("name", "title");
		ParseBuffer buffer = new ParseBuffer();
		assertEquals("locals {\n  title = \"name\"\n}\n",
				HeadlessRename.renameFile(buffer, "/module/main.tf", main, requests));
		assertEquals("output \"n\" {\n  value = local.title\n}\n",
				HeadlessRename.renameFile(buffer, "/module/other.tf", other, requests));
	}

	@Test
	// r[verify rename.references]
	public void dataDeclarationAndEachReferenceChange() {
		String main =
				  "data \"aws_ami\" \"ubuntu\" {\n"
				+ "  most_recent = true\n"
				+ "}\n"
				+ "data \"aws_caller_identity\" \"ubuntu\" {}\n";
		String other =
				  "output \"id\" {\n"
				+ "  value = data.aws_ami.ubuntu.id\n"
				+ "}\n"
				+ "output \"me\" {\n"
				+ "  value = data.aws_caller_identity.ubuntu.account_id\n"
				+ "}\n";
		RenameRequests requests = new RenameRequests();
		requests.addDataReplacement("aws_ami", "ubuntu", "image");
		ParseBuffer buffer = new ParseBuffer();
		assertEquals(
				  "data \"aws_ami\" \"image\" {\n"
				+ "  most_recent = true\n"
				+ "}\n"
				+ "data \"aws_caller_identity\" \"ubuntu\" {}\n",
				HeadlessRename.renameFile(buffer, "/module/main.tf", main, requests));
		assertEquals(
				  "output \"id\" {\n"
				+ "  value = data.aws_ami.image.id\n"
				+ "}\n"
				+ "output \"me\" {\n"
				+ "  value = data.aws_caller_identity.ubuntu.account_id\n"
				+ "}\n",
				HeadlessRename.renameFile(buffer, "/module/other.tf", other, requests));
	}

	@Test
	// r[verify rename.references]
	public void providerAliasDeclarationAndEachReferenceChange() {
		String main =
				  "provider \"aws\" {\n"
				+ "  alias = \"west\"\n"
				+ "  region = \"us-west-1\"\n"
				+ "}\n"
				+ "provider \"google\" {\n"
				+ "  alias = \"west\"\n"
				+ "}\n";
		String other =
				  "resource \"aws_instance\" \"a\" {\n"
				+ "  provider = aws.west\n"
				+ "  ami = \"west\"\n"
				+ "}\n"
				+ "resource \"google_compute_instance\" \"g\" {\n"
				+ "  provider = google.west\n"
				+ "}\n";
		RenameRequests requests = new RenameRequests();
		requests.addProviderReplacement("aws", "west", "east");
		ParseBuffer buffer = new ParseBuffer();
		assertEquals(
				  "provider \"aws\" {\n"
				+ "  alias = \"east\"\n"
				+ "  region = \"us-west-1\"\n"
				+ "}\n"
				+ "provider \"google\" {\n"
				+ "  alias = \"west\"\n"
				+ "}\n",
				HeadlessRename.renameFile(buffer, "/module/main.tf", main, requests));
		assertEquals(
				  "resource \"aws_instance\" \"a\" {\n"
				+ "  provider = aws.east\n"
				+ "  ami = \"west\"\n"
				+ "}\n"
				+ "resource \"google_compute_instance\" \"g\" {\n"
				+ "  provider = google.west\n"
				+ "}\n",
				HeadlessRename.renameFile(buffer, "/module/other.tf", other, requests));
	}

	@Test
	public void missingNameChangesNothing() {
		RenameRequests requests = new RenameRequests();
		requests.addVariableReplacement("absent", "gone");
		ParseBuffer buffer = new ParseBuffer();
		assertEquals(VARIABLE_MAIN,
				HeadlessRename.renameFile(buffer, "/module/main.tf", VARIABLE_MAIN, requests));
		assertEquals(VARIABLE_OTHER,
				HeadlessRename.renameFile(buffer, "/module/other.tf", VARIABLE_OTHER, requests));
	}
}
