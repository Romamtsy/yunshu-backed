package com.cool.modules.riskcontrol.mapper;

import cn.hutool.json.JSONObject;
import com.mybatisflex.core.BaseMapper;
import com.cool.modules.riskcontrol.entity.RiskControlInfoEntity;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.List;

/**
 * 风控管理-内容管理
 */
public interface RiskControlInfoMapper extends BaseMapper<RiskControlInfoEntity> {


    @Select("SELECT * FROM risk_control_info WHERE foreign_key is null ")
    List<RiskControlInfoEntity> selectAllForeignKey();

    @Select("SELECT * FROM 工作表1")
    List<JSONObject> selectTempMeta();
}
