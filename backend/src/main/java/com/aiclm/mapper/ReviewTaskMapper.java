package com.aiclm.mapper;

import com.aiclm.entity.ReviewTask;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;
import java.util.Map;

/**
 * 审查任务 Mapper
 */
public interface ReviewTaskMapper extends BaseMapper<ReviewTask> {

    @Select("""
            <script>
            SELECT r.contract_id AS cid,
              TIMESTAMPDIFF(SECOND, MIN(r.started_at),
                (SELECT MAX(a.started_at) FROM approval_instance a WHERE a.contract_id = r.contract_id)) AS secondsSpent,
              MAX(EXISTS(SELECT 1 FROM risk_item k WHERE k.review_task_id = r.id AND k.risk_level = 'HIGH')) AS flagged
            FROM review_task r
            WHERE r.contract_id IN
              <foreach collection="ids" item="id" open="(" separator="," close=")">#{id}</foreach>
            GROUP BY r.contract_id
            </script>
            """)
    List<Map<String, Object>> reviewDurations(
            @Param("ids") List<Long> ids);
}
