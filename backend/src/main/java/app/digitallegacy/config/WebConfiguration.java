package app.digitallegacy.config;

import app.digitallegacy.api.RequestBoundaryFilter;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;

@Configuration(proxyBeanMethods = false)
public class WebConfiguration {
    @Bean FilterRegistrationBean<RequestBoundaryFilter> requestBoundary() {
        FilterRegistrationBean<RequestBoundaryFilter> filter = new FilterRegistrationBean<>(new RequestBoundaryFilter());
        filter.setOrder(Ordered.HIGHEST_PRECEDENCE);
        filter.addUrlPatterns("/*");
        return filter;
    }
}
