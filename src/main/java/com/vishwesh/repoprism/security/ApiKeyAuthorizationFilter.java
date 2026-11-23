package com.vishwesh.repoprism.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import tools.jackson.databind.json.JsonMapper;

/**
 * Enforces API-key roles. {@code READ_ONLY} keys may read (GET) and ask (POST .../ask), and use the
 * read-only MCP tools; they cannot register/delete/reindex repositories or manage keys.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 15)
public class ApiKeyAuthorizationFilter extends OncePerRequestFilter {

  private final JsonMapper objectMapper;

  public ApiKeyAuthorizationFilter(JsonMapper objectMapper) {
    this.objectMapper = objectMapper;
  }

  @Override
  protected boolean shouldNotFilter(HttpServletRequest request) {
    Object role = request.getAttribute(ApiKeyFilter.API_KEY_ROLE_ATTRIBUTE);
    if (role == null || !ApiKeyRole.READ_ONLY.name().equals(role)) {
      return true;
    }
    String path = request.getRequestURI();
    return !(path.startsWith("/api/") || path.startsWith("/mcp"));
  }

  @Override
  protected void doFilterInternal(
      HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
      throws ServletException, IOException {
    String path = request.getRequestURI();
    String method = request.getMethod();
    boolean allowed =
        path.startsWith("/mcp")
            || (!path.startsWith("/api/v1/admin/")
                && ("GET".equals(method) || ("POST".equals(method) && path.endsWith("/ask"))));
    if (allowed) {
      filterChain.doFilter(request, response);
      return;
    }
    response.setStatus(HttpServletResponse.SC_FORBIDDEN);
    response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
    Map<String, Object> problem = new LinkedHashMap<>();
    problem.put("type", "about:blank");
    problem.put("title", "Forbidden");
    problem.put("status", 403);
    problem.put("detail", "This API key is read-only");
    problem.put("instance", path);
    objectMapper.writeValue(response.getWriter(), problem);
  }
}
