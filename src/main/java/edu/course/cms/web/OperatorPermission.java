package edu.course.cms.web;

import edu.course.cms.store.EditorialMapper;
import jakarta.servlet.http.HttpServletRequest;
import java.lang.annotation.*;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.annotation.Before;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
@interface NeedsPermission { String value(); }

@Aspect
@Component
public class OperatorPermission {
    private final HttpServletRequest request;
    private final EditorialMapper db;

    private final boolean demo;

    public OperatorPermission(HttpServletRequest request, EditorialMapper db, @Value("${cms.demo-headers:false}") boolean demo) {
        this.request = request;
        this.db = db;
        this.demo = demo;
    }

    @Before("@annotation(rule)")
    public void verify(NeedsPermission rule) {
        if (!db.permissions(operator()).contains(rule.value()))
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "当前角色没有此权限");
    }

    public long operator() {
        var session = request.getSession(false);
        if (session != null && session.getAttribute(AccessController.SESSION_OPERATOR) instanceof Long id) return id;
        if (!demo) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "请先登录运营工作台");
        String value = request.getHeader("X-Demo-Operator");
        try {
            return Long.parseLong(value);
        } catch (NumberFormatException exception) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "请选择演示角色");
        }
    }
}

