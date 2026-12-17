package com.cangxu.core.exception;

import lombok.AllArgsConstructor;
import lombok.Getter;
import org.dromara.common.core.exception.ServiceException;

/**
 * 仓序业务错误码
 */
@Getter
@AllArgsConstructor
public enum CangXuErrorCode {

    WAREHOUSE_ACCESS_DENIED(4031, "无权访问目标仓库或单据"),
    INVALID_ORDER_STATUS(4091, "当前单据状态不允许执行该操作"),
    INSUFFICIENT_STOCK(4092, "可用库存不足"),
    CONCURRENT_CONFLICT(4093, "并发操作冲突，请刷新后重试"),
    IDEMPOTENCY_CONFLICT(4094, "请求键已被其他业务参数占用"),
    IDEMPOTENCY_KEY_REQUIRED(4001, "缺少请求幂等键 X-Idempotency-Key"),
    RESOURCE_IN_USE(4095, "数据已被业务引用，禁止删除，请使用停用");

    private final int code;
    private final String defaultMessage;

    public ServiceException toException() {
        return new ServiceException(this.defaultMessage, this.code);
    }

    public ServiceException toException(String message) {
        return new ServiceException(message, this.code);
    }
}
