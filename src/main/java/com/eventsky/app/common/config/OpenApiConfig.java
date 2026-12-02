package com.eventsky.app.common.config;

import com.eventsky.app.common.response.ApiError;
import io.swagger.v3.core.converter.ModelConverters;
import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.Operation;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.media.BooleanSchema;
import io.swagger.v3.oas.models.media.Content;
import io.swagger.v3.oas.models.media.MediaType;
import io.swagger.v3.oas.models.media.ObjectSchema;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.responses.ApiResponse;
import io.swagger.v3.oas.models.responses.ApiResponses;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springdoc.core.customizers.OperationCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.method.HandlerMethod;

import java.util.List;
import java.util.Map;

@Configuration
public class OpenApiConfig {

	static final String BEARER_SCHEME = "bearerAuth";
	static final String ERROR_SCHEMA = "ApiErrorResponse";

	private static final List<Map.Entry<String, String>> ERROR_STATUS = List.of(
			Map.entry("400", "Validation failed or malformed request"),
			Map.entry("401", "Authentication required"),
			Map.entry("403", "Access denied"),
			Map.entry("404", "Resource not found"),
			Map.entry("500", "Internal server error"));

	@Bean
	OpenAPI openApi() {
		Components component = new Components()
				.addSecuritySchemes(BEARER_SCHEME, new SecurityScheme()
						.type(SecurityScheme.Type.HTTP)
						.scheme("bearer")
						.bearerFormat("JWT"))
				.addSchemas(ERROR_SCHEMA, errorSchema());
		ModelConverters.getInstance().readAll(ApiError.class).forEach(component::addSchemas);

		return new OpenAPI()
				.info(new Info()
						.title("Eventsky Service Core API")
						.version("v1")
						.description("Event Management System REST API"))
				.components(component)
				.addSecurityItem(new SecurityRequirement().addList(BEARER_SCHEME));
	}

	/**
	 * Every endpoint can fail the same way through GlobalExceptionHandler, so the error responses are added here
	 * once instead of annotating each controller method. A response a method already declares is kept.
	 */
	@Bean
	OperationCustomizer standardErrorResponse() {
		return (Operation operation, HandlerMethod handlerMethod) -> {
			if (operation.getResponses() == null) {
				operation.setResponses(new ApiResponses());
			}
			for (Map.Entry<String, String> error : ERROR_STATUS) {
				operation.getResponses().putIfAbsent(error.getKey(),
						new ApiResponse().description(error.getValue()).content(errorContent()));
			}
			return operation;
		};
	}

	private static Content errorContent() {
		return new Content().addMediaType("application/json",
				new MediaType().schema(new Schema<>().$ref("#/components/schemas/" + ERROR_SCHEMA)));
	}

	private static Schema<?> errorSchema() {
		return new ObjectSchema()
				.addProperty("success", new BooleanSchema().example(false))
				.addProperty("error", new Schema<>().$ref("#/components/schemas/ApiError"));
	}
}
