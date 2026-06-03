package com.cool.modules.finance.dto;

import com.cool.core.base.BaseEntity;
import com.mybatisflex.annotation.Table;
import com.tangzc.mybatisflex.autotable.annotation.ColumnDefine;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;

@Data
@Schema(description = "共享钱包-业务台账DTO")
public class SharedWalletDto {

    /* =======================
     * 一、时间维度
     * ======================= */

    @Schema(description = "时间（转账记录时间 yyyy-MM-dd HH:mm:ss）")
    private String dateKey;

    @Schema(description = "月份（yyyy-MM）")
    private String yMonth;



    /* =======================
     * 二、账户 / 客户维度
     * ======================= */

    @Schema(description = "账户名称")
    private String accountName;

    @Schema(description = "账户ID")
    private String accountId;

    @Schema(description = "客户名称")
    private String customerName;

    @Schema(description = "平台（抖音 / 小红书）")
    private String platform;

    @Schema(description = "端口（千川 / 本地推 / AD / 小红书）")
    private String port;


    /* =======================
     * 三、金额类
     * ======================= */

    @Schema(description = "总端充值金额（元）")
    private BigDecimal totalRecharge;

    @Schema(description = "电子币客户充值金额（元）")
    private BigDecimal electronicRecharge;

    @Schema(description = "电子币客户退款金额（元）")
    private BigDecimal electronicRefund;

    @Schema(description = "实际充值金额 = 电子币客户充值 - 电子币客户退款")
    private BigDecimal actualRecharge;


    /* =======================
     * 四、返佣 / 结算
     * ======================= */

    @Schema(description = "对公/个人")
    private String settlementType;

    @Schema(description = "返点信息")
    private String rebateInfo;

    @Schema(description = "应收金额")
    private BigDecimal receivableAmount;

    @Schema(description = "垫付返点")
    private BigDecimal advanceRebate;

    @Schema(description = "垫付返点-A")
    private BigDecimal nowRebateA;

    @Schema(description = "垫付返点-B")
    private BigDecimal nowRebateB;

    @Schema(description = "垫付返点")
    private BigDecimal nowRebate;


    /* =======================
     * 五、组织 & 打款
     * ======================= */

    @Schema(description = "集团名称（用户名）")
    private String groupName;

    @Schema(description = "商务")
    private String businessUser;

    @Schema(description = "打款公司")
    private String payCompany;

    @Schema(description = "打款金额")
    private BigDecimal payAmount;
}
