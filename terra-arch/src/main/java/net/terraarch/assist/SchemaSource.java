/*
 * Asks for a project provider schema and always returns at once.
 * When the schema is not ready, the result says why.
 */
package net.terraarch.assist;

import java.io.File;

/** Gives the provider schema of a project folder without ever blocking the caller. */
public interface SchemaSource {

	enum State { READY, LOADING, NOT_INITIALIZED, NO_CLI, FAILED }

	final class Result {
		public final State state;
		public final Schema schema;      // only when READY
		public final String message;     // short text for the user

		public Result(State state, Schema schema, String message) {
			this.state = state;
			this.schema = schema;
			this.message = message;
		}
	}

	/** Returns at once. When the schema is not ready the result says why. */
	Result get(File projectFolder);

	/** A source that never has a schema. */
	SchemaSource NONE = f -> new Result(State.NOT_INITIALIZED, null, "No provider schema");
}
