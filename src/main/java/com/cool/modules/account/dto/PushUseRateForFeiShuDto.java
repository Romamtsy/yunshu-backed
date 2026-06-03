package com.cool.modules.account.dto;

import com.cool.core.base.BaseEntity;
import com.cool.core.mybatis.handler.Fastjson2TypeHandler;
import com.cool.modules.policy.entity.util.Rebate;
import com.mybatisflex.annotation.Column;
import com.tangzc.mybatisflex.autotable.annotation.ColumnDefine;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.List;

@Data
@Schema(description = "客户账户-飞书使用率巡查通知")
public class PushUseRateForFeiShuDto {

    @Schema(description = "账户ID")
    private Long accountId;

    @Schema(description = "广告主名称")
    private String advertiserName;

    @Schema(description = "账户名称")
    private String accountName;

    @Schema(description = "账户类型")
    private String accountType;

    @Schema(description = "当月使用率")
    private String monthVpRatio;

    @Schema(description = "昨日使用率")
    private String yesVpRatio;

    @Schema(description = "本月消耗")
    private Double totalMonthlyCost;

    @Schema(description = "现有返点")
    private String nowRebate;

    @Schema(description = "客户通知")
    private String accountNotice;

}
