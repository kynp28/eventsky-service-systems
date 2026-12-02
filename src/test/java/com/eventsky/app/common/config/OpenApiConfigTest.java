package com.eventsky.app.common.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.Operation;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.responses.ApiResponse;
import io.swagger.v3.oas.models.responses.ApiResponses;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class OpenApiConfigTest {

	private final OpenApiConfig config = new OpenApiConfig();

	@Test
	void declareBearerJwtSchemeAndRequireItGlobally() {
		OpenAPI openApi = config.openApi();

		SecurityScheme scheme = openApi.getComponents().getSecuritySchemes().get("bearerAuth");
		assertThat(scheme.getType()).isEqualTo(SecurityScheme.Type.HTTP);
		assertThat(scheme.getScheme()).isEqualTo("bearer");
		assertThat(scheme.getBearerFormat()).isEqualTo("JWT");
		assertThat(openApi.getSecurity()).hasSize(1);
		assertThat(openApi.getSecurity().get(0)).containsKey("bearerAuth");
		assertThat(openApi.getInfo().getTitle()).isEqualTo("Eventsky Service Core API");
	}

	@Test
	void registerErrorSchemaTogetherWithItsReferencedSchema() {
		OpenAPI openApi = config.openApi();

		assertThat(openApi.getComponents().getSchemas()).containsKeys("ApiError", "ApiErrorDetail", "ApiErrorResponse");
		assertThat(openApi.getComponents().getSchemas().get("ApiError").getProperties().keySet())
				.containsExactlyInAnyOrder("code", "message", "detail", "traceId");
		Schema<?> errorResponse = openApi.getComponents().getSchemas().get("ApiErrorResponse");
		assertThat(errorResponse.getProperties().keySet()).containsExactlyInAnyOrder("success", "error");
		assertThat(errorResponse.getProperties().get("error").get$ref()).isEqualTo("#/components/schemas/ApiError");
	}

	@Test
	void addStandardErrorResponseKeepingTheSuccessResponse() {
		Operation operation = new Operation().responses(new ApiResponses().addApiResponse("200", new ApiResponse().description("ok")));

		config.standardErrorResponse().customize(operation, null);

		assertThat(operation.getResponses().keySet()).containsExactly("200", "400", "401", "403", "404", "500");
		assertThat(operation.getResponses().get("200").getDescription()).isEqualTo("ok");
		assertThat(operation.getResponses().get("403").getContent().get("application/json").getSchema().get$ref())
				.isEqualTo("#/components/schemas/ApiErrorResponse");
	}

	@Test
	void keepErrorResponseAlreadyDeclaredByTheOperation() {
		Operation operation = new Operation().responses(new ApiResponses().addApiResponse("404", new ApiResponse().description("event not found")));

		config.standardErrorResponse().customize(operation, null);

		assertThat(operation.getResponses().get("404").getDescription()).isEqualTo("event not found");
		assertThat(operation.getResponses().get("404").getContent()).isNull();
		assertThat(operation.getResponses()).containsKeys("400", "401", "403", "500");
	}

	@Test
	void createResponseMapWhenOperationHasNone() {
		Operation operation = new Operation();

		config.standardErrorResponse().customize(operation, null);

		assertThat(operation.getResponses().keySet()).containsExactly("400", "401", "403", "404", "500");
	}
}
