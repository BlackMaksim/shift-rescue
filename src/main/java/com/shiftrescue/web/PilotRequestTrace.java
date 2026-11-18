package com.shiftrescue.web;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.UUID;

import org.springframework.context.annotation.Profile;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

@Component
@Profile("pilot")
@Order(Ordered.HIGHEST_PRECEDENCE)
class PilotRequestTrace extends OncePerRequestFilter {
    private static final System.Logger LOG = System.getLogger(PilotRequestTrace.class.getName());

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String requestId = UUID.randomUUID().toString();
        response.setHeader("X-Request-ID", requestId);
        long start = System.nanoTime();
        chain.doFilter(request, response);
        LOG.log(System.Logger.Level.INFO, "Request {0} HTTP {1} in {2} ms", requestId,
                response.getStatus(), (System.nanoTime() - start) / 1_000_000);
    }
}
