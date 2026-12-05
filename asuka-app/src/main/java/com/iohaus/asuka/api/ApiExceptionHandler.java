package com.iohaus.asuka.api;

import com.iohaus.asuka.agent.AgentGuardrailException;
import com.iohaus.asuka.excavation.TemporalArithmeticException;
import com.iohaus.asuka.io.ExportException;
import com.iohaus.asuka.io.ImportException;
import com.iohaus.asuka.store.ReadOnlyViolationException;
import com.iohaus.asuka.store.StoreException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public final class ApiExceptionHandler {

    @ExceptionHandler({IllegalArgumentException.class, ImportException.class, TemporalArithmeticException.class})
    public ProblemDetail handleBadRequest(RuntimeException ex) {
        ProblemDetail detail = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, ex.getMessage());
        detail.setTitle("Invalid Request");
        return detail;
    }

    @ExceptionHandler({ReadOnlyViolationException.class, AgentGuardrailException.class})
    public ProblemDetail handleForbidden(RuntimeException ex) {
        ProblemDetail detail = ProblemDetail.forStatusAndDetail(HttpStatus.FORBIDDEN, ex.getMessage());
        detail.setTitle("Guardrail Violation");
        return detail;
    }

    @ExceptionHandler(ExportException.class)
    public ProblemDetail handleExportConflict(ExportException ex) {
        ProblemDetail detail = ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, ex.getMessage());
        detail.setTitle("Export Conflict");
        return detail;
    }

    @ExceptionHandler(StoreException.class)
    public ProblemDetail handleStoreError(StoreException ex) {
        String msg = ex.getMessage() == null ? "Store error" : ex.getMessage();
        HttpStatus status = msg.contains("not found") ? HttpStatus.NOT_FOUND : HttpStatus.INTERNAL_SERVER_ERROR;
        ProblemDetail detail = ProblemDetail.forStatusAndDetail(status, msg);
        detail.setTitle(status == HttpStatus.NOT_FOUND ? "Not Found" : "Store Error");
        return detail;
    }
}
