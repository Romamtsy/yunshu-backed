package com.cool.modules.general.entity;


import com.cool.core.base.BaseEntity;
import com.cool.modules.metadata.entity.MetadataInfoEntity;
import com.mybatisflex.annotation.Table;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@Table(value = "general", comment = "通用")
public class GeneralEntity extends BaseEntity<GeneralEntity> {

}
