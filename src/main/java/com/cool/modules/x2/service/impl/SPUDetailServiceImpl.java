package com.cool.modules.x2.service.impl;

import cn.hutool.core.util.StrUtil;
import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONArray;
import com.alibaba.fastjson2.JSONObject;
import com.cool.core.base.BaseServiceImpl;
import com.cool.core.publics.xiaohongshu.XhsApiUtil;
import com.cool.modules.general.entity.TokenEntity;
import com.cool.modules.general.service.TokenService;
import com.cool.modules.x2.entity.SPUDetailEntity;
import com.cool.modules.x2.mapper.SPUDetailMapper;
import com.cool.modules.x2.service.SPUDetailService;
import com.cool.modules.x2.vo.SPUDoubleMeetSpuPageVo;
import com.cool.modules.x2.vo.SPUPlantingSellPageVo;
import com.mybatisflex.core.paginate.Page;
import com.mybatisflex.core.query.QueryWrapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import static com.cool.modules.x2.entity.table.SPUDetailEntityTableDef.SPUDETAIL_ENTITY;
import static com.mybatisflex.core.query.QueryMethods.*;

/**
 * 小红书x2-SPU详情指标
 */
@Service
public class SPUDetailServiceImpl extends BaseServiceImpl<SPUDetailMapper, SPUDetailEntity> implements SPUDetailService {

    private static final Logger log = LoggerFactory.getLogger(TargetDetailServiceImpl.class);
    private TokenService tokenService;


    public SPUDetailServiceImpl(TokenService tokenService) {
        this.tokenService  = tokenService;
    }

    /**
     * 小红书x2-获取SPU数据（拆成每天独立抓取）
     */
    @Transactional
    @Override
    public void getSPUDetailList() throws Exception {

        // 获取 cookie

        TokenEntity token = tokenService.list(
                new QueryWrapper().create().eq(TokenEntity::getTokenType, "xhs-access-token-partner")
        ).stream().findFirst().orElse(null);

        if (token == null) {
            throw new RuntimeException("❌ 未找到 xhs-access-token-partner");
        }

        String cookie = "access-token-partner.xiaohongshu.com=" + token.getAccessToken();

        // 时间范围（例如 60 天）
//        LocalDate start = LocalDate.of(2025, 7, 1);
//        LocalDate end = LocalDate.of(2025, 12, 16);
        LocalDate end = LocalDate.now().minusDays(1);
        LocalDate start = end.minusDays(7);

        log.info("🚀 小红书 SPU 数据同步开始，时间区间：{} 至 {}", start, end);

        // 🔥🔥 循环每天：start → end
        for (LocalDate day = start; !day.isAfter(end); day = day.plusDays(1)) {

            String dayStr = day.toString();
            log.info("📌 正在同步日期：{}", dayStr);

            int pageNo = 1;
            int pageSize = 100;

            List<SPUDetailEntity> dayDataList = new ArrayList<>();

            // 分页抓取所有当天数据
            while (true) {
                String body = XhsApiUtil.getSPUDetailData(cookie, pageNo, pageSize, dayStr, dayStr);

                JSONObject json = JSON.parseObject(body);
                JSONObject detailListVo = json.getJSONObject("data").getJSONObject("detailListVo");
                JSONArray detailVoList = detailListVo.getJSONArray("detailVoList");
                int pageCount = detailListVo.getIntValue("pageCount");

                log.info("➡ 日期 {} - 第 {}/{} 页，共 {} 条", dayStr, pageNo, pageCount, detailVoList.size());

                // 临时先放入 List，不直接写库
                for (Object obj : detailVoList) {
                    dayDataList.add(parseDetail((JSONObject)obj, day));
                }

                if (pageNo >= pageCount) break;
                pageNo++;
            }

            // 🚀 一次性写库
            insertSPUDetailBatch(dayDataList);
        }


        log.info("🎉 小红书 SPU 数据同步完成！日期区间 {} 至 {}", start, end);
    }


    private SPUDetailEntity parseDetail(JSONObject item, LocalDate day) {

        JSONArray targetList = item.getJSONArray("targetList");
        if (targetList == null || targetList.isEmpty()) {
            return null;
        }

        // 用 JSONObject 而不是 Map，方便后续类型处理
        JSONObject data = new JSONObject();

        for (Object t : targetList) {
            JSONObject tObj = (JSONObject) t;

            String code = tObj.getString("targetCode");
            String value = tObj.getString("targetValue");

            if (code == null || value == null || value.isBlank()) {
                continue;
            }

            // 去掉千分位
            value = value.replace(",", "");

            data.put(code, value);
        }

        // 关键：支持 snake_case → camelCase
        SPUDetailEntity entity = data.toJavaObject(
                SPUDetailEntity.class,
                com.alibaba.fastjson2.JSONReader.Feature.SupportSmartMatch
        );

        entity.setDateKey(day);
        return entity;
    }


    @Transactional
    public void insertSPUDetailBatch(List<SPUDetailEntity> list) {

        if (list.isEmpty()) return;

        // 提取唯一键：dateKey + spuId + virtualSellerId
        List<String> spuIdList = list.stream().map(SPUDetailEntity::getSpuId).distinct().toList();
        List<String> sellerIdList = list.stream().map(SPUDetailEntity::getVirtualSellerId).distinct().toList();
        LocalDate date = list.get(0).getDateKey();

        // ⬇️ 一次查询旧数据（最关键的降 SQL 操作）
        List<SPUDetailEntity> oldList = list(
                new QueryWrapper().create()
                        .eq(SPUDetailEntity::getDateKey, date)
                        .in(SPUDetailEntity::getSpuId, spuIdList)
                        .in(SPUDetailEntity::getVirtualSellerId, sellerIdList)
        );

        // 把旧数据转为 Map，加速匹配
        Map<String, SPUDetailEntity> oldMap = oldList.stream()
                .collect(Collectors.toMap(
                        e -> e.getSpuId() + "-" + e.getVirtualSellerId(),
                        e -> e
                ));

        List<SPUDetailEntity> newList = new ArrayList<>();
        List<SPUDetailEntity> updateList = new ArrayList<>();

        for (SPUDetailEntity e : list) {
            String key = e.getSpuId() + "-" + e.getVirtualSellerId();
            if (oldMap.containsKey(key)) {
                e.setId(oldMap.get(key).getId());
                updateList.add(e);
            } else {
                newList.add(e);
            }
        }

        // ⬇️ 批量插入
        if (!newList.isEmpty()) {
            saveBatch(newList);
            log.info("新增 {} 条", newList.size());
        }

        // ⬇️ 批量更新
        if (!updateList.isEmpty()) {
            updateBatch(updateList);
            log.info("更新 {} 条", updateList.size());
        }
    }

    /**
     * 小红书x2-种草-双投spu多维表监测
     * @return List<AccountMonitorEntity></>
     */
    @Override
    public Page<SPUDoubleMeetSpuPageVo> SPUDoubleMeetSpuPage(cn.hutool.json.JSONObject params, Page<SPUDoubleMeetSpuPageVo> page) {
        QueryWrapper qw = new QueryWrapper()
                .select(
                        SPUDETAIL_ENTITY.SPU_NAME.as("spuName"),
                        SPUDETAIL_ENTITY.SPU_ID.as("spuId"),
                        SPUDETAIL_ENTITY.VIRTUAL_SELLER_ID.as("virtualSellerId"),
                        SPUDETAIL_ENTITY.VIRTUAL_SELLER_NAME.as("virtualSellerName"),

                        sum(SPUDETAIL_ENTITY.RTB_CASH_COST).as("rtbCashCostAll"),
                        sum(SPUDETAIL_ENTITY.SEEDING_CASH_COST).as("seedingCashCostAll"),
                        sum(SPUDETAIL_ENTITY.CLUE_CASH_COST).as("clueCashCostAll"),
                        sum(SPUDETAIL_ENTITY.CLOSED_ARK_CASH_COST).as("closedArkCashCostAll"),

                        SPUDETAIL_ENTITY.SPU_PGY_COST_ALL.as("pgyTotalCost"),
                        SPUDETAIL_ENTITY.RTB_CASH_COST_ALL.as("doubleMonthTotalCost"),
                        SPUDETAIL_ENTITY.TWO_MONTH.as("doubleMonth"),
                        SPUDETAIL_ENTITY.IS_DOUBLE_MEET_SPU.as("isDoubleInvest"),
                        SPUDETAIL_ENTITY.INDUSTRY.as("industryCategory")
                )
                .from(SPUDETAIL_ENTITY)
                .where(SPUDETAIL_ENTITY.INDUSTRY.eq("消费品"))
                .groupBy(
                        SPUDETAIL_ENTITY.SPU_NAME,
                        SPUDETAIL_ENTITY.SPU_ID,
                        SPUDETAIL_ENTITY.VIRTUAL_SELLER_ID,
                        SPUDETAIL_ENTITY.VIRTUAL_SELLER_NAME,
                        SPUDETAIL_ENTITY.SPU_PGY_COST_ALL,
                        SPUDETAIL_ENTITY.RTB_CASH_COST_ALL,
                        SPUDETAIL_ENTITY.TWO_MONTH,
                        SPUDETAIL_ENTITY.IS_DOUBLE_MEET_SPU,
                        SPUDETAIL_ENTITY.INDUSTRY
                );

        // ========= where 条件 =========
        if (params != null) {
            if (params.containsKey("doubleMonth")) {
                qw.and(SPUDETAIL_ENTITY.TWO_MONTH.eq(params.getStr("doubleMonth")));
            }
            if (params.containsKey("virtualSellerName")) {
                qw.and(SPUDETAIL_ENTITY.VIRTUAL_SELLER_NAME.like(params.getStr("virtualSellerName")));
            }
            if (params.containsKey("spuName")) {
                qw.and(SPUDETAIL_ENTITY.SPU_NAME.like(params.getStr("spuName")));
            }
            if (params.containsKey("isDoubleInvest")) {
                qw.and(SPUDETAIL_ENTITY.IS_DOUBLE_MEET_SPU.like(params.getStr("isDoubleInvest")));
            }
        }

        // 执行分页
        return mapper.paginateAs(page, qw, SPUDoubleMeetSpuPageVo.class);

    }

    /**
     * 小红书x2-电商-种销双投监测多维表
     * @return List<SPUPlantingSellPageVo></>
     */
    @Override
    public Page<SPUPlantingSellPageVo> plantingSellPage(
            cn.hutool.json.JSONObject params,
            Page<SPUPlantingSellPageVo> page) {

        QueryWrapper qw = new QueryWrapper()
                .select(
                        SPUDETAIL_ENTITY.SPU_NAME.as("spuName"),
                        SPUDETAIL_ENTITY.SPU_ID.as("spuId"),
                        SPUDETAIL_ENTITY.VIRTUAL_SELLER_ID.as("virtualSellerId"),
                        SPUDETAIL_ENTITY.VIRTUAL_SELLER_NAME.as("virtualSellerName"),
                        SPUDETAIL_ENTITY.BRAND_COMPANY_NAME.as("brandCompanyName"),

                        // SUM(seeding_cash_cost)
                        sum(SPUDETAIL_ENTITY.SEEDING_CASH_COST).as("seedingCashAll"),

                        // SUM(closed_ark_cash_cost)
                        sum(SPUDETAIL_ENTITY.CLOSED_ARK_CASH_COST).as("closedArkCashAll"),

                        SPUDETAIL_ENTITY.SEEDING_CASH_COST_ALL.as("seedingCashCostAll"),
                        SPUDETAIL_ENTITY.CLOSED_ARK_CASH_COST_ALL.as("closedArkCashCostAll"),

                        SPUDETAIL_ENTITY.IS_PLANTING_SELL.as("isPlantingSell"),
                        SPUDETAIL_ENTITY.INDUSTRY.as("industry"),
                        SPUDETAIL_ENTITY.TWO_MONTH.as("doubleMonth")
                )
                .from(SPUDETAIL_ENTITY)
                .where(SPUDETAIL_ENTITY.INDUSTRY.eq("消费品"))
                .groupBy(
                        SPUDETAIL_ENTITY.SPU_NAME,
                        SPUDETAIL_ENTITY.SPU_ID,
                        SPUDETAIL_ENTITY.VIRTUAL_SELLER_ID,
                        SPUDETAIL_ENTITY.VIRTUAL_SELLER_NAME,
                        SPUDETAIL_ENTITY.BRAND_COMPANY_NAME,
                        SPUDETAIL_ENTITY.SEEDING_CASH_COST_ALL,
                        SPUDETAIL_ENTITY.CLOSED_ARK_CASH_COST_ALL,
                        SPUDETAIL_ENTITY.IS_PLANTING_SELL,
                        SPUDETAIL_ENTITY.INDUSTRY,
                        SPUDETAIL_ENTITY.TWO_MONTH
                );

        /** ========= 动态 where 条件 ========= */
        if (params != null) {

            if (params.containsKey("spuName")) {
                qw.and(SPUDETAIL_ENTITY.SPU_NAME.like(params.getStr("spuName")));
            }
            if (params.containsKey("virtualSellerName")) {
                qw.and(SPUDETAIL_ENTITY.VIRTUAL_SELLER_NAME.like(params.getStr("virtualSellerName")));
            }
            if (params.containsKey("brandCompanyName")) {
                qw.and(SPUDETAIL_ENTITY.BRAND_COMPANY_NAME.like(params.getStr("brandCompanyName")));
            }
            if (params.containsKey("isPlantingSell")) {
                qw.and(SPUDETAIL_ENTITY.IS_PLANTING_SELL.eq(params.getInt("isPlantingSell")));
            }
            if (params.containsKey("doubleMonth")) {
                qw.and(SPUDETAIL_ENTITY.TWO_MONTH.eq(params.getStr("doubleMonth")));
            }
        }

        // 分页查询
        return mapper.paginateAs(page, qw, SPUPlantingSellPageVo.class);
    }


    /**
     * 小红书x2-种获取双月列表+本日所属区间
     * @return List<AccountMonitorEntity></>
     */
    @Override
    public List<String> doubleMonthList() {

        QueryWrapper qw = new QueryWrapper()
                .select(SPUDETAIL_ENTITY.TWO_MONTH)
                .from(SPUDETAIL_ENTITY)
                .groupBy(SPUDETAIL_ENTITY.TWO_MONTH);

        // 👇 直接指定返回 String.class
        return mapper.selectListByQueryAs(qw, String.class);
    }


}