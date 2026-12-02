package com.eventsky.app.db;

import com.eventsky.app.modules.auth.entity.AuthTokenEntity;
import com.eventsky.app.modules.user.entity.UserEntity;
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
			MetadataImplementor metadata = (MetadataImplementor) new MetadataSources(registry).addAnnotatedClass(UserEntity.class)
					.addAnnotatedClass(AuthTokenEntity.class).buildMetadata();
			Map<String, String> type = new LinkedHashMap<>();
			for (Column column : metadata.getEntityBinding(entity.getName()).getTable().getColumns()) {
				type.put(column.getName(), column.getSqlType(metadata));
			}
			return type;
		}
	}

	@Test
	void expectTheSameColumnTypesForUsersAsTheMigration() {
		Map<String, String> type = columnType(UserEntity.class);

		assertThat(type).containsEntry("email", "citext");
		assertThat(type).containsEntry("status", "user_status");
		assertThat(type).containsEntry("system_role", "system_role");
	}

	@Test
	void expectTheSameColumnTypesForAuthTokensAsTheMigration() {
		Map<String, String> type = columnType(AuthTokenEntity.class);

		assertThat(type).containsEntry("type", "auth_token_type");
	}
}
