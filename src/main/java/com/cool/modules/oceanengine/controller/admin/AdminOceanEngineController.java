package com.cool.modules.oceanengine.controller.admin;

import com.cool.core.annotation.CoolRestController;
import com.cool.core.annotation.TokenIgnore;
import com.cool.modules.oceanengine.service.OceanEngineRpaService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "巨量引擎 RPA 自动化", description = "巨量引擎 RPA 自动化")
@CoolRestController
@RestController
@RequestMapping("/admin/oceanengine/rpa")
@TokenIgnore
public class AdminOceanEngineController {

    @Resource
    private OceanEngineRpaService oceanEngineRpaService;

    @Operation(summary = "手动触发巨量引擎报表拉取并同步飞书", description = "用于本地测试及手动补录数据")
    @PostMapping("/trigger")
    public String triggerRpa() {
        // 由于 RPA 执行时间较长，建议使用异步线程执行，或者直接同步等待查看日志
        new Thread(() -> {
            oceanEngineRpaService.executeRpaFlow();
        }).start();
        return "RPA 任务已在后台启动，请查看服务端控制台日志。如有浏览器弹窗，请配合完成登录。";
    }
}
