package com.cool.modules.xhs.entity;

import com.cool.core.base.BaseEntity;
import com.mybatisflex.annotation.Table;
import com.tangzc.mybatisflex.autotable.annotation.ColumnDefine;
import lombok.Getter;
import lombok.Setter;

/**
 * 小红书-双月新开客户名单
 */
@Getter
@Setter
@Table(value = "xhs_new_customer", comment = "小红书-双月新开客户名单")
public class NewOpenEntity extends BaseEntity<NewOpenEntity> {

    @ColumnDefine(comment = "公司名称")
    private String companyName;

    @ColumnDefine(comment = "所属双月周期，例如 2025_m3_4")
    private String cycle;
}
