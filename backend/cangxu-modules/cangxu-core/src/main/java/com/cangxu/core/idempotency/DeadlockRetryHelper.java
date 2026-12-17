package com.cangxu.core.idempotency;

import com.cangxu.core.exception.CangXuErrorCode;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.CannotAcquireLockException;
import org.springframework.dao.DeadlockLoserDataAccessException;
import org.springframework.stereotype.Component;

import java.sql.SQLException;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Supplier;

/**
 * 数据库死锁有界重试助手：仅对数据库锁冲突/死锁重试整个独立幂等事务，业务异常直接透传。
 */
@Slf4j
@Component
public class DeadlockRetryHelper {

    private static final int MAX_ATTEMPTS = 5;

    public <T> T executeWithRetry(Supplier<T> txAction) {
        int attempt = 0;
        while (true) {
            attempt++;
            try {
                return txAction.get();
            } catch (RuntimeException ex) {
                if (!isRetryableLockFailure(ex) || attempt >= MAX_ATTEMPTS) {
                    if (isRetryableLockFailure(ex)) {
                        throw CangXuErrorCode.CONCURRENT_CONFLICT.toException("并发锁冲突，重试多次后仍未成功，请稍后重试");
                    }
                    throw ex;
                }
                long backoffMs = ThreadLocalRandom.current().nextLong(15, 55);
                log.warn("检测到数据库锁冲突，第 {}/{} 次重试（退避 {}ms）: {}", attempt, MAX_ATTEMPTS, backoffMs, ex.getMessage());
                try {
                    Thread.sleep(backoffMs);
                } catch (InterruptedException ie) {
                    Thread.currentThread().interrupt();
                    throw CangXuErrorCode.CONCURRENT_CONFLICT.toException();
                }
            }
        }
    }

    private boolean isRetryableLockFailure(Throwable ex) {
        Throwable cur = ex;
        while (cur != null) {
            if (cur instanceof DeadlockLoserDataAccessException || cur instanceof CannotAcquireLockException) {
                return true;
            }
            if (cur instanceof SQLException sqlEx && ("40001".equals(sqlEx.getSQLState()) || sqlEx.getErrorCode() == 1213 || sqlEx.getErrorCode() == 1205)) {
                return true;
            }
            cur = cur.getCause();
        }
        return false;
    }
}
