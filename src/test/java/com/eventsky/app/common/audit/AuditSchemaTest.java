package com.eventsky.app.common.audit;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Reads the real V1 migration, so the Java enums and the insert columns cannot drift from the database without a test failing.
 * Nothing here can catch a wrong column type, which only shows when the insert runs against PostgreSQL.
 */
class AuditSchemaTest {

	private static final String MIGRATION = "/db/migration/V1__init_schema.sql";

	private static String migration() throws IOException {
		try (var stream = AuditSchemaTest.class.getResourceAsStream(MIGRATION)) {
			assertThat(stream).as(MIGRATION).isNotNull();
			return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
		}
	}

	private static List<String> enumValue(String sql, String typeName) {
		Matcher matcher = Pattern.compile("CREATE TYPE " + typeName + " AS ENUM \\(([^)]*)\\)").matcher(sql);
		assertThat(matcher.find()).as("enum " + typeName).isTrue();
		return Arrays.stream(matcher.group(1).split(",")).map(value -> value.trim().replace("'", "")).toList();
	}

	@Test
	void keepAuditActionEqualToTheDatabaseEnum() throws IOException {
		assertThat(Arrays.stream(AuditAction.values()).map(Enum::name).toList()).containsExactlyElementsOf(enumValue(migration(), "audit_action"));
	}

	@Test
	void keepAuditTargetTypeEqualToTheDatabaseEnum() throws IOException {
		assertThat(Arrays.stream(AuditTargetType.values()).map(Enum::name).toList())
				.containsExactlyElementsOf(enumValue(migration(), "audit_target_type"));
	}

	@Test
	void insertOnlyColumnsThatExistInTheAuditLogsTable() throws IOException {
		Matcher table = Pattern.compile("CREATE TABLE audit_logs \\((.*?)\\n\\);", Pattern.DOTALL).matcher(migration());
		assertThat(table.find()).as("table audit_logs").isTrue();
		Matcher insert = Pattern.compile("INSERT INTO audit_logs \\(([^)]*)\\)").matcher(AuditService.INSERT_SQL);
		assertThat(insert.find()).isTrue();

		for (String column : insert.group(1).split(",")) {
			assertThat(table.group(1)).as("column " + column.trim()).containsPattern("(?m)^\\s+" + column.trim() + "\\s");
		}
	}

	@Test
	void fillEveryNotNullColumnWithoutADefault() throws IOException {
		Matcher table = Pattern.compile("CREATE TABLE audit_logs \\((.*?)\\n\\);", Pattern.DOTALL).matcher(migration());
		assertThat(table.find()).isTrue();

		List<String> requiredColumn = Arrays.stream(table.group(1).split("\n"))
				.map(String::trim)
				.filter(line -> line.contains("NOT NULL") && !line.contains("DEFAULT"))
				.map(line -> line.split("\\s+")[0])
				.toList();

		assertThat(requiredColumn).containsExactlyInAnyOrder("action", "target_type");
		requiredColumn.forEach(column -> assertThat(AuditService.INSERT_SQL).contains(column));
	}
}
