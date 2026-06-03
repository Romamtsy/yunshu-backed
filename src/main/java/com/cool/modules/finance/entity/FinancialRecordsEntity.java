package com.cool.modules.finance.entity;

import com.cool.core.annotation.TokenIgnore;
import com.cool.core.base.BaseEntity;
import com.fasterxml.jackson.annotation.JsonFormat;
import com.mybatisflex.annotation.Column;
import com.mybatisflex.annotation.Table;
import com.tangzc.mybatisflex.autotable.annotation.ColumnDefine;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Getter
@Setter
@Table(value = "fin_record", comment = "财务-财务记录")
public class FinancialRecordsEntity extends BaseEntity<FinancialRecordsEntity> {

    /** 数据类型 */
    @ColumnDefine(comment = "数据类型(二代/对公)")
    private String dataType;

    /** 平台 */
    @ColumnDefine(comment = "分类(千川/AD/本地推/小红书)")
    private String classify;

    /** 银行流水号 */
    @ColumnDefine(comment = "银行流水号(数据唯一标识符)")
    private String bankTransactionNumber;

    /** 转账金额 */
    @ColumnDefine(comment = "转账金额(+/-)",type = "DECIMAL(15,2)")
    private BigDecimal amount;

    /** 交易时间 */
    @ColumnDefine(comment = "交易时间")
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime tradeTime;

    /** 收款方账号 */
    @ColumnDefine(comment = "收款方户名")
    private String payeeAccountName;

    /** 备注 */
    @ColumnDefine(comment = "备注")
    private String remark;

    /** 记录状态 */
    @ColumnDefine(comment = "记录状态;未确认,已确认",defaultValue = "未确认")
    private String recordStatus;

    /** 图片链接 */
    @ColumnDefine(comment = "图片链接")
    private String imgUrl;

    /** 所属集团 */
    @ColumnDefine(comment = "所属集团")
    @Column(ignore = true)
    private String groupName;

}
