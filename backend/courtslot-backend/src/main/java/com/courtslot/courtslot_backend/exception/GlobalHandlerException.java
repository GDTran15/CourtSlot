package com.courtslot.courtslot_backend.exception;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.HashMap;
import java.util.Map;
import java.util.Locale;

@RestControllerAdvice
public class GlobalHandlerException {

    @ExceptionHandler({InvalidScheduleTimeException.class, InactiveCourtBlackoutException.class})
    public ResponseEntity<ProblemDetail> handleInvalidSchedule(RuntimeException ex) {
        return ResponseEntity.badRequest().body(ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, ex.getMessage()));
    }

    @ExceptionHandler(BlackoutConflictException.class)
    public ResponseEntity<ProblemDetail> handleBlackoutConflict(BlackoutConflictException ex) {
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, ex.getMessage()));
    }

    @ExceptionHandler(FacilityTimezoneChangeNotAllowedException.class)
    public ResponseEntity<ProblemDetail> handleTimezoneChange(FacilityTimezoneChangeNotAllowedException ex) {
        return ResponseEntity.status(HttpStatus.UNPROCESSABLE_CONTENT)
                .body(ProblemDetail.forStatusAndDetail(HttpStatus.UNPROCESSABLE_CONTENT, ex.getMessage()));
    }

    @ExceptionHandler(FacilityHoursConflictException.class)
    public ResponseEntity<ProblemDetail> handleFacilityHoursConflict(FacilityHoursConflictException ex) {
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, ex.getMessage()));
    }


    @ExceptionHandler(InvalidFacilityHoursException.class)
    public ResponseEntity<ProblemDetail> handleInvalidFacilityHours(InvalidFacilityHoursException ex) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, ex.getMessage()));
    }


    @ExceptionHandler(CourtInactiveException.class)
    public ResponseEntity<ProblemDetail> handleCourtInactive(CourtInactiveException ex) {
        // Public detail hides inactive courts and facilities just like missing courts.
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, "Court not found"));
    }

    @ExceptionHandler(CourtDeactivationNotAllowedException.class)
    public ResponseEntity<ProblemDetail> handleCourtDeactivationNotAllowed(CourtDeactivationNotAllowedException ex) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, ex.getMessage());
        problem.setTitle("Court deactivation not allowed");
        return ResponseEntity.status(HttpStatus.CONFLICT).body(problem);
    }

    @ExceptionHandler(ResourceNotFoundException.class)
    public ResponseEntity<ProblemDetail> handleNotFound(ResourceNotFoundException ex) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, ex.getMessage()));
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ProblemDetail> handleAccessDenied(AccessDeniedException ex) {
        return ResponseEntity.status(HttpStatus.FORBIDDEN)
                .body(ProblemDetail.forStatusAndDetail(HttpStatus.FORBIDDEN, ex.getMessage()));
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ProblemDetail> handleMethodArgumentNotValidException(MethodArgumentNotValidException ex){
        Map<String,String> errors = new HashMap<>();
        ex.getBindingResult().getFieldErrors().forEach(
                e -> errors.put(e.getField(),e.getDefaultMessage())
        );
        ProblemDetail problemDetail = ProblemDetail.forStatus(HttpStatus.BAD_REQUEST);
        problemDetail.setTitle("Invalid request");
        problemDetail.setProperty("error", errors);
        return ResponseEntity.badRequest().body(problemDetail);
    }

    @ExceptionHandler(ResourceAlreadyExistedException.class)
    public ResponseEntity<ProblemDetail> handleResourceAlreadyExistedException(ResourceAlreadyExistedException ex){
        ProblemDetail problemDetail = ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, ex.getMessage());
        problemDetail.setTitle("Resource already existed");
        return ResponseEntity.status(HttpStatus.CONFLICT).body(problemDetail);
    }

    @ExceptionHandler(BadCredentialsException.class)
    public ResponseEntity<ProblemDetail> handleBadCredentials(BadCredentialsException ex){
        ProblemDetail problemDetail = ProblemDetail.forStatusAndDetail(HttpStatus.UNAUTHORIZED, ex.getMessage());
        problemDetail.setTitle("Authentication failed");

        return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(problemDetail);
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<ProblemDetail> handleDataIntegrityViolation(DataIntegrityViolationException ex) {
        for (Throwable cause = ex; cause != null; cause = cause.getCause()) {
            if (cause instanceof ConstraintViolationException violation
                    && "23P01".equals(violation.getSQLState())
                    && "excl_court_blackouts_no_overlap".equalsIgnoreCase(violation.getConstraintName())) {
                return handleBlackoutConflict(new BlackoutConflictException("Court blackout overlaps another blackout"));
            }
            if (cause instanceof ConstraintViolationException violation
                    && "23505".equals(violation.getSQLState())) {
                String constraint = violation.getConstraintName();
                if ("uq_facility_number".equalsIgnoreCase(constraint)) {
                    return handleResourceAlreadyExistedException(new ResourceAlreadyExistedException(
                            "A court with this number already exists in the facility"));
                }
                // PostgreSQL reports the constraint name; H2 reports its generated backing index.
                if (constraint != null && (constraint.equalsIgnoreCase("uq_facilities_name_address")
                        || constraint.toLowerCase(Locale.ROOT).contains(".uq_facilities_name_address_index_"))) {
                    return handleResourceAlreadyExistedException(new ResourceAlreadyExistedException(
                            "A facility with this name and address already exists"));
                }
            }
        }
        throw ex;
    }

    @ExceptionHandler(FacilityInactiveException.class)
    public ResponseEntity<ProblemDetail> handleFacilityInactive(FacilityInactiveException exception){
        ProblemDetail problemDetail = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, exception.getMessage());
        problemDetail.setTitle("Facility Inactive");
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(problemDetail);
    }


    @ExceptionHandler(FacilityUnableToInactiveException.class)
    public ResponseEntity<ProblemDetail> handleFacilityUnableToInActive(FacilityUnableToInactiveException ex){
        ProblemDetail problemDetail = ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, ex.getMessage());
        problemDetail.setTitle("Unable to Inactive");
        return ResponseEntity.status(HttpStatus.CONFLICT).body(problemDetail);
    }
}
