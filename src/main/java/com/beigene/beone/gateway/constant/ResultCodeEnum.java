package com.beigene.beone.gateway.constant;

import lombok.Getter;

@Getter
public enum ResultCodeEnum {

    SUCCESS("000000", "Success"),
    BAD_REQUEST("900400", "Bad Request"),
    UNAUTHORIZED("900401", "Unauthorized"),
    PAYMENT_REQUIRED("900402", "Payment Required"),
    FORBIDDEN("900403", "Forbidden"),
    NOT_FOUND("900404", "Not Found"),
    METHOD_NOT_ALLOWED("900405", "Method Not Allowed"),
    NOT_ACCEPTABLE("900406", "Not Acceptable"),
    PROXY_AUTHENTICATION_REQUIRED("900407", "Proxy Authentication Required"),
    REQUEST_TIMEOUT("900408", "Request Timeout"),
    OUTBOUND_REQUEST_TOKEN_GET_FAILED("900409", "Outbound Request Token Get Failed"),

    INTERNAL_SERVER_ERROR("900500", "Internal Server Error"),
    NOT_IMPLEMENTED("900501", "Not Implemented"),
    BAD_GATEWAY("900502", "Bad Gateway"),
    SERVICE_UNAVAILABLE("900503", "Service Unavailable"),
    GATEWAY_TIMEOUT("900504", "Gateway Timeout")






    ;

    private final String code;
    private final String message;

    ResultCodeEnum(String code, String message) {
        this.code = code;
        this.message = message;
    }

}
