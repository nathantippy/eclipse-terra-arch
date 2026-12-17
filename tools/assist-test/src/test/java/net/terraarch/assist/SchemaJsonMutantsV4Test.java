package net.terraarch.assist;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.Reader;
import java.io.StringReader;

import org.junit.jupiter.api.Test;

/**
 * Exact schema trees for JSON lines that the last mutation run left alive.
 * A one-character reader forces the buffer to refill on every character.
 */
class SchemaJsonMutantsV4Test {

	private static final String NESTED = "{"
			+ "\"format_version\":[ true, false, null, 1 ],"
			+ "\"extra\":{},"
			+ "\"list\":[ ],"
			+ "\"provider_schemas\":{"
			+ "\"registry.example/acme/demo\":{"
			+ "\"provider\":{ },"
			+ "\"resource_schemas\":{"
			+ "\"demo_thing\":{\"block\":{\"attributes\":{"
			+ "\"q\":{\"type\":\"s\u0000t\",\"description\":\"A\\u0041\",\"optional\":true},"
			+ "\"top\":{\"type\":[\"object\",{"
			+ "\"l1\":[\"object\",{\"l2\":[\"object\",{\"l3\":[\"object\",{\"l4\":\"string\"}]}]}]"
			+ "}],\"computed\":true},"
			+ "\"nest\":{\"nested_type\":{}}"
			+ "}}}"
			+ "},"
			+ "\"data_source_schemas\":{}"
			+ "}}}";

	@Test
	void nestedObjectsProvidersAndScalarsAreExact() throws IOException {
		Schema s = SchemaJson.parse(new OneChar(NESTED));
		assertEquals("registry.example/acme/demo", s.providers.get("demo"));
		assertEquals(1, s.providers.size());
		assertEquals("s\u0000t", s.resource("demo_thing").attrs.get("q").type);
		assertEquals("AA", s.resource("demo_thing").attrs.get("q").description);
		assertTrue(s.resource("demo_thing").attrs.get("q").optional);
		assertEquals("optional", s.resource("demo_thing").attrs.get("q").flags());

		Schema.Attr top = s.resource("demo_thing").attrs.get("top");
		assertEquals("object", top.type);
		assertEquals("computed", top.flags());
		Schema.Attr l1 = top.objectAttrs.attrs.get("l1");
		Schema.Attr l2 = l1.objectAttrs.attrs.get("l2");
		Schema.Attr l3 = l2.objectAttrs.attrs.get("l3");
		Schema.Attr l4 = l3.objectAttrs.attrs.get("l4");
		assertEquals("object", l1.type);
		assertEquals("object", l2.type);
		assertEquals("object", l3.type);
		assertEquals("string", l4.type);
		assertNull(l4.objectAttrs);
		assertEquals("object", s.resource("demo_thing").attrs.get("nest").type);
		assertTrue(s.dataSources.isEmpty());
	}

	@Test
	void emptyObjectsAndEmptyListsParse() throws IOException {
		String json = "{ \"provider_schemas\" : { } , \"other\" : [ ] }";
		Schema s = SchemaJson.parse(new StringReader(json));
		assertEquals(0, s.resources.size());
		assertEquals(0, s.providers.size());
		assertEquals(0, s.dataSources.size());

		String typed = "{\"provider_schemas\":{\"ab\":{\"resource_schemas\":{\"t\":{\"block\":{\"attributes\":{"
				+ "\"k\":{\"type\":[ \"list\" , \"string\" ],\"optional\":false,\"computed\":false}"
				+ "}}}}}}}";
		Schema t = SchemaJson.parse(new OneChar(typed));
		assertEquals("list(string)", t.resource("t").attrs.get("k").type);
		assertEquals("", t.resource("t").attrs.get("k").flags());
		assertEquals("ab", t.providers.get("ab"));
	}

	@Test
	void emptyInputNamesTheMissingBrace() {
		IOException ex = assertThrows(IOException.class, () -> SchemaJson.parse(new StringReader("")));
		assertEquals("JSON: expected '{' but found '" + (char) -1 + "'", ex.getMessage());
	}

	@Test
	void aNullDescriptionStaysEmpty() throws IOException {
		String json = "{\"provider_schemas\":{\"p\":{\"resource_schemas\":{\"t\":{\"block\":{\"attributes\":{"
				+ "\"d\":{\"type\":\"string\",\"description\":null}"
				+ "}}}}}}}";
		Schema s = SchemaJson.parse(new StringReader(json));
		assertEquals("", s.resource("t").attrs.get("d").description);
		assertEquals("string", s.resource("t").attrs.get("d").type);
	}

	/** Reads one character each time so the parser must refill the buffer. */
	private static final class OneChar extends Reader {
		private final String text;
		private int i;

		OneChar(String text) {
			this.text = text;
		}

		public int read(char[] cbuf, int off, int len) {
			if (i >= text.length()) {
				return -1;
			}
			cbuf[off] = text.charAt(i);
			i++;
			return 1;
		}

		public void close() {
		}
	}
}
