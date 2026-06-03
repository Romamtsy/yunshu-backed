package com.cool.modules.general.entity;


import com.cool.core.base.BaseEntity;
import com.mybatisflex.annotation.Table;
import com.tangzc.mybatisflex.autotable.annotation.ColumnDefine;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

@Getter
@Setter
@Table(value = "token", comment = "token存放")
public class TokenEntity extends BaseEntity<TokenEntity> {

    /**
     * 来源类型
     */
    private String tokenType;

    @ColumnDefine(comment = "代理商ID")
    private Long agentId;

    @ColumnDefine(comment = "状态 0-禁用 1-启用", defaultValue = "1")
    private Integer status;
    /**
     * 授权token
     */
    @ColumnDefine(comment = "授权token", length=2048)
    private String accessToken;
    /**
     * 授权token过期时间
     */
    private LocalDateTime accessTokenExpires;
    /**
     * 刷新token
     */
    private String refreshToken;
    /**
     * 刷新token过期时间
     */
    private LocalDateTime refreshTokenExpires;

}
