package com.cool.modules.metadata.mapper;


import com.alibaba.fastjson2.JSONObject;
import com.mybatisflex.core.BaseMapper;
import com.cool.modules.metadata.entity.MetadataInfoEntity;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * 元数据管理-元数据信息
 */
public interface MetadataInfoMapper extends BaseMapper<MetadataInfoEntity> {

    /**
     * 查询所有数据
     */
    @Select("SELECT * FROM 基础返点表主表")
    List<JSONObject> selectAllForBase();

    /**
     * 查询所有剔除广告主
     */
    @Select("SELECT name FROM 剔除表")
    List<String> updateTichu();


    /**
     * 查询所有剔除广告主
     */
    @Select("SELECT * FROM sheet1")
    List<JSONObject> selectCost();


}
