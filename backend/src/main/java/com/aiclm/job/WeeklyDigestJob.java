package com.aiclm.job;

import com.aiclm.common.Consts;
import com.aiclm.entity.Contract;
import com.aiclm.entity.SysUser;
import com.aiclm.mapper.ContractMapper;
import com.aiclm.service.NotificationService;
import com.aiclm.service.OrgService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.stream.Collectors;

/**
 * 周度风险通报：将履约异常合同汇总推送至法务
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class WeeklyDigestJob {

    private final ContractMapper contractMapper;
    private final NotificationService notificationService;
    private final OrgService orgService;

    @Scheduled(cron = "${app.job.weekly-digest-cron}")
    public void run() {
        List<Contract> abnormal = contractMapper.selectList(new QueryWrapper<Contract>()
                .eq("performance_abnormal", 1));
        if (abnormal.isEmpty()) {
            return;
        }
        String detail = abnormal.stream()
                .map(c -> c.getContractNo() + "（" + c.getTitle() + "）")
                .collect(Collectors.joining("；"));
        String content = "本周履约异常合同共 " + abnormal.size() + " 份：" + detail;
        List<SysUser> receivers = orgService.findUsersByRole("LEGAL_REVIEWER", null);
        receivers.addAll(orgService.findUsersByRole("LEGAL_DIRECTOR", null));
        for (SysUser receiver : receivers) {
            notificationService.create(receiver.getId(), Consts.NOTIFY_WEEKLY_DIGEST, "周度风险通报", content,
                    "contract", null);
        }
        log.info("周度风险通报已推送，异常合同 {} 份", abnormal.size());
    }
}
