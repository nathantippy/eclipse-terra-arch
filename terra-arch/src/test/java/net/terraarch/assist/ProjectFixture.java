package net.terraarch.assist;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

/** A temporary project folder for the tests. */
final class ProjectFixture {
	final File dir;

	ProjectFixture() throws IOException {
		dir = Files.createTempDirectory("ta-assist").toFile();
		dir.deleteOnExit();
		write("main.tf",
				"variable \"region\" {\n  type = string\n  description = \"AWS region\"\n}\n"
				+ "variable \"env\" {\n  default = \"dev\"\n}\n"
				+ "locals {\n  prefix = \"x\"\n  tags = {\n    a = 1\n  }\n}\n"
				+ "locals { second = 2 }\n"
				+ "module \"net\" {\n  source = \"./modules/net\"\n}\n"
				+ "module \"other\" {\n  source = \"terraform-aws-modules/vpc/aws\"\n}\n"
				+ "data \"aws_ami\" \"ubuntu\" {\n  most_recent = true\n}\n"
				+ "data \"aws_caller_identity\" \"me\" {}\n"
				+ "resource \"aws_s3_bucket\" \"logs\" {\n  bucket = \"b\"\n  versioning {\n    enabled = true\n  }\n}\n"
				+ "resource \"aws_s3_bucket\" \"data\" {\n  bucket = \"c\"\n}\n"
				+ "resource \"aws_instance\" \"web\" {\n  ami = data.aws_ami.ubuntu.id\n  tags = { n = aws_s3_bucket.logs.arn }\n}\n");
		write("modules/net/outputs.tf",
				"output \"vpc_id\" {\n  description = \"The VPC id\"\n  value = 1\n}\noutput \"subnet_ids\" {\n  value = []\n}\n");
	}

	void write(String rel, String content) throws IOException {
		File f = new File(dir, rel);
		f.getParentFile().mkdirs();
		Files.write(f.toPath(), content.getBytes(StandardCharsets.UTF_8));
	}

	File file(String name) {
		return new File(dir, name);
	}
}
