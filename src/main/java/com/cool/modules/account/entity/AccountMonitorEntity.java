package com.cool.modules.account.entity;

import com.alibaba.fastjson2.JSONObject;
import com.cool.core.base.BaseEntity;
import com.mybatisflex.annotation.Column;
import com.mybatisflex.annotation.Table;
import com.tangzc.mybatisflex.autotable.annotation.ColumnDefine;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.Setter;
import org.springframework.data.annotation.Version;

import java.time.LocalDate;
import java.util.Date;
import java.util.List;

@Getter
@Setter
@Table(value = "account_monitor", comment = "客户监控")
public class AccountMonitorEntity extends BaseEntity<AccountMonitorEntity> {

    @ColumnDefine(comment = "账户id", notNull = true)
    private Long accountId;

    @ColumnDefine(comment = "获取日期")
    @Schema(title = "获取日期", description = "格式：`yyyy-mm-dd`")
    private LocalDate getDate;

    @ColumnDefine(comment = "报备标签")
    private String operationTag;

    @ColumnDefine(comment = "第一次系统标签")
    private String monthFirstShowTag;

    @ColumnDefine(comment = "预结算标签")
    private String showTag;

    @ColumnDefine(comment = "是否千川品牌库")
    private Integer isQianchuan;

    @ColumnDefine(type = "DECIMAL(15,2)",comment = "当月总消耗")
    private Double monthCashCostAll;

    @ColumnDefine(type = "DECIMAL(15,2)",comment = "当月竞价消耗")
    private Double monthBiddingCost;

    @ColumnDefine(type = "DECIMAL(15,2)",comment = "昨日消耗")
    private Double yesCashCostAll;

    @ColumnDefine(type = "DECIMAL(15,2)",comment = "昨日竞价消耗")
    private Double l1dPerformanceCost;

    @ColumnDefine(comment = "返点政策")
    private String point;

    @ColumnDefine(comment = "一级类目")
    private String firstClass;

    @ColumnDefine(comment = "二级类目")
    private String secondClass;

    @ColumnDefine(comment = "当月使用率")
    private Double monthVpRatio;

    @ColumnDefine(comment = "本地操作数")
    private Double selfCount;

    @ColumnDefine(comment = "VPN操作数")
    private Double proxyCount;

    @ColumnDefine(comment = "他人操作数")
    private Double otherCount;

    @ColumnDefine(comment = "当月本地操作数")
    private Double monSelfCount;

    @ColumnDefine(comment = "当月VPN操作数")
    private Double monProxyCount;

    @ColumnDefine(comment = "当月他人操作数")
    private Double monOtherCount;

    @ColumnDefine(comment = "昨日使用率")
    private Double yesVpRatio;

    @ColumnDefine(comment = "当月自运营合格率")
    private Double monthOperationRatio;

}
