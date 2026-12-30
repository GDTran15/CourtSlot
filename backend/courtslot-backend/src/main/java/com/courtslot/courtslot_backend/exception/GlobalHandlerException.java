package com.courtslot.courtslot_backend.exception;

import com.courtslot.courtslot_backend.booking.controller.BookingController;
import lombok.extern.slf4j.Slf4j;
import org.hibernate.exception.ConstraintViolationException;
import org.postgresql.util.PSQLException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.web.ErrorResponse;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingRequestHeaderException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.HandlerMethod;

import java.util.HashMap;
import java.util.Map;
import java.util.Locale;

@Slf4j
@RestControllerAdvice
public class GlobalHandlerException {

    @ExceptionHandler(MissingRequestHeaderException.class)
    public ResponseEntity<ProblemDetail> handleMissingHeader(MissingRequestHeaderException ex)
            throws MissingRequestHeaderException {
        if ("Idempotency-Key".equalsIgnoreCase(ex.getHeaderName())) {
            return handleInvalidBooking(new InvalidIdempotencyKeyException("The Idempotency-Key header is required."));
        }
        throw ex;
    }

    @ExceptionHandler({InvalidIdempotencyKeyException.class, BookingPriceLimitException.class})
    public ResponseEntity<ProblemDetail> handleInvalidBooking(RuntimeException ex) {
        return ResponseEntity.badRequest().body(ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, ex.getMessage()));
    }

    @ExceptionHandler(IdempotencyConflictException.class)
    public ResponseEntity<ProblemDetail> handleIdempotencyConflict(IdempotencyConflictException ex) {
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, ex.getMessage()));
    }

    @ExceptionHandler(RuntimeException.class)
    public ResponseEntity<ProblemDetail> handleUnexpectedFailure(RuntimeException ex, HandlerMethod handler) {
        // Preserve Spring's HTTP errors and other controllers' existing exception handling.
        if (ex instanceof ErrorResponse || ex instanceof org.springframework.beans.TypeMismatchException || !BookingController.class.isAssignableFrom(handler.getBeanType())) {
            throw ex;
        }
        if (handler.hasMethodAnnotation(PatchMapping.class)) {
            log.error("Booking cancellation failed", ex);
            return ResponseEntity.internalServerError().body(ProblemDetail.forStatusAndDetail(
                    HttpStatus.INTERNAL_SERVER_ERROR, "Unable to cancel booking"));
        }
        return handleBookingCreationFailure(ex);
    }

    @ExceptionHandler(BookingCreationException.class)
    public ResponseEntity<ProblemDetail> handleBookingCreationFailure(RuntimeException ex) {
        log.error("Booking creation failed", ex);
        return ResponseEntity.internalServerError().body(ProblemDetail.forStatusAndDetail(
                HttpStatus.INTERNAL_SERVER_ERROR, "Unable to create booking"));
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ProblemDetail> handleUnreadableBody(HttpMessageNotReadableException ex) {
        return ResponseEntity.badRequest().body(ProblemDetail.forStatusAndDetail(
                HttpStatus.BAD_REQUEST, "Missing or malformed request body"));
    }

    @ExceptionHandler({InvalidScheduleTimeException.class, InactiveCourtBlackoutException.class})
    public ResponseEntity<ProblemDetail> handleInvalidSchedule(RuntimeException ex) {
        return ResponseEntity.badRequest().body(ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, ex.getMessage()));
    }

    @ExceptionHandler({BlackoutConflictException.class, BookingConflictException.class})
    public ResponseEntity<ProblemDetail> handleScheduleConflict(RuntimeException ex) {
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
    public ResponseEntity<ProblemDetail> handleDatabaseFailure(DataIntegrityViolationException ex, HandlerMethod handler) {
        try {
            return handleDataIntegrityViolation(ex);
        } catch (DataIntegrityViolationException unrecognized) {
            return handleUnexpectedFailure(unrecognized, handler);
        }
    }

    public ResponseEntity<ProblemDetail> handleDataIntegrityViolation(DataIntegrityViolationException ex) {
        for (Throwable cause = ex; cause != null; cause = cause.getCause()) {
            // Hibernate can omit the constraint name for PostgreSQL exclusion violations.
            if (cause instanceof PSQLException pg && "23P01".equals(pg.getSQLState())
                    && pg.getServerErrorMessage() != null) {
                String constraint = pg.getServerErrorMessage().getConstraint();
                if ("excl_booking_items_no_overlap".equals(constraint)) {
                    return handleScheduleConflict(new BookingConflictException(
                            "A requested court was just booked. Choose another time."));
                }
                if ("excl_court_blackouts_no_overlap".equals(constraint)) {
                    return handleScheduleConflict(new BlackoutConflictException("Court blackout overlaps another blackout"));
                }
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
