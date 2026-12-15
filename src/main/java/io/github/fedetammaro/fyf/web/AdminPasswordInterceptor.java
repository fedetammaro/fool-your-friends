package io.github.fedetammaro.fyf.web;

import io.github.fedetammaro.fyf.service.AdminAccess;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

/**
 * Checks the admin password before the controller reads the request body: when
 * the admin is off even a malformed request gets a 404, never a 400 that would
 * reveal that the page exists. The password comes in a header and not in the
 * URL, which would end up in proxy logs.
 */
@Component
public class AdminPasswordInterceptor implements HandlerInterceptor {

    static final String HEADER = "X-Admin-Password";

    private final AdminAccess adminAccess;

    public AdminPasswordInterceptor(AdminAccess adminAccess) {
        this.adminAccess = adminAccess;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        adminAccess.check(request.getHeader(HEADER));
        return true;
    }
}
