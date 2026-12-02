package com.eventsky.app.common.config;

import com.eventsky.app.common.idempotency.Idempotent;
import com.eventsky.app.common.pagination.PageParam;
import com.eventsky.app.common.pagination.PageQuery;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.Operation;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.parameters.Parameter;
import io.swagger.v3.oas.models.parameters.QueryParameter;
import io.swagger.v3.oas.models.responses.ApiResponse;
import io.swagger.v3.oas.models.responses.ApiResponses;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.junit.jupiter.api.Test;
import org.springframework.web.method.HandlerMethod;

import java.util.Map;
import java.util.stream.Collectors;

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
	void registerTheErrorSchemaWithSuccessMessageAndCode() {
		OpenAPI openApi = config.openApi();

		Schema<?> errorResponse = openApi.getComponents().getSchemas().get("ApiErrorResponse");
		assertThat(errorResponse.getProperties().keySet()).containsExactlyInAnyOrder("success", "message", "code");
	}

	@Test
	void addStandardErrorResponseKeepingTheSuccessResponse() {
		Operation operation = new Operation().responses(new ApiResponses().addApiResponse("200", new ApiResponse().description("ok")));

		config.standardErrorResponse().customize(operation, null);

		assertThat(operation.getResponses().keySet()).containsExactly("200", "400", "401", "403", "404", "429", "500");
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
		assertThat(operation.getResponses()).containsKeys("400", "401", "403", "429", "500");
	}

	@Test
	void createResponseMapWhenOperationHasNone() {
		Operation operation = new Operation();

		config.standardErrorResponse().customize(operation, null);

		assertThat(operation.getResponses().keySet()).containsExactly("400", "401", "403", "404", "429", "500");
	}

	static class ProbeController {

		public void list(@PageParam(sortable = {"startAt", "title"}, defaultSort = "startAt,desc") PageQuery query) {
		}

		public void listWithoutSort(PageQuery query) {
		}

		@Idempotent
		public void create() {
		}

		public void plain() {
		}
	}

	private static HandlerMethod handler(String methodName, Class<?>... parameterType) throws NoSuchMethodException {
		return new HandlerMethod(new ProbeController(), ProbeController.class.getMethod(methodName, parameterType));
	}

	private static Operation springdocGuess() {
		return new Operation()
				.addParametersItem(new QueryParameter().name("page").description("wrong guess"))
				.addParametersItem(new QueryParameter().name("sort").description("wrong guess"))
				.addParametersItem(new QueryParameter().name("q"));
	}

	@Test
	void replaceTheGuessedPageParametersWithTheRealPageSizeAndSortRules() throws Exception {
		Operation operation = springdocGuess();

		config.sharedRequestRule().customize(operation, handler("list", PageQuery.class));

		assertThat(operation.getParameters()).extracting(Parameter::getName).containsExactly("q", "page", "size", "sort");
		Map<String, Parameter> byName = operation.getParameters().stream().collect(Collectors.toMap(Parameter::getName, p -> p));
		assertThat(byName.get("page").getSchema().getMinimum()).isEqualByComparingTo("1");
		assertThat(byName.get("page").getSchema().getDefault()).isEqualTo(1);
		assertThat(byName.get("size").getSchema().getMinimum()).isEqualByComparingTo("1");
		assertThat(byName.get("size").getSchema().getMaximum()).isEqualByComparingTo("100");
		assertThat(byName.get("size").getSchema().getDefault()).isEqualTo(20);
		assertThat(byName.get("sort").getSchema().getType()).isEqualTo("array");
		assertThat(byName.get("sort").getDescription()).contains("startAt, title", "Default: startAt,desc");
		assertThat(byName.values()).allSatisfy(parameter -> assertThat(parameter.getIn()).isEqualTo("query"));
	}

	@Test
	void sayThatSortingIsNotSupportedWhenTheParameterHasNoPageParamRule() throws Exception {
		Operation operation = new Operation();

		config.sharedRequestRule().customize(operation, handler("listWithoutSort", PageQuery.class));

		Parameter sort = operation.getParameters().stream().filter(parameter -> parameter.getName().equals("sort")).findFirst().orElseThrow();
		assertThat(sort.getDescription()).contains("not supported");
	}

	@Test
	void requireTheIdempotencyKeyHeaderAndDocumentItsTwoConflictResponses() throws Exception {
		Operation operation = new Operation().responses(new ApiResponses().addApiResponse("409", new ApiResponse().description("own conflict")));

		config.sharedRequestRule().customize(operation, handler("create"));

		Parameter header = operation.getParameters().get(0);
		assertThat(header.getName()).isEqualTo("Idempotency-Key");
		assertThat(header.getIn()).isEqualTo("header");
		assertThat(header.getRequired()).isTrue();
		assertThat(header.getSchema().getFormat()).isEqualTo("uuid");
		assertThat(operation.getResponses().get("409").getDescription()).isEqualTo("own conflict");
		assertThat(operation.getResponses().get("422").getDescription()).contains("different request body");
		assertThat(operation.getResponses().get("422").getContent().get("application/json").getSchema().get$ref())
				.isEqualTo("#/components/schemas/ApiErrorResponse");
	}

	@Test
	void leaveAnOperationWithoutPageQueryOrIdempotentUntouched() throws Exception {
		Operation operation = new Operation();

		config.sharedRequestRule().customize(operation, handler("plain"));

		assertThat(operation.getParameters()).isNull();
		assertThat(operation.getResponses()).isNull();
	}
}
