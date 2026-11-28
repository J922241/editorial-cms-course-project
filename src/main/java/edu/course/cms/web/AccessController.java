package edu.course.cms.web;

import edu.course.cms.service.AccountService;
import edu.course.cms.store.EditorialMapper;
import jakarta.servlet.http.HttpServletRequest;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/auth")
public class AccessController {
    static final String SESSION_OPERATOR = "cms.operator.id";
    private final AccountService accounts;
    private final EditorialMapper editorial;
    private final boolean demo;

    public AccessController(AccountService accounts,EditorialMapper editorial,@Value("${cms.demo-headers:false}") boolean demo) {
        this.accounts = accounts;
        this.editorial = editorial;
        this.demo = demo;
    }

    record Login(String username,String password) {}
    record Signup(String username,String displayName,String password) {}

    @Bean
    ApplicationRunner introduceLocalAccounts(@Value("${cms.initial-password}") String password) {
        return args -> accounts.initializeLocalOperators(password);
    }

    @GetMapping("/session")
    public ApiResponse<?> status(HttpServletRequest request) {
        var session = request.getSession(false);
        Object id = session == null ? null : session.getAttribute(SESSION_OPERATOR);
        return ApiResponse.ok(id instanceof Long staffId
                ? Map.of("authenticated",true,"demo",demo,"id",staffId,"permissions",editorial.permissions(staffId))
                : Map.of("authenticated",false,"demo",demo));
    }

    @PostMapping(value="/register",consumes=MediaType.APPLICATION_JSON_VALUE)
    public ApiResponse<?> register(@RequestBody Signup body) {
        return ApiResponse.ok(accounts.register(body.username(),body.displayName(),body.password()));
    }

    @PostMapping(value="/login",consumes=MediaType.APPLICATION_JSON_VALUE)
    public ApiResponse<?> login(@RequestBody Login body,HttpServletRequest request) {
        long id = accounts.login(body.username(),body.password());
        var previous = request.getSession(false);
        if (previous != null) previous.invalidate();
        request.getSession(true).setAttribute(SESSION_OPERATOR,id);
        return status(request);
    }

    @PostMapping(value="/logout",consumes=MediaType.APPLICATION_JSON_VALUE)
    public ApiResponse<?> logout(HttpServletRequest request) {
        var session = request.getSession(false);
        if (session != null) session.invalidate();
        return ApiResponse.ok(null);
    }
}
