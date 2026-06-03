package com.cool.modules.tiktok.entity;

import com.cool.core.base.BaseEntity;
import com.mybatisflex.annotation.Table;
import com.tangzc.mybatisflex.autotable.annotation.ColumnDefine;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@Table(value = "bidding_category", comment = "抖音-竞价类别")
public class BiddingCategoryEntity extends BaseEntity<BiddingCategoryEntity> {

    @ColumnDefine(comment = "一级类目")
    private String first;

    @ColumnDefine(comment = "二级类目")
    private String second;

    @ColumnDefine(comment = "竞价类别")
    private String tag;

}
