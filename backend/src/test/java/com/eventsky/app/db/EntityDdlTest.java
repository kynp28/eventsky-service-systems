package com.eventsky.app.db;

import com.eventsky.app.modules.auth.entity.AuthToken;
import com.eventsky.app.modules.auth.entity.RefreshToken;
import com.eventsky.app.modules.user.entity.User;
import org.hibernate.boot.MetadataSources;
import org.hibernate.boot.registry.StandardServiceRegistry;
import org.hibernate.boot.registry.StandardServiceRegistryBuilder;
import org.hibernate.boot.spi.MetadataImplementor;
import org.hibernate.dialect.PostgreSQLDialect;
import org.hibernate.mapping.Column;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Asks Hibernate, without a database connection, which SQL type it expects for each mapped column. Schema validation compares the same
 * expectation with the real columns when the app starts, so a mismatch with the V1 migration shows up here first.
 */
class EntityDdlTest {

	private static Map<String, String> columnType(Class<?> entity) {
		try (StandardServiceRegistry registry = new StandardServiceRegistryBuilder()
				.applySetting("hibernate.dialect", PostgreSQLDialect.class.getName())
				.applySetting("hibernate.boot.allow_jdbc_metadata_access", "false")
				.build()) {
			MetadataImplementor metadata = (MetadataImplementor) new MetadataSources(registry).addAnnotatedClass(User.class)
					.addAnnotatedClass(AuthToken.class).addAnnotatedClass(RefreshToken.class).buildMetadata();
			Map<String, String> type = new LinkedHashMap<>();
			for (Column column : metadata.getEntityBinding(entity.getName()).getTable().getColumns()) {
				type.put(column.getName(), column.getSqlType(metadata));
			}
			return type;
		}
	}

	@Test
	void expectTheSameColumnTypesForUsersAsTheMigration() {
		Map<String, String> type = columnType(User.class);

		assertThat(type).containsEntry("email", "citext");
		assertThat(type).containsEntry("status", "user_status");
		assertThat(type).containsEntry("system_role", "system_role");
		assertThat(type).containsEntry("failed_login_count", "smallint");
	}

	@Test
	void expectTheSameColumnTypesForAuthTokensAsTheMigration() {
		Map<String, String> type = columnType(AuthToken.class);

		assertThat(type).containsEntry("type", "auth_token_type");
	}

	@Test
	void expectTheSameColumnTypesForRefreshTokensAsTheMigration() {
		Map<String, String> type = columnType(RefreshToken.class);

		assertThat(type).containsEntry("id", "uuid").containsEntry("user_id", "uuid").containsEntry("family_id", "uuid");
		assertThat(type).containsEntry("token_hash", "varchar(255)");
	}
}
