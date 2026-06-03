package com.cool.modules.cy.entity;

import com.alibaba.fastjson2.JSONObject;
import com.cool.core.base.BaseEntity;
import com.cool.core.mybatis.handler.Fastjson2TypeHandler;
import com.mybatisflex.annotation.Column;
import com.mybatisflex.annotation.Table;
import com.tangzc.mybatisflex.autotable.annotation.ColumnDefine;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@Table(value = "cy_sensitive", comment = "策源-文案敏感词汇表")
public class CySensitiveEntity extends BaseEntity<CySensitiveEntity> {

    @ColumnDefine(comment = "敏感词汇")
    private String sensitiveWord;

}
