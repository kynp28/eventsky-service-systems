package com.eventsky.app.db;

import com.eventsky.app.modules.auth.constant.AuthTokenType;
import com.eventsky.app.modules.auth.entity.AuthToken;
import com.eventsky.app.modules.auth.entity.RefreshToken;
import com.eventsky.app.modules.notification.constant.NotificationType;
import com.eventsky.app.modules.notification.service.NotificationService;
import com.eventsky.app.modules.user.constant.SystemRole;
import com.eventsky.app.modules.user.constant.UserStatus;
import com.eventsky.app.modules.user.entity.User;
import jakarta.persistence.Column;
import jakarta.persistence.Table;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Reads the real V1 migration, so the entities, the Java enums and the notification insert cannot drift from the database without a test
 * failing. It cannot show that Hibernate accepts the column types (citext, PostgreSQL enums); only starting the app against PostgreSQL does.
 */
class EntitySchemaTest {

	private static final String MIGRATION = "/db/migration/V1__init_schema.sql";

	private static String migration() throws IOException {
		try (var stream = EntitySchemaTest.class.getResourceAsStream(MIGRATION)) {
			assertThat(stream).as(MIGRATION).isNotNull();
			return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
		}
	}

	private static List<String> enumValue(String typeName) throws IOException {
		Matcher matcher = Pattern.compile("CREATE TYPE " + typeName + " AS ENUM \\(([^)]*)\\)").matcher(migration());
		assertThat(matcher.find()).as("enum " + typeName).isTrue();
		return Arrays.stream(matcher.group(1).split(",")).map(value -> value.trim().replace("'", "")).toList();
	}

	private static String tableBody(String table) throws IOException {
		Matcher matcher = Pattern.compile("CREATE TABLE " + table + " \\((.*?)\\n\\);", Pattern.DOTALL).matcher(migration());
		assertThat(matcher.find()).as("table " + table).isTrue();
		return matcher.group(1);
	}

	private static List<String> mappedColumn(Class<?> entity) {
		List<String> column = new ArrayList<>();
		for (Field field : entity.getDeclaredFields()) {
			Column annotation = field.getAnnotation(Column.class);
			if (annotation != null) {
				column.add(annotation.name());
			}
		}
		return column;
	}

	private static void assertEntityMatchesTable(Class<?> entity) throws IOException {
		String body = tableBody(entity.getAnnotation(Table.class).name());
		List<String> mapped = mappedColumn(entity);

		for (String column : mapped) {
			assertThat(body).as(entity.getSimpleName() + "." + column).containsPattern("(?m)^\\s+" + column + "\\s");
		}
		for (String line : body.split("\n")) {
			String[] part = line.trim().split("\\s+");
			boolean isColumn = part.length > 1 && !part[0].isEmpty() && !List.of("PRIMARY", "UNIQUE", "CONSTRAINT", "CHECK", "FOREIGN").contains(part[0]);
			boolean mustBeFilled = isColumn && line.contains("NOT NULL") && !line.contains("DEFAULT") && !line.contains("PRIMARY KEY");
			if (mustBeFilled) {
				assertThat(mapped).as(entity.getSimpleName() + " must fill NOT NULL column without a default: " + part[0]).contains(part[0]);
			}
		}
	}

	@Test
	void mapUserEntityOnlyToColumnsThatExistAndFillEveryRequiredOne() throws IOException {
		assertEntityMatchesTable(User.class);
	}

	@Test
	void mapAuthTokenEntityOnlyToColumnsThatExistAndFillEveryRequiredOne() throws IOException {
		assertEntityMatchesTable(AuthToken.class);
	}

	@Test
	void mapRefreshTokenEntityOnlyToColumnsThatExistAndFillEveryRequiredOne() throws IOException {
		assertEntityMatchesTable(RefreshToken.class);
	}

	@Test
	void keepTheUserEmailAsCitextBecauseTheEntityLowerCasesInsteadOfRelyingOnTheQueryType() throws IOException {
		assertThat(tableBody("users")).containsPattern("(?m)^\\s+email\\s+citext\\s");
	}

	@Test
	void keepJavaEnumsEqualToTheDatabaseEnums() throws IOException {
		assertThat(Arrays.stream(UserStatus.values()).map(Enum::name).toList()).containsExactlyElementsOf(enumValue("user_status"));
		assertThat(Arrays.stream(SystemRole.values()).map(Enum::name).toList()).containsExactlyElementsOf(enumValue("system_role"));
		assertThat(Arrays.stream(AuthTokenType.values()).map(Enum::name).toList()).containsExactlyElementsOf(enumValue("auth_token_type"));
		assertThat(Arrays.stream(NotificationType.values()).map(Enum::name).toList()).containsExactlyElementsOf(enumValue("notification_type"));
	}

	@Test
	void insertOnlyColumnsThatExistInTheNotificationsTableAndFillEveryRequiredOne() throws IOException {
		String body = tableBody("notifications");
		Matcher insert = Pattern.compile("INSERT INTO notifications \\(([^)]*)\\)").matcher(NotificationService.INSERT_SQL);
		assertThat(insert.find()).isTrue();
		List<String> inserted = Arrays.stream(insert.group(1).split(",")).map(String::trim).toList();

		for (String column : inserted) {
			assertThat(body).as("column " + column).containsPattern("(?m)^\\s+" + column + "\\s");
		}
		for (String line : body.split("\n")) {
			String name = line.trim().split("\\s+")[0];
			if (line.contains("NOT NULL") && !line.contains("DEFAULT") && !line.contains("PRIMARY KEY")) {
				assertThat(inserted).as("required column " + name).contains(name);
			}
		}
		assertThat(NotificationService.INSERT_SQL).contains("CAST(:type AS notification_type)", "CAST(:channel AS notification_channel)");
	}
}
