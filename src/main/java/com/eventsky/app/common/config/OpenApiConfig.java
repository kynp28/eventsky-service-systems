package com.eventsky.app.common.config;

import com.eventsky.app.common.constants.IdempotencyConstant;
import com.eventsky.app.common.idempotency.Idempotent;
import com.eventsky.app.common.pagination.PageParam;
import com.eventsky.app.common.pagination.PageQuery;
import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.Operation;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.media.ArraySchema;
import io.swagger.v3.oas.models.media.BooleanSchema;
import io.swagger.v3.oas.models.media.Content;
import io.swagger.v3.oas.models.media.IntegerSchema;
import io.swagger.v3.oas.models.media.MediaType;
import io.swagger.v3.oas.models.media.ObjectSchema;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.media.StringSchema;
import io.swagger.v3.oas.models.parameters.HeaderParameter;
import io.swagger.v3.oas.models.parameters.QueryParameter;
import io.swagger.v3.oas.models.responses.ApiResponse;
import io.swagger.v3.oas.models.responses.ApiResponses;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springdoc.core.customizers.OperationCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.MethodParameter;
import org.springframework.web.method.HandlerMethod;

import java.math.BigDecimal;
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
			Map.entry("429", "Too many requests, retry after the seconds given in the Retry-After header"),
			Map.entry("500", "Internal server error"));

	private static final List<Map.Entry<String, String>> IDEMPOTENT_ERROR_STATUS = List.of(
			Map.entry("409", "A request with this Idempotency-Key is still being processed"),
			Map.entry("422", "This Idempotency-Key was already used with a different request body"));

	private static final List<String> PAGE_PARAMETER = List.of("page", "size", "sort");

	@Bean
	OpenAPI openApi() {
		Components component = new Components()
				.addSecuritySchemes(BEARER_SCHEME, new SecurityScheme()
						.type(SecurityScheme.Type.HTTP)
						.scheme("bearer")
						.bearerFormat("JWT"))
				.addSchemas(ERROR_SCHEMA, errorSchema());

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

	/**
	 * Documents what the argument resolvers and the interceptor accept, which springdoc cannot see: the page, size and sort
	 * query parameters of a PageQuery argument, and the Idempotency-Key header of an @Idempotent endpoint.
	 */
	@Bean
	OperationCustomizer sharedRequestRule() {
		return (Operation operation, HandlerMethod handlerMethod) -> {
			for (MethodParameter parameter : handlerMethod.getMethodParameters()) {
				if (PageQuery.class.equals(parameter.getParameterType())) {
					documentPageParameter(operation, parameter.getParameterAnnotation(PageParam.class));
				}
			}
			if (handlerMethod.hasMethodAnnotation(Idempotent.class)) {
				documentIdempotencyKey(operation);
			}
			return operation;
		};
	}

	private static void documentPageParameter(Operation operation, PageParam rule) {
		if (operation.getParameters() != null) {
			operation.getParameters().removeIf(parameter -> PAGE_PARAMETER.contains(parameter.getName()));
		}
		IntegerSchema pageSchema = new IntegerSchema();
		pageSchema.setDefault(PageQuery.DEFAULT_PAGE);
		pageSchema.setMinimum(BigDecimal.ONE);
		IntegerSchema sizeSchema = new IntegerSchema();
		sizeSchema.setDefault(PageQuery.DEFAULT_SIZE);
		sizeSchema.setMinimum(BigDecimal.ONE);
		sizeSchema.setMaximum(BigDecimal.valueOf(PageQuery.MAX_SIZE));
		operation.addParametersItem(new QueryParameter().name("page").description("Page number, starting at 1").schema(pageSchema));
		operation.addParametersItem(new QueryParameter().name("size").description("Page size, 1 to " + PageQuery.MAX_SIZE).schema(sizeSchema));
		operation.addParametersItem(new QueryParameter().name("sort").description(sortDescription(rule)).schema(new ArraySchema().items(new StringSchema())));
	}

	private static String sortDescription(PageParam rule) {
		if (rule == null || rule.sortable().length == 0) {
			return "Sorting is not supported by this endpoint";
		}
		String description = "field or field,asc or field,desc, repeat the parameter to sort by several fields. Sortable: "
				+ String.join(", ", rule.sortable());
		return rule.defaultSort().isBlank() ? description : description + ". Default: " + rule.defaultSort();
	}

	private static void documentIdempotencyKey(Operation operation) {
		operation.addParametersItem(new HeaderParameter()
				.name(IdempotencyConstant.HEADER)
				.required(true)
				.description("A new UUID for each action. Sending the same key and body again returns the first response for 24 hours")
				.schema(new StringSchema().format("uuid")));
		if (operation.getResponses() == null) {
			operation.setResponses(new ApiResponses());
		}
		for (Map.Entry<String, String> error : IDEMPOTENT_ERROR_STATUS) {
			operation.getResponses().putIfAbsent(error.getKey(), new ApiResponse().description(error.getValue()).content(errorContent()));
		}
	}

	private static Content errorContent() {
		return new Content().addMediaType("application/json",
				new MediaType().schema(new Schema<>().$ref("#/components/schemas/" + ERROR_SCHEMA)));
	}

	private static Schema<?> errorSchema() {
		return new ObjectSchema()
				.addProperty("success", new BooleanSchema().example(false))
				.addProperty("message", new StringSchema().example("Authentication required"))
				.addProperty("code", new StringSchema().example("UNAUTHORIZED"));
	}
}
