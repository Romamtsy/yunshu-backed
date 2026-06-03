package com.cool.modules.metadata.entity;

import com.alibaba.fastjson2.JSONObject;
import com.cool.core.base.BaseEntity;
import com.cool.core.mybatis.handler.Fastjson2TypeHandler;
import com.fasterxml.jackson.annotation.JsonFormat;
import com.mybatisflex.annotation.Column;
import com.mybatisflex.annotation.Table;
import com.tangzc.mybatisflex.autotable.annotation.ColumnDefine;
import lombok.Getter;
import lombok.Setter;
import org.dromara.autotable.annotation.Ignore;
import org.springframework.data.annotation.Transient;
import org.springframework.data.annotation.Version;

import java.util.Date;

@Getter
@Setter
@Table(value = "metadata_info", comment = "元数据信息管理")
public class MetadataInfoEntity extends BaseEntity<MetadataInfoEntity> {

    @ColumnDefine(comment = "所属模型ID", notNull = true)
    private Long modelId;

    @ColumnDefine(comment = "父级ID")
    private Long parentId;

    @ColumnDefine(comment = "父级所属模型")
    private Long parentModelId;

    @ColumnDefine(comment = "数据类型")
    private String dataType;

    @ColumnDefine(comment = "唯一标识")
    private String onlySign;

    @ColumnDefine(comment = "属性值集合", length=4096)
    @Column(typeHandler = Fastjson2TypeHandler.class)  // 自定义类型处理器
    private JSONObject attributes;

    @ColumnDefine(comment = "业务描述")
    private String description;

    @ColumnDefine(comment = "创建人")
    private String createBy;

    @ColumnDefine(comment = "最后获取时间")
    private Date getTime;

    @ColumnDefine(comment = "是否禁用 0-禁用 1-启用",defaultValue = "1")
    private Integer isDisable;

    @Version
    @ColumnDefine(comment = "版本号")
    private Long version = 0L;
}
