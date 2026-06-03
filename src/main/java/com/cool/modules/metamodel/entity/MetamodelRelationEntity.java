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
@Table(value = "metamodel_relation", comment = "元模型-关系")
public class MetamodelRelationEntity extends BaseEntity<MetamodelRelationEntity> {

    @Index(type = IndexTypeEnum.UNIQUE)
    @ColumnDefine(comment = "关系编码", notNull = true)
    private String relationCode;

    @Index(type = IndexTypeEnum.UNIQUE)
    @ColumnDefine(comment = "关系名称", notNull = true)
    private String relationName;

    @ColumnDefine(comment = "父模型", notNull = true)
    private String parentModel;

    @ColumnDefine(comment = "子模型", notNull = true)
    private Long childModel;

    @ColumnDefine(comment = "业务描述")
    private Long description;

    @Version
    @ColumnDefine(comment = "版本号")
    private Long version = 0L;
}
