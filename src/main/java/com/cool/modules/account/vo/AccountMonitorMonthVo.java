package com.cool.modules.account.vo;

import com.cool.core.base.BaseEntity;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDate;

@Data
@Schema(description = "客户账户-月度")
public class AccountMonitorMonthVo extends BaseEntity<AccountMonitorMonthVo> {

    @Schema(description = "账户ID")
    private Long accountId;

    @Schema(description = "广告主名称")
    private String advertiserName;

    @Schema(description = "账户名称")
    private String accountName;

    @Schema(description = "账户类型")
    private String accountType;

    @Schema(description = "商务人员")
    private String businessman;

    @Schema(description = "充值方式")
    private String rechargeMethod;

    @Schema(description = "接入情况")
    private String accessSituation;

    @Schema(description = "是否需要监测")
    private String isNeedMonitoring;

    @Schema(description = "年月")
    private String yMonth;

    @Schema(description = "更新时间")
    private String latestDate;

    @Schema(description = "报备标签")
    private String operationTag;

    @Schema(description = "第一次系统标签")
    private String monthFirstShowTag;

    @Schema(description = "预结算标签")
    private String showTag;

    @Schema(description = "是否千川品牌库")
    private Integer isQianchuan;

    @Schema(description = "当月总消耗")
    private Double monthCashCostAll;

    @Schema(description = "当月竞价消耗")
    private Double monthBiddingCost;

    @Schema(description = "昨日消耗")
    private Double yesCashCostAll;

    @Schema(description = "昨日竞价消耗")
    private Double l1dPerformanceCost;

    @Schema(description = "返点政策")
    private String point;

    @Schema(description = "当月使用率")
    private Double monthVpRatio;

    @Schema(description = "当月本地操作数")
    private Double monSelfCount;

    @Schema(description = "当月VPN操作数")
    private Double monProxyCount;

    @Schema(description = "当月他人操作数")
    private Double monOtherCount;

    @Schema(description = "昨日使用率")
    private Double yesVpRatio;

    @Schema(description = "当月自运营合格率")
    private Double monthOperationRatio;
}
