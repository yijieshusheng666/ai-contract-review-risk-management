package com.aiclm.mapper;

import com.aiclm.entity.Contract;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;

/**
 * 合同主表 Mapper
 */
public interface ContractMapper extends BaseMapper<Contract> {

    /** 状态检查和写入共用同一事务，防止并发提交、审批和归档覆盖彼此。 */
    default Contract lock(Long id) {
        Contract contract = selectOne(new com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<Contract>()
                .eq("id", id).last("FOR UPDATE"));
        if (contract == null) {
            throw com.aiclm.common.BizException.notFound("合同不存在：" + id);
        }
        return contract;
    }
}
