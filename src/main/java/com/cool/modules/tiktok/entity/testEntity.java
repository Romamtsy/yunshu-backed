package com.cool.modules.tiktok.entity;

import com.cool.core.base.BaseEntity;
import com.mybatisflex.annotation.Table;
import com.tangzc.mybatisflex.autotable.annotation.ColumnDefine;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@Table(value = "test", comment = "测试")
public class testEntity extends BaseEntity<testEntity> {

    /** 平台类型（如 AD、本地推、千川等） */
    @ColumnDefine(comment = "平台")
    private String platform1;

    /** 政策名称 */
    @ColumnDefine(comment = "政策")
    private String policy1111;

    /** 拿点金额 */
    @ColumnDefine(type = "DECIMAL(18,2)",comment = "红包金额")
    private Double getMoney111111;

}
