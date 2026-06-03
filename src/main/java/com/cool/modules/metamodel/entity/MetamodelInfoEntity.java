package com.cool.modules.metamodel.entity;

import com.cool.core.base.BaseEntity;
import com.mybatisflex.core.keygen.KeyGenerators;
import com.mybatisflex.core.keygen.impl.SnowFlakeIDKeyGenerator;
import com.mybatisflex.annotation.Id;
import com.mybatisflex.annotation.KeyType;
import com.mybatisflex.annotation.Table;
import com.tangzc.mybatisflex.autotable.annotation.ColumnDefine;
import lombok.Getter;
import lombok.Setter;
import org.dromara.autotable.annotation.Index;
import org.dromara.autotable.annotation.enums.IndexTypeEnum;
import org.springframework.data.annotation.Version;

@Getter
@Setter
@Table(value = "metamodel_info", comment = "元模型")
public class MetamodelInfoEntity extends BaseEntity<MetamodelInfoEntity> {

    @Index(type = IndexTypeEnum.UNIQUE)
    @ColumnDefine(comment = "模型编码", notNull = true)
    private String modelCode;

    @Index(type = IndexTypeEnum.UNIQUE)
    @ColumnDefine(comment = "模型名称", notNull = true)
    private String modelName;

    @ColumnDefine(comment = "业务描述")
    private String description;

    @ColumnDefine(comment = "是否父类 0-否 1-是", defaultValue = "1")
    private Integer isParent;

    @Version
    @ColumnDefine(comment = "版本号")
    private Long version = 0L;
}
