package edu.course.cms.web;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
class SessionGuard implements WebMvcConfigurer {
    private final boolean demo;

    SessionGuard(@Value("${cms.demo-headers:false}") boolean demo) {
        this.demo = demo;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(new HandlerInterceptor() {
            @Override
            public boolean preHandle(HttpServletRequest request,HttpServletResponse response,Object handler) {
                var session = request.getSession(false);
                if (demo || (session != null && session.getAttribute(AccessController.SESSION_OPERATOR) instanceof Long)) return true;
                throw new ResponseStatusException(HttpStatus.UNAUTHORIZED,"请先登录运营工作台");
            }
        }).addPathPatterns("/api/**").excludePathPatterns("/api/auth/**","/api/library","/api/library/**");
    }
}
