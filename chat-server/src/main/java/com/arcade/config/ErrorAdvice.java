package com.arcade.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.messaging.handler.annotation.MessageExceptionHandler;
import org.springframework.messaging.simp.annotation.SendToUser;
import org.springframework.web.bind.annotation.ControllerAdvice;

/** 컨트롤러에서 난 예외를 요청한 세션에만 거절 사유로 보낸다 */
@ControllerAdvice
public class ErrorAdvice {

    private static final Logger log = LoggerFactory.getLogger(ErrorAdvice.class);

    @MessageExceptionHandler(IllegalArgumentException.class)
    @SendToUser(destinations = "/queue/errors", broadcast = false)
    public String handleError(IllegalArgumentException e) {
        return e.getMessage();
    }

    /** 잘못된 형식의 요청이나 서버 버그. 사용자에게는 일반 문구만, 자세한 내용은 로그에 */
    @MessageExceptionHandler(Exception.class)
    @SendToUser(destinations = "/queue/errors", broadcast = false)
    public String handleUnexpected(Exception e) {
        log.warn("처리하지 못한 요청", e);
        return "잘못된 요청입니다.";
    }
}
