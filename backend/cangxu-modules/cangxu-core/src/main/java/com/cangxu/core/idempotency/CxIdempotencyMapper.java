package com.cangxu.core.idempotency;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface CxIdempotencyMapper extends BaseMapper<CxIdempotency> {

    @Select("SELECT * FROM cx_idempotency WHERE operator_id = #{operatorId} AND action = #{action} AND request_key = #{requestKey} LIMIT 1")
    CxIdempotency selectByKey(@Param("operatorId") Long operatorId,
                              @Param("action") String action,
                              @Param("requestKey") String requestKey);

    @Select("SELECT * FROM cx_idempotency WHERE operator_id = #{operatorId} AND action = #{action} AND request_key = #{requestKey} FOR UPDATE")
    CxIdempotency selectForUpdate(@Param("operatorId") Long operatorId,
                                  @Param("action") String action,
                                  @Param("requestKey") String requestKey);
}
