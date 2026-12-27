package io.venus.execution.engine;

/** 响应体超过读取上限。 */
class ResponseTooLargeException extends RuntimeException {

    private final long limit;

    ResponseTooLargeException(long limit) {
        super("response body exceeds " + limit + " bytes");
        this.limit = limit;
    }

    long limit() {
        return limit;
    }
}
