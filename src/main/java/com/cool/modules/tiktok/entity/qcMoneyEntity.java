package com.cool.modules.tiktok.entity;

import com.cool.core.base.BaseEntity;
import com.mybatisflex.annotation.Table;
import com.mybatisflex.annotation.Column;
import com.mybatisflex.core.handler.JacksonTypeHandler;
import com.tangzc.mybatisflex.autotable.annotation.ColumnDefine;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.util.Map;

/**
 * 千川客户激励数据实体
 *
 * 说明：
 * - incentiveDetail 使用 JSON 存储
 * - 通过 JacksonTypeHandler 实现 Map <-> JSON 自动序列化
 */
@Getter
@Setter
@Table(value = "qianchuan_getmoney", comment = "千川真实拿点数据")
public class qcMoneyEntity extends BaseEntity<qcMoneyEntity> {

    /** 客户名称 */
    @ColumnDefine(comment = "客户名称")
    private String customerName;

    /**
     * 激励详情（动态字段 JSON）
     */
    @ColumnDefine(type = "JSON", comment = "激励详情 JSON 动态字段")
    @Column(value = "incentive_detail", typeHandler = JacksonTypeHandler.class)
    private Map<String, Object> incentiveDetail;

    /** 总拿点金额（计算汇总字段） */
    @ColumnDefine(type = "DECIMAL(18,2)", comment = "总拿点")
    private BigDecimal totalGet;
}
