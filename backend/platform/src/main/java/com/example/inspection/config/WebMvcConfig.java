package com.example.inspection.config;

import com.example.inspection.gateway.DeviceAuthInterceptor;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

@Configuration
@RequiredArgsConstructor
public class WebMvcConfig implements WebMvcConfigurer {

    /** 设备侧鉴权拦截器 */
    private final DeviceAuthInterceptor deviceAuthInterceptor;

    /** 图片存储根目录 */
    @Value("${app.image.dir:./data/images}")
    private String imageDir;

    /** 图片访问 URL 前缀 */
    @Value("${app.image.url-prefix:/files/images}")
    private String imageUrlPrefix;

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(deviceAuthInterceptor).addPathPatterns("/api/device/**");
    }

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        String prefix = imageUrlPrefix == null ? "/files/images" : imageUrlPrefix;
        if (prefix.endsWith("/")) {
            prefix = prefix.substring(0, prefix.length() - 1);
        }
        Path root = Paths.get(imageDir).toAbsolutePath().normalize();
        try {
            Files.createDirectories(root);
        } catch (IOException e) {
            throw new IllegalStateException("无法创建图片目录: " + root, e);
        }
        String location = root.toUri().toString();
        if (!location.endsWith("/")) {
            location = location + "/";
        }
        registry.addResourceHandler(prefix + "/**").addResourceLocations(location);
    }
}
