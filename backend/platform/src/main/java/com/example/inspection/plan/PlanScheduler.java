package com.example.inspection.plan;

import com.example.inspection.plan.dispatch.PlanDispatchService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * cron 扫描任务：把到期的巡检计划转换为任务。与任务状态调度器运行在同一调度线程中。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class PlanScheduler {

    private final PlanDispatchService planDispatchService;

    @Scheduled(fixedDelayString = "${app.scheduler.tick-ms:1000}")
    public void tick() {
        try {
            planDispatchService.fireDuePlans();
        } catch (Exception e) {
            log.error("巡检计划调度器轮询执行失败", e);
        }
    }
}
