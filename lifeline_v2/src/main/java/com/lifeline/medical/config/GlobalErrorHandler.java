package com.lifeline.medical.config;

import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;

/**
 * Catches anything that escapes a controller method (including exceptions
 * thrown during Thymeleaf template rendering, which a try/catch inside the
 * controller method itself cannot catch, since rendering happens after the
 * method returns). Renders a plain diagnostic page showing the actual
 * exception type, message, and root cause — this is what should show up
 * in the browser instead of the generic Whitelabel Error Page, and it's
 * the fastest way to tell us exactly what to fix if a page 500s again.
 */
@ControllerAdvice
public class GlobalErrorHandler {

    @ExceptionHandler(Exception.class)
    public String handleAnyException(Exception ex, Model model) {
        Throwable rootCause = ex;
        while (rootCause.getCause() != null && rootCause.getCause() != rootCause) {
            rootCause = rootCause.getCause();
        }

        model.addAttribute("exceptionType", ex.getClass().getName());
        model.addAttribute("exceptionMessage", ex.getMessage());
        model.addAttribute("rootCauseType", rootCause.getClass().getName());
        model.addAttribute("rootCauseMessage", rootCause.getMessage());

        return "diagnostic-error";
    }
}
