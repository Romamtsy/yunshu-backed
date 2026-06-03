package com.cool.modules.metadata.service;

import com.alibaba.fastjson2.JSONObject;
import com.cool.core.base.BaseService;
import com.cool.core.request.R;
import com.cool.modules.metadata.entity.MetadataInfoEntity;

/**
 * 元数据管理-元数据信息
 */
public interface MetadataInfoService extends BaseService<MetadataInfoEntity> {

    /**
     * 构建元数据属性JSON
     * @param metadataInfo 元数据实体
     * @return 处理后的元数据实体
     */
    MetadataInfoEntity buildMetadataAttributes(MetadataInfoEntity metadataInfo, JSONObject jsonObject);

    /**
     * 更新元数据属性值
     * @param metadataInfo 元数据实体
     * @param attributeCode 属性编码
     * @param value 属性值
     * @return 更新后的元数据实体
     */
    MetadataInfoEntity updateAttributeValue(MetadataInfoEntity metadataInfo,
                                            String attributeCode,
                                            Object value);

    /**
     * 更新账户元数据及属性值
     * @return T/F
     */
    R saveAccount() throws Exception;


    /**
     * 更新广告主元数据及属性值
     * @return T/F
     */
    R saveAdvertiser() throws Exception;

    void updateTichu() throws Exception;
    void updateCost() throws Exception;

    /**
     * 更新 计划+素材 元数据及属性值
     * @return T/F
     */
    void savePlanAndMaterialAd() throws Exception;
    void savePlanAndMaterialQianchuan() throws Exception;
    void savePlanAndMaterialLocal() throws Exception;
    void savePlanAndMaterialAgent() throws Exception;
    void syncRickData() throws Exception;



    /**
     * 测试千川品牌查询接口
     */
    String checkIsQianchuan(String advertiserName);



    /**
     * 全局自动刷新所属公司标签 (兜底清洗)
     */
    void autoRefreshCompanyBelong();


}
