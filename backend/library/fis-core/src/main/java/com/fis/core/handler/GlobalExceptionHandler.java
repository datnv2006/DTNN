package com.fis.core.handler;

import com.fis.common.constants.ErrorCode;
import com.fis.common.constants.ResponseMessage;
import com.fis.common.model.response.FieldErrorDetail;
import com.fis.core.exception.BadRequestException;
import com.fis.core.exception.InputValidationException;
import com.fis.core.exception.NotFoundException;
import com.fis.core.exception.UnauthorizedException;
import com.fis.core.http.ResponseBuilder;
import jakarta.validation.ValidationException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.http.converter.HttpMessageNotWritableException;
import org.springframework.lang.NonNull;
import org.springframework.validation.BindException;
import org.springframework.validation.BindingResult;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.multipart.MultipartException;
import org.springframework.web.servlet.NoHandlerFoundException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.nio.file.FileSystemException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * @author Phuc Vu Minh
 * @since 15/08/2025
 */
@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {
    
    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(@NonNull MethodArgumentNotValidException ex,
                                                                  @NonNull HttpHeaders headers,
                                                                  @NonNull HttpStatusCode status,
                                                                  @NonNull WebRequest request) {
        log.error(ex.getMessage(), ex);
                List<FieldErrorDetail> errors = extractFieldErrors(ex.getBindingResult());
        return ResponseBuilder.error(HttpStatus.BAD_REQUEST, ResponseMessage.VALIDATION_FAILED,
                ex.getMessage(), ErrorCode.VALIDATION_FAILED, errors);
    }
    
    @Override
    protected ResponseEntity<Object> handleHttpMessageNotReadable(@NonNull HttpMessageNotReadableException ex,
                                                                  @NonNull HttpHeaders headers,
                                                                  @NonNull HttpStatusCode status,
                                                                  @NonNull WebRequest request) {
        log.error(ex.getMessage(), ex);
        String message = (ex.getCause() != null) ? ex.getCause().getMessage() : ex.getMessage();
                return badRequest(ResponseMessage.INVALID, message, ErrorCode.BAD_REQUEST);
    }
    
    @Override
    protected ResponseEntity<Object> handleHttpMessageNotWritable(@NonNull HttpMessageNotWritableException ex,
                                                                  @NonNull HttpHeaders headers,
                                                                  @NonNull HttpStatusCode status,
                                                                  @NonNull WebRequest request) {
        log.error(ex.getMessage(), ex);
        return ResponseBuilder.error(HttpStatus.INTERNAL_SERVER_ERROR, ResponseMessage.INTERNAL_SERVER_ERROR,
                ex.getMessage(), ErrorCode.INTERNAL_ERROR, null);
    }
    
    @Override
    protected ResponseEntity<Object> handleNoResourceFoundException(@NonNull NoResourceFoundException ex,
                                                                    @NonNull HttpHeaders headers,
                                                                    @NonNull HttpStatusCode status,
                                                                    @NonNull WebRequest request) {
        log.debug("NoResourceFoundException: {}", ex.getMessage());
        return ResponseBuilder.error(HttpStatus.NOT_FOUND, ResponseMessage.NOT_FOUND,
                ex.getMessage(), ErrorCode.NOT_FOUND, null);
    }
    
    @Override
    protected ResponseEntity<Object> handleNoHandlerFoundException(@NonNull NoHandlerFoundException ex,
                                                                   @NonNull HttpHeaders headers,
                                                                   @NonNull HttpStatusCode status,
                                                                   @NonNull WebRequest request) {
        log.debug("NoHandlerFoundException: {}", ex.getMessage());
        return ResponseBuilder.error(HttpStatus.NOT_FOUND, ResponseMessage.NOT_FOUND,
                ex.getMessage(), ErrorCode.NOT_FOUND, null);
    }
    
    @ExceptionHandler(BindException.class)
    public ResponseEntity<Object> handleBindException(BindException ex) {
        log.error(ex.getMessage(), ex);
                List<FieldErrorDetail> errors = extractFieldErrors(ex.getBindingResult());
        return ResponseBuilder.error(HttpStatus.BAD_REQUEST, ResponseMessage.VALIDATION_FAILED,
                ex.getMessage(), ErrorCode.VALIDATION_FAILED, errors);
    }
    
    @ExceptionHandler(ValidationException.class)
    public ResponseEntity<Object> handleValidationException(ValidationException ex) {
        log.error(ex.getMessage(), ex);
                return badRequest(ResponseMessage.VALIDATION_FAILED, ex.getMessage(),
                ErrorCode.BUSINESS_VALIDATION_FAILED);
    }
    
    @ExceptionHandler(InputValidationException.class)
    public ResponseEntity<Object> handleInputValidationException(InputValidationException ex) {
        log.error(ex.getMessage(), ex);
                return ResponseBuilder.error(HttpStatus.BAD_REQUEST, ResponseMessage.VALIDATION_FAILED,
                ex.getErrorMessage(), ErrorCode.VALIDATION_FAILED,
                List.of(FieldErrorDetail.builder()
                        .field(ex.getFieldName())
                        .code(ErrorCode.VALIDATION_FAILED)
                        .message(ex.getErrorMessage())
                        .build()));
    }
    
    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Object> handleIllegalArgument(IllegalArgumentException ex) {
        log.error(ex.getMessage(), ex);
                return badRequest(ResponseMessage.INVALID, ex.getMessage(), ErrorCode.BAD_REQUEST);
    }
    
    @ExceptionHandler(BadRequestException.class)
    public ResponseEntity<Object> handleBadRequestException(BadRequestException ex) {
        log.error(ex.getMessage(), ex);
                return badRequest(ResponseMessage.BAD_REQUEST, ex.getMessage(), ErrorCode.BAD_REQUEST);
    }
    
    @ExceptionHandler(UnauthorizedException.class)
    public ResponseEntity<Object> handleUnauthorizedException(UnauthorizedException ex) {
        log.error(ex.getMessage(), ex);
        return ResponseBuilder.error(HttpStatus.UNAUTHORIZED, ResponseMessage.UNAUTHORIZED,
                ex.getMessage(), ErrorCode.UNAUTHORIZED, null);
    }
    
    @ExceptionHandler(NotFoundException.class)
    public ResponseEntity<Object> handleNotFoundException(NotFoundException ex) {
        log.error(ex.getMessage(), ex);
        return ResponseBuilder.error(HttpStatus.NOT_FOUND, ResponseMessage.NOT_FOUND,
                ex.getMessage(), ErrorCode.NOT_FOUND, null);
    }
    
    @ExceptionHandler(MultipartException.class)
    public ResponseEntity<Object> handleMultipartException(MultipartException ex) {
        log.error(ex.getMessage(), ex);
        return ResponseBuilder.error(HttpStatus.INTERNAL_SERVER_ERROR, ResponseMessage.ERROR,
                "File upload failed", ErrorCode.FILE_ERROR, null);
    }
    
    @ExceptionHandler(FileSystemException.class)
    public ResponseEntity<Object> handleFileSystemException(FileSystemException ex) {
        log.error(ex.getMessage(), ex);
        return ResponseBuilder.error(HttpStatus.INTERNAL_SERVER_ERROR, ResponseMessage.ERROR,
                "File upload failed", ErrorCode.FILE_ERROR, null);
    }
    
    @ExceptionHandler(RuntimeException.class)
    public ResponseEntity<Object> handleRuntimeException(RuntimeException ex) {
        return handleUnclassified(ex);
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<Object> handleException(Exception ex) {
        return handleUnclassified(ex);
    }

    // region Private Methods

    /**
     * Lỗi chưa phân loại. Hai việc trước khi rơi về INTERNAL_ERROR:
     * <ol>
     *   <li>Rollback thất bại đè lỗi gốc ({@code TransactionSystemException}, vd Oracle đóng phiên ORA-03113 giữa
     *       transaction) ⇒ trả lời theo LỖI GỐC, không phải "Unable to rollback against JDBC Connection".</li>
     *   <li>Có {@code SQLException} trong chuỗi cause ⇒ log mã ORA + dòng code gọi + câu SQL; client chỉ nhận mã ORA
     *       và vị trí ({@code DATABASE_ERROR}), không nhận SQL. Trước đây {@code ex.getMessage()} của
     *       {@code JDBCException} — có cả câu SQL — trả nguyên về client.</li>
     * </ol>
     */
    private ResponseEntity<Object> handleUnclassified(Exception ex) {
        Throwable app = DbErrorInspector.applicationException(ex);
        // Có lỗi gốc thì chỉ xét lỗi gốc: rollback hỏng vì kết nối chết không được biến lỗi khác (vd NPE) thành lỗi DB
        Optional<DbErrorInspector.DbError> db = DbErrorInspector.inspect(app);
        db.ifPresent(e -> log.error("DB_ERROR {} tại {} | sqlState={} | db={} | sql={}",
                e.code(), e.location(), e.sqlState(), e.dbMessage(), e.sql()));
        log.error(ex.getMessage(), ex);
        if (app != ex) {
            log.error("Lỗi gốc bị lỗi rollback che: {}", app.getMessage(), app);
            ResponseEntity<Object> known = handleKnown(app);
            if (known != null) {
                return known;
            }
        }
        if (db.isPresent()) {
            DbErrorInspector.DbError e = db.get();
            String detail = "Lỗi cơ sở dữ liệu " + e.code() + (e.location() != null ? " tại " + e.location() : "");
            return ResponseBuilder.error(HttpStatus.INTERNAL_SERVER_ERROR, ResponseMessage.ERROR,
                    detail, ErrorCode.DATABASE_ERROR, null);
        }
        return ResponseBuilder.error(HttpStatus.INTERNAL_SERVER_ERROR, ResponseMessage.ERROR,
                app.getMessage(), ErrorCode.INTERNAL_ERROR, null);
    }

    /** Lỗi gốc thuộc loại đã có nhánh riêng ⇒ trả lời đúng nhánh đó; không thì {@code null}. */
    private ResponseEntity<Object> handleKnown(Throwable app) {
        return switch (app) {
            case InputValidationException e -> handleInputValidationException(e);
            case ValidationException e -> handleValidationException(e);
            case BadRequestException e -> handleBadRequestException(e);
            case NotFoundException e -> handleNotFoundException(e);
            case UnauthorizedException e -> handleUnauthorizedException(e);
            case IllegalArgumentException e -> handleIllegalArgument(e);
            case BindException e -> handleBindException(e);
            default -> null;
        };
    }
    
        /**
     * Doi loi validate cua Spring sang mang errors[] theo chuan lien danh.
     *
     * Truoc day tra Map<field, message>. Nay moi phan tu mang them `code` (lay tu ten rule cua
     * Spring: NotNull, Size, Pattern...) de ben tich hop re nhanh duoc ma khong phai so khop cau
     * chu tieng Viet - cau chu doi theo ngon ngu, ma thi khong.
     */
    private List<FieldErrorDetail> extractFieldErrors(BindingResult bindingResult) {
        List<FieldErrorDetail> errors = new ArrayList<>();
        for (FieldError error : bindingResult.getFieldErrors()) {
            errors.add(FieldErrorDetail.builder()
                    .field(error.getField())
                    .code(Optional.ofNullable(error.getCode()).orElse(ErrorCode.VALIDATION_FAILED))
                    .message(Optional.ofNullable(error.getDefaultMessage()).orElse("Invalid"))
                    .build());
        }
        return errors;
    }

    private ResponseEntity<Object> badRequest(String title, String detail, String code) {
        return ResponseBuilder.error(HttpStatus.BAD_REQUEST, title, detail, code, null);
    }
    
    // endregion
}
