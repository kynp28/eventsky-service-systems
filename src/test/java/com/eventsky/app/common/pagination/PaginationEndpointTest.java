package com.eventsky.app.common.pagination;

import com.eventsky.app.common.exception.GlobalExceptionHandler;
import com.eventsky.app.common.response.ApiResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Sort;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.List;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class PaginationEndpointTest {

	private MockMvc mockMvc;

	@BeforeEach
	void setUp() {
		mockMvc = MockMvcBuilders.standaloneSetup(new ProbeController())
				.setCustomArgumentResolvers(new PageQueryArgumentResolver())
				.setControllerAdvice(new GlobalExceptionHandler())
				.build();
	}

	@Test
	void returnPageDataWithOneBasedMeta() throws Exception {
		mockMvc.perform(get("/probe/page").param("page", "2").param("size", "20").param("sort", "title,desc"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.success").value(true))
				.andExpect(jsonPath("$.data[0]").value("title:2:20:DESC"))
				.andExpect(jsonPath("$.meta.page").value(2))
				.andExpect(jsonPath("$.meta.size").value(20))
				.andExpect(jsonPath("$.meta.totalItem").value(41))
				.andExpect(jsonPath("$.meta.totalPage").value(3));
	}

	@Test
	void rejectSizeAboveMaxWith400AndFieldDetail() throws Exception {
		mockMvc.perform(get("/probe/page").param("size", "101"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.success").value(false))
				.andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"))
				.andExpect(jsonPath("$.error.detail[0].field").value("size"))
				.andExpect(jsonPath("$.error.detail[0].issue").value("must be between 1 and 100"))
				.andExpect(jsonPath("$.data").doesNotExist());
	}

	@Test
	void rejectSortFieldOutsideWhitelist() throws Exception {
		mockMvc.perform(get("/probe/page").param("sort", "password"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.error.detail[0].field").value("sort"));
	}

	@Test
	void serializeInstantAsIso8601UtcString() throws Exception {
		mockMvc.perform(get("/probe/instant"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.data").value("2026-03-01T10:15:00Z"));
	}

	@RestController
	static class ProbeController {

		@GetMapping("/probe/page")
		ApiResponse<List<String>> page(@PageParam(sortable = "title") PageQuery query) {
			Sort.Order order = query.sort().iterator().next();
			String label = order.getProperty() + ":" + query.page() + ":" + query.size() + ":" + order.getDirection();
			return PageResponse.of(new PageImpl<>(List.of(label), query.toPageable(), 41));
		}

		@GetMapping("/probe/instant")
		ApiResponse<Instant> instant() {
			return ApiResponse.ok(Instant.parse("2026-03-01T10:15:00Z"));
		}
	}
}
