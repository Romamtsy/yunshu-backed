package com.cool.modules.x2.service;

import cn.hutool.json.JSONObject;
import com.cool.core.base.BaseService;
import com.cool.modules.x2.entity.SPUDetailEntity;
import com.cool.modules.x2.vo.SPUDoubleMeetSpuPageVo;
import com.cool.modules.x2.vo.SPUPlantingSellPageVo;
import com.mybatisflex.core.paginate.Page;

import java.util.List;

/**
 * 小红书x2-SPU详情指标
 */
public interface SPUDetailService extends BaseService<SPUDetailEntity> {

    /**
     * 小红书x2-获取SPU数据
     * @return T/F
     */
    void getSPUDetailList() throws Exception;

//    /**
//     * 小红书x2-计算SPU数据
//     * @return T/F
//     */
//    void countSPUDetailList() throws Exception;


    /**
     * 小红书x2-SPU详情数据分页
     * @return List<AccountMonitorEntity></>
     */
    Page SPUDoubleMeetSpuPage(JSONObject requestParams, Page<SPUDoubleMeetSpuPageVo> page);

    Page plantingSellPage(JSONObject requestParams, Page<SPUPlantingSellPageVo> page);

    List<String> doubleMonthList();
}
