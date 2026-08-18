package org.cfa.qpa.auth;

import io.swagger.v3.oas.annotations.Hidden;
import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import org.springframework.security.core.annotation.AuthenticationPrincipal;

/**
 * Injects the authenticated principal into a controller method.
 *
 * <p>A named annotation rather than a raw {@code @AuthenticationPrincipal}: it keeps
 * the ownership argument obvious at every call site and hides the parameter from the
 * generated API documentation, where it is not part of the request.
 */
@Target(ElementType.PARAMETER)
@Retention(RetentionPolicy.RUNTIME)
@Documented
@AuthenticationPrincipal
@Hidden
public @interface CurrentUser {}
