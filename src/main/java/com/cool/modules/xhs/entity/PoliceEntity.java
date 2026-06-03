package com.cool.modules.xhs.entity;

import com.cool.core.base.BaseEntity;


import com.cool.modules.xhs.entity.util.XhsAdvancePayment;
import com.cool.modules.xhs.entity.util.XhsRebate;
import com.mybatisflex.annotation.Table;
import com.tangzc.mybatisflex.autotable.annotation.ColumnDefine;
import com.cool.core.mybatis.handler.Fastjson2TypeHandler;
import lombok.Getter;
import lombok.Setter;

import com.mybatisflex.annotation.Column;

import com.fasterxml.jackson.annotation.JsonFormat;
import java.time.LocalDateTime;
import java.util.List;

@Getter
@Setter
@Table(value = "xhs_policy", comment = "小红书-政策管理")
public class PoliceEntity extends BaseEntity<PoliceEntity> {
    /* =====================
     * 基础字段
     * ===================== */

    @ColumnDefine(comment = "子账户ID")
    private String subAccountId;

    @ColumnDefine(comment = "子账户名称")
    private String subAccountName;

    @ColumnDefine(comment = "集团名称")
    private String customerShortName;

    @ColumnDefine(comment = "打款方列表")
    private String payCompany;

    @ColumnDefine(comment = "开户时间")
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private LocalDateTime openDate;

    @ColumnDefine(comment = "客户主体")
    private String customer;

    @Column("customer_type")
    @ColumnDefine(comment = "客户类型")
    private String customerType;

    @ColumnDefine(comment = "合作状态")
    private String cooperateStatus;

    @ColumnDefine(comment = "商务人员")
    private String businessman;

    @ColumnDefine(comment = "备注")
    private String remark;

    @ColumnDefine(comment = "末消日期")
    private String lastUseDate;

    /* =====================
     * 政策返点字段
     * ===================== */

    @ColumnDefine(comment = "默认返点")
    private Double defaultRebate;

    @ColumnDefine(comment = "单月返点", type = "LONGTEXT")
    @Column(typeHandler = Fastjson2TypeHandler.class)
    private List<XhsRebate> monthRebate;

    @ColumnDefine(comment = "双月返点", type = "LONGTEXT")
    @Column(typeHandler = Fastjson2TypeHandler.class)
    private List<XhsRebate> biMonthRebate;

    @ColumnDefine(comment = "垫付款类型", type = "LONGTEXT")
    @Column(typeHandler = Fastjson2TypeHandler.class)
    private List<XhsAdvancePayment> advancePayment;

}
