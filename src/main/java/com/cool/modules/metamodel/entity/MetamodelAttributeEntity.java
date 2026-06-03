package com.cool.modules.metamodel.entity;

import com.cool.core.base.BaseEntity;
import com.mybatisflex.annotation.Table;
import com.tangzc.mybatisflex.autotable.annotation.ColumnDefine;
import lombok.Getter;
import lombok.Setter;
import org.dromara.autotable.annotation.Index;
import org.dromara.autotable.annotation.enums.IndexTypeEnum;
import org.springframework.data.annotation.Version;

@Getter
@Setter
@Table(value = "metamodel_attribute", comment = "元模型-属性")
public class MetamodelAttributeEntity extends BaseEntity<MetamodelAttributeEntity> {

    @ColumnDefine(comment = "属性编码", notNull = true)
    private String attributeCode;

    @ColumnDefine(comment = "属性显示名称", notNull = true)
    private String attributeName;

//    @ColumnDefine(comment = "字段类型(base-基础 business-业务)", notNull = true)
//    private String attributeType;

    @ColumnDefine(comment = "所属模型ID", notNull = true)
    private Long modelId;

//    @ColumnDefine(comment = "数据类型('STRING','INTEGER','DECIMAL','BOOLEAN','DATE','DATETIME','ENUM','JSON')", notNull = true)
//    private String dataType;

//    @ColumnDefine(comment = "是否必填 0-否 1-是", notNull = true,defaultValue = "1")
//    private Integer isRequired;

//    @ColumnDefine(comment = "是否唯一 0-否 1-是", notNull = true,defaultValue = "1")
//    private Integer isUnique;

//    @ColumnDefine(comment = "是否可修改 0-否 1-是", notNull = true,defaultValue = "1")
//    private Integer isUpdate;

//    @ColumnDefine(comment = "默认值")
//    private String defaultValue;

//    @ColumnDefine(comment = "规则类型")
//    private String ruleType;

//    @ColumnDefine(comment = "验证规则")
//    private String validationRules;

    @ColumnDefine(comment = "属性描述")
    private String description;

    @ColumnDefine(comment = "显示顺序", notNull = true,defaultValue = "0")
    private Integer displayOrder;

    @Version
    @ColumnDefine(comment = "版本号")
    private Long version = 0L;
}
