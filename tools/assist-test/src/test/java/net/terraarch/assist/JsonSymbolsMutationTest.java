package net.terraarch.assist;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Set;

import org.junit.jupiter.api.Test;

/*
 * Behavior tests for the pure-Java JSON symbol scanner.
 * The scanner reads a .tf.json / .tofu.json text (also half typed) and returns the names it defines.
 * r[verify editor.json]  (completion from .tf and .tofu files to JSON names)
 * r[verify parse.json-config]  (JSON config files are indexed)
 */
public class JsonSymbolsMutationTest {

	/** One JSON backslash escape introducer, built this way so no Java unicode escape is involved. */
	private static final String BS = "\\";

	@Test
	void nullAndEmptyTextGiveEmptySymbols() {
		for (String text : new String[] {null, ""}) {
			FileSymbols fs = JsonFileSymbols.scan(text);
			assertNotNull(fs);
			assertTrue(fs.variables.isEmpty());
			assertTrue(fs.locals.isEmpty());
			assertTrue(fs.outputs.isEmpty());
			assertTrue(fs.modules.isEmpty());
			assertTrue(fs.resources.isEmpty());
			assertTrue(fs.data.isEmpty());
		}
	}

	@Test
	void variableDescriptionTypeAndStringDefaultAreScanned() {
		FileSymbols fs = JsonFileSymbols.scan(
				"{\"variable\":{\"region\":{\"description\":\"AWS region\",\"type\":\"string\",\"default\":\"us-east-1\"}}}");
		assertEquals(Set.of("region"), fs.variables.keySet());
		FileSymbols.Sym s = fs.variables.get("region");
		assertEquals("region", s.name);
		assertEquals("AWS region", s.description);
		assertEquals("string", s.type);
		assertEquals("default", s.hasDefault);
	}

	@Test
	void numberBoolAndNullDefaultsSetHasDefault() {
		for (String literal : new String[] {"42", "-3.5e10", "true", "false", "null"}) {
			String json = "{\"variable\":{\"v\":{\"default\":" + literal + "}}}";
			FileSymbols.Sym s = JsonFileSymbols.scan(json).variables.get("v");
			assertNotNull(s, literal);
			assertEquals("default", s.hasDefault, literal);
			assertEquals("", s.description, literal);
			assertEquals("", s.type, literal);
		}
	}

	@Test
	void numberValueUnderAnotherKeyDoesNotSetDefault() {
		FileSymbols fs = JsonFileSymbols.scan("{\"variable\":{\"v\":{\"sensitive\":true,\"nullable\":false}}}");
		FileSymbols.Sym s = fs.variables.get("v");
		assertEquals("", s.hasDefault);
		assertEquals("", s.description);
	}

	@Test
	void moduleSourceIsScanned() {
		FileSymbols fs = JsonFileSymbols.scan("{\"module\":{\"net\":{\"source\":\"./net\"}}}");
		assertEquals(Set.of("net"), fs.modules.keySet());
		assertEquals("./net", fs.modules.get("net").source);
	}

	@Test
	void outputNamesAreScanned() {
		FileSymbols fs = JsonFileSymbols.scan("{\"output\":{\"ip\":{\"value\":\"x\"}}}");
		assertEquals(Set.of("ip"), fs.outputs.keySet());
		assertEquals("ip", fs.outputs.get("ip").name);
	}

	@Test
	void localsAreScannedFromStringAndNumberValues() {
		FileSymbols fs = JsonFileSymbols.scan("{\"locals\":{\"env\":\"prod\",\"n\":3}}");
		assertEquals(Set.of("env", "n"), fs.locals.keySet());
		assertTrue(fs.variables.isEmpty());
	}

	@Test
	void resourceAndDataArgumentNamesAreScanned() {
		FileSymbols fs = JsonFileSymbols.scan(
				"{\"resource\":{\"aws_s3_bucket\":{\"b\":{\"bucket\":\"b1\",\"acl\":\"private\"}}},"
						+ "\"data\":{\"aws_ami\":{\"a\":{\"most_recent\":true,\"owners\":[\"x\"]}}}}");
		assertEquals(Set.of("aws_s3_bucket"), fs.resources.keySet());
		assertEquals(Set.of("b"), fs.resources.get("aws_s3_bucket").keySet());
		assertEquals(Set.of("bucket", "acl"), fs.resources.get("aws_s3_bucket").get("b").argNames);
		assertEquals(Set.of("aws_ami"), fs.data.keySet());
		assertEquals(Set.of("a"), fs.data.get("aws_ami").keySet());
		assertEquals(Set.of("most_recent", "owners"), fs.data.get("aws_ami").get("a").argNames);
	}

	@Test
	void arrayOfBodiesInheritsTheEnclosingRole() {
		FileSymbols res = JsonFileSymbols.scan("{\"resource\":{\"aws_instance\":{\"w\":[{\"ami\":\"x\"}]}}}");
		assertEquals(Set.of("w"), res.resources.get("aws_instance").keySet());
		assertEquals(Set.of("ami"), res.resources.get("aws_instance").get("w").argNames);

		FileSymbols mod = JsonFileSymbols.scan("{\"module\":{\"m\":[{\"source\":\"./net\"}]}}");
		assertEquals("./net", mod.modules.get("m").source);

		FileSymbols var = JsonFileSymbols.scan("{\"variable\":{\"v\":[{\"description\":\"d\",\"type\":\"list\"}]}}");
		assertEquals("d", var.variables.get("v").description);
		assertEquals("list", var.variables.get("v").type);
	}

	@Test
	void arrayOfNestedBlocksDoesNotStopLaterArguments() {
		FileSymbols fs = JsonFileSymbols.scan(
				"{\"resource\":{\"aws_instance\":{\"w\":{\"lifecycle\":[{\"create_before_destroy\":true}],\"ami\":\"a\"}}}}");
		Set<String> args = fs.resources.get("aws_instance").get("w").argNames;
		assertTrue(args.contains("lifecycle"), args.toString());
		assertTrue(args.contains("ami"), args.toString());
	}

	@Test
	void topLevelArrayGivesNoSymbols() {
		FileSymbols fs = JsonFileSymbols.scan("[{\"locals\":{\"a\":\"b\"}}]");
		assertTrue(fs.locals.isEmpty());
		assertTrue(fs.variables.isEmpty());
	}

	@Test
	void escapedNamesAreDecoded() {
		FileSymbols fs = JsonFileSymbols.scan("{\"locals\":{"
				+ "\"a" + BS + "\"b\":\"1\","
				+ "\"c" + BS + BS + "d\":\"2\","
				+ "\"e" + BS + "nf\":\"3\","
				+ "\"g" + BS + "rh\":\"4\","
				+ "\"i" + BS + "tj\":\"5\"}}");
		assertEquals(Set.of("a\"b", "c" + BS + "d", "e\nf", "g\rh", "i\tj"), fs.locals.keySet());
	}

	@Test
	void unicodeEscapesInNamesAndValuesAreDecoded() {
		FileSymbols fs = JsonFileSymbols.scan("{\"variable\":{\"" + BS + "u0076ar\":{\"description\":\""
				+ BS + "u0041" + BS + "u00e9\"}}}");
		assertEquals(Set.of("var"), fs.variables.keySet());
		assertEquals("A\u00e9", fs.variables.get("var").description);
	}

	@Test
	void invalidUnicodeEscapesFallBackToTheLetterU() {
		FileSymbols fs = JsonFileSymbols.scan("{\"locals\":{"
				+ "\"" + BS + "uZZZZ\":\"1\","
				+ "\"" + BS + "u00\":\"2\"}}");
		assertEquals(Set.of("uZZZZ", "u00"), fs.locals.keySet());
	}

	@Test
	void unicodeEscapeWithTooFewCharactersAtEndOfText() {
		FileSymbols fs = JsonFileSymbols.scan("{\"locals\":{\"a" + BS + "u00");
		assertEquals(Set.of("au00"), fs.locals.keySet());
	}

	@Test
	void unicodeEscapeWithExactlyFourCharactersAtEndOfText() {
		FileSymbols fs = JsonFileSymbols.scan("{\"variable\":{\"v\":{\"description\":\"" + BS + "u0041");
		assertEquals("A", fs.variables.get("v").description);
	}

	@Test
	void trailingBackslashAtEndOfTextDoesNotThrow() {
		FileSymbols fs = JsonFileSymbols.scan("{\"locals\":{\"a\":\"x" + BS);
		assertEquals(Set.of("a"), fs.locals.keySet());
	}

	@Test
	void namesLongerThan256CharactersAreTruncated() {
		String longName = "v".repeat(300);
		FileSymbols fs = JsonFileSymbols.scan("{\"variable\":{\"" + longName + "\":{}}}");
		assertEquals(1, fs.variables.size());
		String stored = fs.variables.keySet().iterator().next();
		assertEquals(256, stored.length());
		assertEquals("v".repeat(256), stored);
	}

	@Test
	void commentKeysAreIgnoredEverywhere() {
		FileSymbols fs = JsonFileSymbols.scan(
				"{\"locals\":{\"//\":\"c\",\"a\":\"1\"},"
						+ "\"variable\":{\"//\":{},\"v\":{}},"
						+ "\"output\":{\"//\":{},\"o\":{}},"
						+ "\"module\":{\"//\":{},\"m\":{}},"
						+ "\"resource\":{\"//\":{\"x\":{}},\"t\":{\"//\":{},\"n\":{\"//\":\"c\",\"arg\":\"v\"}}},"
						+ "\"data\":{\"//\":{\"y\":{}},\"d\":{\"//\":{},\"z\":{\"//\":\"c\",\"arg2\":\"v\"}}}}");
		assertEquals(Set.of("a"), fs.locals.keySet());
		assertEquals(Set.of("v"), fs.variables.keySet());
		assertEquals(Set.of("o"), fs.outputs.keySet());
		assertEquals(Set.of("m"), fs.modules.keySet());
		assertEquals(Set.of("t"), fs.resources.keySet());
		assertEquals(Set.of("n"), fs.resources.get("t").keySet());
		assertEquals(Set.of("arg"), fs.resources.get("t").get("n").argNames);
		assertEquals(Set.of("d"), fs.data.keySet());
		assertEquals(Set.of("z"), fs.data.get("d").keySet());
		assertEquals(Set.of("arg2"), fs.data.get("d").get("z").argNames);
	}

	@Test
	void halfTypedJsonStillGivesSymbols() {
		assertEquals("hel",
				JsonFileSymbols.scan("{\"variable\":{\"v\":{\"description\":\"hel").variables.get("v").description);
		assertEquals(Set.of("a"), JsonFileSymbols.scan("{\"locals\":{\"a").locals.keySet());
		FileSymbols fs = JsonFileSymbols.scan("{\"resource\":{\"aws_s3_bucket\":{\"b\":{\"bucket\"");
		assertEquals(Set.of("bucket"), fs.resources.get("aws_s3_bucket").get("b").argNames);
	}

	@Test
	void depthOver32StopsTheScanWithoutThrowing() {
		FileSymbols deepObj = JsonFileSymbols.scan("{".repeat(40) + "\"variable\":{\"v\":{}}}");
		assertTrue(deepObj.variables.isEmpty());
		FileSymbols deepArr = JsonFileSymbols.scan("[".repeat(40) + "{\"locals\":{\"a\":\"b\"}}]");
		assertTrue(deepArr.locals.isEmpty());
	}

	@Test
	void closingBracketsAtDepthZeroAreIgnored() {
		assertEquals(Set.of("a"), JsonFileSymbols.scan("}{\"locals\":{\"a\":\"b\"}}").locals.keySet());
		assertEquals(Set.of("a"), JsonFileSymbols.scan("]{\"locals\":{\"a\":\"b\"}}").locals.keySet());
	}

	@Test
	void stringValuesAreNotTreatedAsKeys() {
		FileSymbols fs = JsonFileSymbols.scan("{\"locals\":{\"a\":\"variable\",\"b\":\"locals\"},\"description\":\"x\"}");
		assertEquals(Set.of("a", "b"), fs.locals.keySet());
		assertTrue(fs.variables.isEmpty());
	}

	@Test
	void commasAndColonsInsideStringsDoNotSplitTokens() {
		FileSymbols fs = JsonFileSymbols.scan("{\"locals\":{\"a:b\":\"x,y\",\"c,d\":\"e:f\"}}");
		assertEquals(Set.of("a:b", "c,d"), fs.locals.keySet());
	}

	@Test
	void tokensAtDepthZeroAreIgnoredWithoutBreakingTheScan() {
		// A comma, colon, string, and number outside any object must not change the depth stack.
		assertEquals(Set.of("a"), JsonFileSymbols.scan(",{\"locals\":{\"a\":\"b\"}}").locals.keySet());
		assertEquals(Set.of("a"), JsonFileSymbols.scan(":{\"locals\":{\"a\":\"b\"}}").locals.keySet());
		assertEquals(Set.of("a"), JsonFileSymbols.scan("\"x\"{\"locals\":{\"a\":\"b\"}}").locals.keySet());
		assertEquals(Set.of("a"), JsonFileSymbols.scan("5{\"locals\":{\"a\":\"b\"}}").locals.keySet());
		assertEquals(Set.of("a"), JsonFileSymbols.scan("true{\"locals\":{\"a\":\"b\"}}").locals.keySet());
	}

	@Test
	void whitespaceBetweenTokensIsIgnored() {
		FileSymbols fs = JsonFileSymbols.scan("{\n\t\"locals\" : {\r\n \"a\" : \"b\" \t}\n}");
		assertEquals(Set.of("a"), fs.locals.keySet());
	}
}
