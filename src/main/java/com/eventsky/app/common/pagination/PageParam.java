package com.eventsky.app.common.pagination;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Declares which fields an endpoint lets the client sort by. Without it no sort field is accepted.
 */
@Documented
@Target(ElementType.PARAMETER)
@Retention(RetentionPolicy.RUNTIME)
public @interface PageParam {

	String[] sortable() default {};

	/** Used only when the client sends no sort, in the form "field" or "field,desc". */
	String defaultSort() default "";
}
