package com.cangxu.core.idempotency;

import com.cangxu.core.exception.CangXuErrorCode;
import com.cangxu.core.security.WarehouseScopeGuard;
import lombok.RequiredArgsConstructor;
import org.dromara.common.core.utils.StringUtils;
import org.dromara.common.json.utils.JsonUtils;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDateTime;
import java.util.HexFormat;

/**
 * 业务幂等助手：在数据库事务内锁定检查幂等键、校验请求摘要、复核仓库权限并持久化成功快照。
 */
@Component
@RequiredArgsConstructor
public class IdempotencyHelper {

    private final CxIdempotencyMapper idempotencyMapper;
    private final WarehouseScopeGuard warehouseScopeGuard;

    public String requireKey(String requestKey) {
        if (StringUtils.isBlank(requestKey)) {
            throw CangXuErrorCode.IDEMPOTENCY_KEY_REQUIRED.toException();
        }
        return requestKey.trim();
    }

    public String sha256(String raw) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest(raw.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 not available", e);
        }
    }

    /**
     * 在当前事务内无锁查询幂等记录（避免高并发空键间隙锁）；若存在则校验摘要并复核权限后返回反序列化结果；不存在返回 null。
     */
    public <T> T checkAndReplay(Long operatorId, String action, String requestKey, String requestHash, Class<T> resultType) {
        CxIdempotency existing = idempotencyMapper.selectByKey(operatorId, action, requestKey);
        if (existing == null) {
            return null;
        }
        if (!existing.getRequestHash().equals(requestHash)) {
            throw CangXuErrorCode.IDEMPOTENCY_CONFLICT.toException();
        }
        if (existing.getWarehouseId() != null) {
            warehouseScopeGuard.checkWarehouseAccess(existing.getWarehouseId());
        }
        return JsonUtils.parseObject(existing.getResponseJson(), resultType);
    }

    /**
     * 同事务内写入幂等成功记录
     */
    public void saveSuccess(Long operatorId, String action, String requestKey, String requestHash,
                            Long warehouseId, String resourceType, Long resourceId, Object responseObj) {
        CxIdempotency record = new CxIdempotency();
        record.setOperatorId(operatorId);
        record.setAction(action);
        record.setRequestKey(requestKey);
        record.setRequestHash(requestHash);
        record.setWarehouseId(warehouseId);
        record.setResourceType(resourceType);
        record.setResourceId(resourceId);
        record.setResponseJson(JsonUtils.toJsonString(responseObj));
        record.setCreateTime(LocalDateTime.now());
        try {
            idempotencyMapper.insert(record);
        } catch (DuplicateKeyException e) {
            throw CangXuErrorCode.CONCURRENT_CONFLICT.toException();
        }
    }
}
