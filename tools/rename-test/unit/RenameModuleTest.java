package net.terraarch.refactor.rename;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import com.javanut.terraform.parse.ParseBuffer;

/**
 * Spec rules rename.references and rename.batch for a module name.
 * RenameRequests.addModuleReplacement stores a null namespace, and
 * RenameFieldGatherParse.usageModule passes that null to
 * AppendableBuilderReader.isEqual.
 */
public class RenameModuleTest {

	static final String MODULE_MAIN =
			  "module \"net\" {\n"
			+ "  source = \"./net\"\n"
			+ "}\n"
			+ "module \"network_old\" {\n"
			+ "  source = \"./old\"\n"
			+ "}\n"
			+ "module \"netx\" {\n"
			+ "  source = \"./netx\"\n"
			+ "}\n";

	static final String MODULE_OTHER =
			  "output \"vpc\" {\n"
			+ "  value = module.net.vpc_id\n"
			+ "}\n"
			+ "output \"id\" {\n"
			+ "  value = module.net.id\n"
			+ "}\n"
			+ "output \"old\" {\n"
			+ "  value = module.network_old.vpc_id\n"
			+ "}\n"
			+ "output \"netx\" {\n"
			+ "  value = module.netx.id\n"
			+ "}\n";

	static final String MODULE_MAIN_RENAMED =
			  "module \"network\" {\n"
			+ "  source = \"./net\"\n"
			+ "}\n"
			+ "module \"network_old\" {\n"
			+ "  source = \"./old\"\n"
			+ "}\n"
			+ "module \"netx\" {\n"
			+ "  source = \"./netx\"\n"
			+ "}\n";

	static final String MODULE_OTHER_RENAMED =
			  "output \"vpc\" {\n"
			+ "  value = module.network.vpc_id\n"
			+ "}\n"
			+ "output \"id\" {\n"
			+ "  value = module.network.id\n"
			+ "}\n"
			+ "output \"old\" {\n"
			+ "  value = module.network_old.vpc_id\n"
			+ "}\n"
			+ "output \"netx\" {\n"
			+ "  value = module.netx.id\n"
			+ "}\n";

	static final String BATCH_MAIN =
			  "variable \"x\" {\n"
			+ "  type = string\n"
			+ "}\n"
			+ "module \"net\" {\n"
			+ "  source = \"./net\"\n"
			+ "  label = var.x\n"
			+ "}\n"
			+ "module \"network_old\" {\n"
			+ "  source = \"./old\"\n"
			+ "}\n"
			+ "module \"netx\" {\n"
			+ "  source = \"./netx\"\n"
			+ "}\n";

	static final String BATCH_OTHER =
			  "output \"vpc\" {\n"
			+ "  value = module.net.vpc_id\n"
			+ "}\n"
			+ "output \"id\" {\n"
			+ "  value = module.net.id\n"
			+ "}\n"
			+ "output \"old\" {\n"
			+ "  value = module.network_old.vpc_id\n"
			+ "}\n"
			+ "output \"netx\" {\n"
			+ "  value = module.netx.id\n"
			+ "}\n"
			+ "output \"v\" {\n"
			+ "  value = var.x\n"
			+ "}\n";

	static final String BATCH_MAIN_RENAMED =
			  "variable \"renamed\" {\n"
			+ "  type = string\n"
			+ "}\n"
			+ "module \"network\" {\n"
			+ "  source = \"./net\"\n"
			+ "  label = var.renamed\n"
			+ "}\n"
			+ "module \"network_old\" {\n"
			+ "  source = \"./old\"\n"
			+ "}\n"
			+ "module \"netx\" {\n"
			+ "  source = \"./netx\"\n"
			+ "}\n";

	static final String BATCH_OTHER_RENAMED =
			  "output \"vpc\" {\n"
			+ "  value = module.network.vpc_id\n"
			+ "}\n"
			+ "output \"id\" {\n"
			+ "  value = module.network.id\n"
			+ "}\n"
			+ "output \"old\" {\n"
			+ "  value = module.network_old.vpc_id\n"
			+ "}\n"
			+ "output \"netx\" {\n"
			+ "  value = module.netx.id\n"
			+ "}\n"
			+ "output \"v\" {\n"
			+ "  value = var.renamed\n"
			+ "}\n";

	@Test
	// r[verify rename.references]
	public void moduleDeclarationAndEachReferenceInTheModuleFolderChange() {
		RenameRequests requests = new RenameRequests();
		requests.addModuleReplacement("net", "network");
		ParseBuffer buffer = new ParseBuffer();
		assertEquals(MODULE_MAIN_RENAMED,
				HeadlessRename.renameFile(buffer, "/module/main.tf", MODULE_MAIN, requests));
		assertEquals(MODULE_OTHER_RENAMED,
				HeadlessRename.renameFile(buffer, "/module/other.tf", MODULE_OTHER, requests));
	}

	@Test
	// r[verify rename.batch]
	public void moduleAndVariableRenameInOneOperation() {
		RenameRequests requests = new RenameRequests();
		requests.addModuleReplacement("net", "network");
		requests.addVariableReplacement("x", "renamed");
		ParseBuffer buffer = new ParseBuffer();
		assertEquals(BATCH_MAIN_RENAMED,
				HeadlessRename.renameFile(buffer, "/module/main.tf", BATCH_MAIN, requests));
		assertEquals(BATCH_OTHER_RENAMED,
				HeadlessRename.renameFile(buffer, "/module/other.tf", BATCH_OTHER, requests));
	}
}
