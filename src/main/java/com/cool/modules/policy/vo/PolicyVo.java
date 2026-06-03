package com.cool.modules.policy.vo;

import com.cool.core.base.BaseEntity;
import com.cool.core.mybatis.handler.Fastjson2TypeHandler;
import com.cool.modules.policy.entity.util.AdvancePayment;
import com.cool.modules.policy.entity.util.Rebate;
import com.mybatisflex.annotation.Column;
import com.tangzc.mybatisflex.autotable.annotation.ColumnDefine;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.Date;
import java.util.List;

@Data
@Schema(description = "客户政策管理 - 展示")
public class PolicyVo extends BaseEntity<PolicyVo> {

    @Schema(description = "广告主 id")
    private Long advertiserId;

    @Schema(description = "广告主名称")
    private String advertiserName;

    @Schema(description = "客户简称")
    private String abbreviation;

    @Schema(description = "末消日期")
    private String lastUseDate;

    @Schema(description = "商务人员")
    private String openDate;

    @Schema(description = "开户时间")
    private String businessman;

    @Schema(description = "标签")
    private String tag;

    @Schema(description = "是否千川品牌库")
    private String isQianchuan;

    @Schema(description = "AM")
    private String am;

    @Schema(description = "客户等级")
    private String advertiserLevel;

    @Schema(description = "合作状态")
    private String cooperationStatus;

    @Schema(description = "充值方式")
    private String payMethods;

    @Schema(description = "二代 - 名称")
    private String secondName;

    @Schema(description = "账户类型")
    private String accountType;

    @Schema(description = "默认返点")
    private Double defaultRebate;

    @Schema(description = "现有返点")
    @Column(typeHandler = Fastjson2TypeHandler.class)  // 自定义类型处理器
    private List<Rebate> nowRebate;

    @Schema(description = "现有返点-A")
    @Column(typeHandler = Fastjson2TypeHandler.class)  // 自定义类型处理器
    private List<Rebate> nowRebateA;

    @Schema(description = "现有返点-B")
    @Column(typeHandler = Fastjson2TypeHandler.class)  // 自定义类型处理器
    private List<Rebate> nowRebateB;

    @Schema(description = "垫付款类型")
    @Column(typeHandler = Fastjson2TypeHandler.class)
    private List<AdvancePayment> advancePayment;

    @Schema(description = "备注")
    private String remark;
}
