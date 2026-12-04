package com.mopo.controller.api.v1;

import com.mopo.dto.api.ApiResponse;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.server.ResponseStatusException;

/**
 * API errors must stay JSON.
 *
 * <p>Without this, a {@link ResponseStatusException} thrown outside a
 * controller's try block (e.g. the TierGateService 402 for a FREE-tier user
 * calling a PRO-only endpoint) propagates to the /error dispatch, which the
 * web (Thymeleaf) security chain treats as an unauthenticated page request
 * and redirects to /login. So a FREE-tier B2B user got a 302 to /login (and
 * a Vercel HTML 404 through the site proxy) instead of the intended
 * 402 Payment Required JSON. This advice answers the exception inside the
 * API dispatcher, with the intended status and an {@link ApiResponse} body.</p>
 */
@RestControllerAdvice(basePackages = "com.mopo.controller.api")
public class ApiExceptionHandler {

    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<ApiResponse<Void>> handleResponseStatus(ResponseStatusException ex) {
        String message = ex.getReason() != null ? ex.getReason() : ex.getMessage();
        return ResponseEntity.status(ex.getStatusCode()).body(ApiResponse.error(message));
    }
}
