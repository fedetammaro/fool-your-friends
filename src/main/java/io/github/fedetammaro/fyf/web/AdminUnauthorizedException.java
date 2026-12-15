package io.github.fedetammaro.fyf.web;

/** Missing or wrong admin password: 401 response (see {@link ApiExceptionHandler}). */
public class AdminUnauthorizedException extends RuntimeException {

    public AdminUnauthorizedException(String message) {
        super(message);
    }
}
