package net.terraarch.assist;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.io.IOException;
import java.io.StringReader;
import java.nio.file.Files;
import java.util.List;

import org.junit.jupiter.api.Test;

/**
 * Exact proposal lists for completion lines that the last mutation run left alive.
 */
class CompletionEngineMutantsV4Test {

	private static File dir() throws IOException {
		File d = Files.createTempDirectory("ta-v4-ce").toFile();
		d.deleteOnExit();
		return d;
	}

	private static CompletionEngine.Result at(String text, Schema schema) throws IOException {
		int mark = text.indexOf('§');
		String body = text.replace("§", "");
		int offset = mark < 0 ? body.length() : mark;
		File folder = dir();
		SchemaSource source = schema == null
				? SchemaSource.NONE
				: f -> new SchemaSource.Result(SchemaSource.State.READY, schema, "ok");
		return new CompletionEngine(source).compute(body, offset, new File(folder, "cur.tf"));
	}

	private static Schema schema() throws IOException {
		return SchemaJson.parse(new StringReader(CompletionEngineTest.SCHEMA_JSON));
	}

	@Test
	// r[verify assist.var-names]
	void prefixEdgesReturnOneName() throws IOException {
		String head = "variable \"a\" {}\nvariable \"z\" {}\nvariable \"A\" {}\n"
				+ "variable \"Z\" {}\nvariable \"n0\" {}\nvariable \"n9\" {}\nvariable \"r9\" {}\n";
		assertEquals(List.of("a", "A"), at(head + "x = var.a§", null).texts());
		assertEquals(List.of("z", "Z"), at(head + "x = var.z§", null).texts());
		assertEquals(List.of("a", "A"), at(head + "x = var.A§", null).texts());
		assertEquals(List.of("z", "Z"), at(head + "x = var.Z§", null).texts());
		assertEquals(List.of("n0"), at(head + "x = var.n0§", null).texts());
		assertEquals(List.of("n9"), at(head + "x = var.n9§", null).texts());
		assertEquals(List.of("r9"), at(head + "x = var.r9§", null).texts());
	}

	@Test
	// r[verify assist.code-only]
	void nullTextAndTheStartOfTheBufferAreExact() throws IOException {
		CompletionEngine engine = new CompletionEngine(SchemaSource.NONE);
		CompletionEngine.Result nil = engine.compute(null, 4, null);
		assertFalse(nil.recognized);
		assertEquals(0, nil.replaceStart);
		assertEquals(0, nil.replaceLength);
		assertEquals(List.of(), nil.texts());
		assertNull(nil.note);

		String named = "variable \"region\" {}\nvar.";
		CompletionEngine.Result start = at(named + "§", null);
		assertTrue(start.recognized);
		assertEquals(List.of("region"), start.texts());
		assertEquals(0, at("§", null).replaceStart);

		CompletionEngine.Result dot = engine.compute(".", 1, new File(dir(), "cur.tf"));
		assertTrue(dot.recognized);
		assertEquals(List.of(), dot.texts());
		assertEquals(0, dot.replaceLength);
	}

	@Test
	void aDigitChainIsNotAName() throws IOException {
		CompletionEngine.Result zero = at("x = 0.ab§", null);
		assertTrue(zero.recognized);
		assertEquals(List.of(), zero.texts());
		assertEquals(0, zero.replaceLength);
		assertNull(zero.note);

		CompletionEngine.Result nine = at("x = 9.ab§", null);
		assertTrue(nine.recognized);
		assertEquals(List.of(), nine.texts());
		assertEquals(0, nine.replaceLength);

		CompletionEngine.Result one = at("variable \"region\" {}\nx = 1.ab§", null);
		assertEquals(List.of(), one.texts());
		assertEquals(0, one.replaceLength);
	}

	@Test
	void aChainThatStartsAtAParenOrQuoteIsEmpty() throws IOException {
		String head = "variable \"region\" {}\n";
		CompletionEngine.Result paren = at(head + "x = )var.§", null);
		assertTrue(paren.recognized);
		assertEquals(List.of(), paren.texts());
		assertEquals(0, paren.replaceLength);

		CompletionEngine.Result quote = at(head + "x = \"a\"var.§", null);
		assertTrue(quote.recognized);
		assertEquals(List.of(), quote.texts());
		assertEquals(0, quote.replaceLength);
	}

	@Test
	void oneBracketGroupOfLengthTwoHundredStillCompletes() throws IOException {
		Schema schema = schema();
		String body200 = "0".repeat(198);
		String ok = "x = aws_s3_bucket.logs.versioning[" + body200 + "].§";
		assertEquals(200, ("[" + body200 + "]").length());
		assertEquals(List.of("enabled", "mfa_delete"), at(ok, schema).texts());

		String body201 = "0".repeat(199);
		String bad = "x = aws_s3_bucket.logs.versioning[" + body201 + "].§";
		assertEquals(201, ("[" + body201 + "]").length());
		assertEquals(List.of(), at(bad, schema).texts());
	}

	@Test
	void dataSelfAndAShortResourceHeader() throws IOException {
		Schema schema = schema();
		CompletionEngine.Result data = at(
				"data \"aws_ami\" \"ubuntu\" {\n  x = self.§\n}", schema);
		assertEquals(List.of("id", "most_recent", "name"), data.texts());

		CompletionEngine.Result oneLabel = at(
				"resource \"aws_instance\" {\n  x = §\n}", schema);
		assertFalse(oneLabel.texts().contains("self."));

		CompletionEngine.Result self = at(
				"resource \"aws_instance\" {\n  x = self.§\n}", schema);
		assertEquals(List.of(), self.texts());
	}

	@Test
	void aFourthDataSegmentThatTheSchemaDoesNotKnowIsEmpty() throws IOException {
		Schema schema = schema();
		assertEquals(List.of("id", "most_recent", "name"), at("x = data.aws_ami.ubuntu.§", schema).texts());
		CompletionEngine.Result bogus = at("x = data.aws_ami.ubuntu.bogus.§", schema);
		assertTrue(bogus.recognized);
		assertEquals(List.of(), bogus.texts());
	}

	@Test
	void emptyTypeDetailsUseFlagsOrDescriptionAlone() throws IOException {
		String json = "{\"provider_schemas\":{\"registry.example/acme/demo\":{\"resource_schemas\":{\"demo_thing\":{\"block\":{\"attributes\":{"
				+ "\"only_req\":{\"required\":true},"
				+ "\"only_desc\":{\"description\":\"Hello\"}"
				+ "}}}}}}}";
		Schema schema = SchemaJson.parse(new StringReader(json));
		CompletionEngine.Result r = at("x = demo_thing.inst.§", schema);
		assertEquals("required", item(r, "only_req").detail);
		assertEquals("Hello", item(r, "only_desc").detail);
		assertEquals("only_req", item(r, "only_req").text);
		assertEquals("only_desc  -  Hello", item(r, "only_desc").display);
	}

	private static CompletionEngine.Candidate item(CompletionEngine.Result r, String text) {
		for (CompletionEngine.Candidate c : r.items) {
			if (c.text.equals(text)) {
				return c;
			}
		}
		throw new AssertionError(r.texts().toString());
	}
}
