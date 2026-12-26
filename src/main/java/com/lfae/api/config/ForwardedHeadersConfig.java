package com.lfae.api.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;
import org.springframework.web.filter.ForwardedHeaderFilter;

import java.io.IOException;
import java.util.Collections;
import java.util.Enumeration;
import java.util.List;

/**
 * Reads the website's address from the X-Forwarded-* headers the Worker (or the dev proxy) sends, and
 * ignores the standard {@code Forwarded} one. Cloud Run adds a {@code Forwarded} without the address,
 * and Spring, which prefers it, would send people back from Google to Cloud Run instead of the website.
 */
@Configuration
public class ForwardedHeadersConfig {
    private static final String FORWARDED = "Forwarded";

    /** Replaces the filter Spring Boot creates for {@code server.forward-headers-strategy=framework}. */
    // TODO: Spring Framework 7.1 lets ForwardedHeaderFilter choose the headers: use that instead
    @Bean
    public FilterRegistrationBean<ForwardedHeaderFilter> forwardedHeaderFilter() {
        FilterRegistrationBean<ForwardedHeaderFilter> registration =
                new FilterRegistrationBean<>(new XForwardedOnlyFilter());
        // First of all, as Spring Boot's: everything after it sees the website's address
        registration.setOrder(Ordered.HIGHEST_PRECEDENCE);
        return registration;
    }

    private static class XForwardedOnlyFilter extends ForwardedHeaderFilter {
        @Override
        protected void doFilterInternal(
                HttpServletRequest request,
                HttpServletResponse response,
                FilterChain filterChain
        ) throws ServletException, IOException {
            super.doFilterInternal(new WithoutForwarded(request), response, filterChain);
        }
    }

    /** The same request, as if it had no {@code Forwarded} header. */
    private static class WithoutForwarded extends HttpServletRequestWrapper {
        WithoutForwarded(HttpServletRequest request) {
            super(request);
        }

        @Override
        public String getHeader(String name) {
            return FORWARDED.equalsIgnoreCase(name) ? null : super.getHeader(name);
        }

        @Override
        public Enumeration<String> getHeaders(String name) {
            return FORWARDED.equalsIgnoreCase(name) ? Collections.emptyEnumeration() : super.getHeaders(name);
        }

        @Override
        public Enumeration<String> getHeaderNames() {
            List<String> names = Collections.list(super.getHeaderNames()).stream()
                    .filter(name -> !FORWARDED.equalsIgnoreCase(name))
                    .toList();
            return Collections.enumeration(names);
        }
    }
}
