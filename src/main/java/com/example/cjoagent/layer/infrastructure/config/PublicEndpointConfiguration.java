package com.example.cjoagent.layer.infrastructure.config;

import java.io.IOException;
import java.util.regex.Pattern;

import org.apache.catalina.connector.Connector;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.web.embedded.tomcat.TomcatServletWebServerFactory;
import org.springframework.boot.web.server.WebServerFactoryCustomizer;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;
import org.springframework.web.filter.OncePerRequestFilter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/** Cổng riêng cho tunnel công khai. API quản trị không có đăng nhập nên chỉ ở cổng chính. */
@Configuration(proxyBeanMethods = false)
public class PublicEndpointConfiguration {
    @Bean
    WebServerFactoryCustomizer<TomcatServletWebServerFactory> publicConnector(
            @Value("${cjo.public.port:8086}") int port) {
        return factory -> {
            var connector = new Connector(TomcatServletWebServerFactory.DEFAULT_PROTOCOL);
            connector.setPort(port);
            connector.setProperty("address", "127.0.0.1");
            factory.addAdditionalTomcatConnectors(connector);
        };
    }

    @Bean
    FilterRegistrationBean<PublicPortFilter> publicPortFilter(
            @Value("${cjo.public.port:8086}") int port) {
        var registration = new FilterRegistrationBean<>(new PublicPortFilter(port));
        registration.setOrder(Ordered.HIGHEST_PRECEDENCE);
        return registration;
    }

    static final class PublicPortFilter extends OncePerRequestFilter {
        /** So trên URI gốc để đường dẫn mã hóa hoặc chứa ".." không lọt qua. */
        private static final Pattern TRACKING = Pattern.compile("/[ot]/[A-Za-z0-9_-]{1,64}");

        private final int port;

        PublicPortFilter(int port) {
            this.port = port;
        }

        @Override
        protected void doFilterInternal(
                HttpServletRequest request, HttpServletResponse response, FilterChain chain)
                throws ServletException, IOException {
            if (request.getLocalPort() == port && !allowed(request)) {
                response.setStatus(HttpServletResponse.SC_NOT_FOUND);
                return;
            }
            chain.doFilter(request, response);
        }

        private static boolean allowed(HttpServletRequest request) {
            return switch (request.getMethod()) {
                case "GET", "HEAD" -> TRACKING.matcher(request.getRequestURI()).matches();
                case "POST" -> "/webhooks/resend".equals(request.getRequestURI());
                default -> false;
            };
        }
    }
}
