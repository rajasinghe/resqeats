package com.ffms.resqeats.marketplace.upload;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.nio.file.Paths;

/**
 * Serves uploaded images statically at {@code /uploads/**} (effective URL
 * {@code /api/v1/uploads/**} under the context-path). GET is public — see
 * {@code SecurityConfig} — so customer listing images render without auth.
 */
@Configuration
public class UploadWebConfig implements WebMvcConfigurer {

    @Value("${resqeats.upload.path:uploads/}")
    private String uploadPath;

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        String location = Paths.get(uploadPath).toAbsolutePath().normalize().toUri().toString();
        if (!location.endsWith("/")) {
            location = location + "/";
        }
        registry.addResourceHandler("/uploads/**").addResourceLocations(location);
    }
}
