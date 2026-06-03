package com.cool.modules.x2.entity;

import com.cool.core.base.BaseEntity;
import com.mybatisflex.annotation.Table;
import com.tangzc.mybatisflex.autotable.annotation.ColumnDefine;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@Table(value = "xhs_ad_industry_match", comment = "小红书x2-行业匹配表")
public class AdIndustryMatchEntity extends BaseEntity<AdIndustryMatchEntity> {

    @ColumnDefine(comment = "专业号一级行业")
    private String firstAdIndustryName;

    @ColumnDefine(comment = "专业号二级行业")
    private String secondAdIndustryName;

    @ColumnDefine(comment = "所属行业")
    private String industry;

}
