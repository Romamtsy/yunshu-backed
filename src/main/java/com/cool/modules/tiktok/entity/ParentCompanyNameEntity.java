package com.cool.modules.tiktok.entity;

import com.cool.core.base.BaseEntity;
import com.mybatisflex.annotation.Table;
import com.tangzc.mybatisflex.autotable.annotation.ColumnDefine;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@Table(value = "parent_company_name", comment = "所属公司分类表")
public class ParentCompanyNameEntity extends BaseEntity<ParentCompanyNameEntity> {

    /** 客户名称 */
    @ColumnDefine(comment = "客户名称")
    private String customerName;


    @ColumnDefine(comment = "所属公司")
    private String company;


}
