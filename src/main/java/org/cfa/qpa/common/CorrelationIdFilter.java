package org.cfa.qpa.common;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.UUID;
import org.slf4j.MDC;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Tags each request with a correlation id, in the log context and on the response.
 *
 * <p>This is how a user-visible error is tied back to a server log line without
 * putting any detail of the failure in the response body.
 */
@Component
@Order(1)
public class CorrelationIdFilter extends OncePerRequestFilter {

  private static final String HEADER = "X-Correlation-Id";
  private static final String MDC_KEY = "correlationId";

  @Override
  protected void doFilterInternal(
      HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
      throws ServletException, IOException {

    String correlationId = request.getHeader(HEADER);
    if (correlationId == null || correlationId.isBlank() || correlationId.length() > 64) {
      correlationId = UUID.randomUUID().toString();
    }

    MDC.put(MDC_KEY, correlationId);
    ApiError.CorrelationId.set(correlationId);
    response.setHeader(HEADER, correlationId);
    try {
      filterChain.doFilter(request, response);
    } finally {
      // Threads are pooled: leaving either value set would leak it into the next request.
      MDC.remove(MDC_KEY);
      ApiError.CorrelationId.clear();
    }
  }
}
