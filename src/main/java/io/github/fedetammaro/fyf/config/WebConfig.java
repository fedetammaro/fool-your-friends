package io.github.fedetammaro.fyf.config;

import io.github.fedetammaro.fyf.web.AdminPasswordInterceptor;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.ViewControllerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
public class WebConfig implements WebMvcConfigurer {

    private final AdminPasswordInterceptor adminPasswordInterceptor;

    public WebConfig(AdminPasswordInterceptor adminPasswordInterceptor) {
        this.adminPasswordInterceptor = adminPasswordInterceptor;
    }

    /** {@code /admin} opens the admin page, a static file separate from the game. */
    @Override
    public void addViewControllers(ViewControllerRegistry registry) {
        registry.addViewController("/admin").setViewName("forward:/admin.html");
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(adminPasswordInterceptor).addPathPatterns("/api/admin/**");
    }
}
