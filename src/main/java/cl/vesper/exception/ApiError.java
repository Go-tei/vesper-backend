package cl.vesper.exception;

import java.util.Map;
import org.springframework.http.HttpStatus;

public record ApiError(int status, String code, String message, Map<String, String> fieldErrors) {

    public static ApiError from(HttpStatus status, String message) {
        return new ApiError(status.value(), status.name(), message, Map.of());
    }
}
