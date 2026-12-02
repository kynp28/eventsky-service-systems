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
			Map.entry("400", "ข้อมูลที่ส่งมาไม่ถูกต้องหรืออ่านไม่ได้ (VALIDATION_ERROR)"),
			Map.entry("401", "ยังไม่ได้ล็อกอินหรือ token ไม่ถูกต้อง (UNAUTHORIZED)"),
			Map.entry("403", "ไม่มีสิทธิ์ใช้งาน (FORBIDDEN)"),
			Map.entry("404", "ไม่พบข้อมูล (NOT_FOUND)"),
			Map.entry("429", "เรียกถี่เกินกำหนด ให้รอตามจำนวนวินาทีใน header Retry-After (RATE_LIMITED)"),
			Map.entry("500", "ข้อผิดพลาดของระบบ (INTERNAL_ERROR)"));

	private static final List<Map.Entry<String, String>> IDEMPOTENT_ERROR_STATUS = List.of(
			Map.entry("409", "คำขอที่ใช้ Idempotency-Key นี้ยังทำงานอยู่ (IDEMPOTENCY_KEY_IN_PROGRESS)"),
			Map.entry("422", "Idempotency-Key นี้เคยใช้กับ body ที่ต่างกัน (IDEMPOTENCY_KEY_REUSED_WITH_DIFFERENT_BODY)"));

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
						.description("REST API ของระบบจัดการงานอีเวนต์ (Event Management System)"))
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
		operation.addParametersItem(new QueryParameter().name("page").description("หน้าที่ต้องการ เริ่มที่ 1").schema(pageSchema));
		operation.addParametersItem(new QueryParameter().name("size").description("จำนวนรายการต่อหน้า 1 ถึง " + PageQuery.MAX_SIZE).schema(sizeSchema));
		operation.addParametersItem(new QueryParameter().name("sort").description(sortDescription(rule)).schema(new ArraySchema().items(new StringSchema())));
	}

	private static String sortDescription(PageParam rule) {
		if (rule == null || rule.sortable().length == 0) {
			return "endpoint นี้ไม่รองรับการเรียงลำดับ";
		}
		String description = "รูปแบบ field หรือ field,asc หรือ field,desc ส่ง sort ซ้ำได้เพื่อเรียงหลาย field ฟิลด์ที่เรียงได้: "
				+ String.join(", ", rule.sortable());
		return rule.defaultSort().isBlank() ? description : description + ". ค่าเริ่มต้น: " + rule.defaultSort();
	}

	private static void documentIdempotencyKey(Operation operation) {
		operation.addParametersItem(new HeaderParameter()
				.name(IdempotencyConstant.HEADER)
				.required(true)
				.description("UUID ใหม่ทุกครั้งที่ทำรายการ ส่ง key และ body เดิมซ้ำภายใน 24 ชั่วโมงจะได้ผลลัพธ์ครั้งแรกกลับมา")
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
				.addProperty("message", new StringSchema().description("ข้อความอธิบายข้อผิดพลาด").example("Authentication required"))
				.addProperty("code", new StringSchema().description("รหัสข้อผิดพลาดให้หน้าเว็บแยกกรณี").example("UNAUTHORIZED"));
	}
}
