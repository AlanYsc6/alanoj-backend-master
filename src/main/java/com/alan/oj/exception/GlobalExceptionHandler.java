package com.alan.oj.exception;

import com.alan.oj.common.BaseResponse;
import com.alan.oj.common.ErrorCode;
import com.alan.oj.common.ResultUtils;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * 全局异常处理器
 *
 */
@RestControllerAdvice
@Slf4j
public class GlobalExceptionHandler {

    @ExceptionHandler(BusinessException.class)
    public BaseResponse<?> businessExceptionHandler(BusinessException e) {
        return ResultUtils.error(e.getCode(), e.getMessage());
    }

    @ExceptionHandler(org.springframework.web.multipart.MaxUploadSizeExceededException.class)
    public BaseResponse<?> oversizedUpload() {
        return ResultUtils.error(ErrorCode.PARAMS_ERROR, "上传文件过大，图片最多 5 MB");
    }

    @ExceptionHandler(RuntimeException.class)
    public BaseResponse<?> runtimeExceptionHandler(RuntimeException e) {
        log.error("请求异常 {}", e.getClass().getSimpleName());
        return ResultUtils.error(ErrorCode.SYSTEM_ERROR, "系统错误");
    }
}
