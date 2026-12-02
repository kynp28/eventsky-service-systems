package com.eventsky.app.db;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Guards the decision to keep business logic out of the database. It reads the migration text only,
 * so it cannot show that PostgreSQL accepts the statements; the app starting with Flyway does that.
 */
class MigrationV3Test {

	private static String read(String name) throws IOException {
		try (var stream = MigrationV3Test.class.getResourceAsStream("/db/migration/" + name)) {
			assertThat(stream).as(name).isNotNull();
			return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
		}
	}

	private static String statementOnly(String sql) {
		return sql.lines().filter(line -> !line.trim().startsWith("--")).reduce("", (all, line) -> all + line + "\n");
	}

	@Test
	void dropTheUpdatedAtFunctionWithItsTriggersAndTheThreeQuotaFunctions() throws IOException {
		String sql = statementOnly(read("V3__remove_plpgsql_business_logic.sql"));

		assertThat(sql).contains("DROP FUNCTION IF EXISTS set_updated_at() CASCADE;",
				"DROP FUNCTION IF EXISTS reserve_ticket_quota(uuid, integer);",
				"DROP FUNCTION IF EXISTS confirm_ticket_quota(uuid, integer);",
				"DROP FUNCTION IF EXISTS release_ticket_quota(uuid, integer);");
	}

	@Test
	void keepTheAppendOnlyGuardAndNotAddAnyNewPlpgsql() throws IOException {
		String sql = statementOnly(read("V3__remove_plpgsql_business_logic.sql"));

		assertThat(sql).doesNotContain("reject_modification").doesNotContain("$$");
		assertThat(sql.toLowerCase()).doesNotContain("plpgsql").doesNotContain("create function").doesNotContain("create or replace function");
	}

	@Test
	void dropOnlyFunctionsThatTheFirstMigrationCreated() throws IOException {
		String first = read("V1__init_schema.sql");

		for (String function : new String[] {"set_updated_at", "reserve_ticket_quota", "confirm_ticket_quota", "release_ticket_quota"}) {
			assertThat(first).contains("CREATE OR REPLACE FUNCTION " + function + "(");
		}
		assertThat(first).contains("CREATE OR REPLACE FUNCTION reject_modification(");
	}
}
