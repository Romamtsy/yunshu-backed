package com.cool.modules.x2.service.impl;

import cn.hutool.core.util.StrUtil;
import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONArray;
import com.alibaba.fastjson2.JSONObject;
import com.cool.core.base.BaseServiceImpl;
import com.cool.core.publics.xiaohongshu.XhsApiUtil;
import com.cool.core.util.CoolSecurityUtil;
import com.cool.modules.general.entity.TokenEntity;
import com.cool.modules.general.service.TokenService;
import com.cool.modules.x2.entity.UnbindNoteDetailEntity;
import com.cool.modules.x2.mapper.UnbindNoteDetailMapper;
import com.cool.modules.x2.service.UnbindNoteDetailService;
import com.cool.modules.x2.vo.UnbindNotePageVo;
import com.mybatisflex.core.paginate.Page;
import com.mybatisflex.core.query.QueryMethods;
import com.mybatisflex.core.query.QueryWrapper;
import com.mybatisflex.core.update.UpdateChain;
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

import static com.cool.modules.x2.entity.table.UnbindNoteDetailEntityTableDef.UNBIND_NOTE_DETAIL_ENTITY;

/**
 * 小红书x2-解绑笔记监控详情
 */
@Service
public class UnbindNoteDetailServiceImpl extends BaseServiceImpl<UnbindNoteDetailMapper, UnbindNoteDetailEntity> implements UnbindNoteDetailService {

    private static final Logger log = LoggerFactory.getLogger(TargetDetailServiceImpl.class);
    private TokenService tokenService;

    public UnbindNoteDetailServiceImpl(TokenService tokenService) {
        this.tokenService  = tokenService;

    }

    /**
     * 小红书x2-获取解绑笔记监控详情（逐天独立抓取）
     */
    @Transactional
    @Override
    public void getUnbindNoteDetailList() throws Exception {

        // 获取 cookie
        TokenEntity token = tokenService.list(
                new QueryWrapper().create().eq(TokenEntity::getTokenType, "xhs-access-token-partner")
        ).stream().findFirst().orElse(null);

        if (token == null) {
            throw new RuntimeException("❌ 未找到 xhs-access-token-partner");
        }

        String cookie = "access-token-partner.xiaohongshu.com=" + token.getAccessToken();

        // 时间范围（7天/60天 可自改）
        LocalDate end = LocalDate.now().minusDays(1);
        LocalDate start = end.minusDays(7);

        log.info("🚀 小红书解绑笔记监控数据同步开始，时间区间：{} 至 {}", start, end);

        // 🔥🔥 逐天抓取
        for (LocalDate day = start; !day.isAfter(end); day = day.plusDays(1)) {

            String dayStr = day.toString();
            log.info("📌 正在同步日期：{}", dayStr);

            int pageNo = 1;
            int pageSize = 100;

            // 当天数据
            List<UnbindNoteDetailEntity> dayDataList = new ArrayList<>();

            // 分页抓取
            while (true) {

                String body = XhsApiUtil.getUnbindNoteDetailData(
                        cookie,
                        pageNo,
                        pageSize,
                        dayStr,
                        dayStr
                );

                JSONObject json = JSON.parseObject(body);
                JSONObject detailListVo = json.getJSONObject("data").getJSONObject("detailListVo");
                JSONArray detailVoList = detailListVo.getJSONArray("detailVoList");
                int pageCount = detailListVo.getIntValue("pageCount");

                log.info("➡ 日期 {} - 第 {}/{} 页，共 {} 条", dayStr, pageNo, pageCount, detailVoList.size());

                // 解析装入 List
                for (Object obj : detailVoList) {
                    dayDataList.add(parseUnbindNote((JSONObject) obj, day));
                }

                if (pageNo >= pageCount) break;
                pageNo++;
            }

            // 🚀 当天批量写库（减少 SQL）
            batchInsertOrUpdateUnbindNotes(dayDataList);
        }

        log.info("🎉 小红书解绑笔记监控数据同步完成！区间：{} 至 {}", start, end);
    }



    private UnbindNoteDetailEntity parseUnbindNote(JSONObject item, LocalDate day) {

        JSONArray targetList = item.getJSONArray("targetList");

        Map<String, Object> map = new HashMap<>();

        for (Object t : targetList) {
            JSONObject tObj = (JSONObject) t;
            String code = tObj.getString("targetCode");
            String value = tObj.getString("targetValue");

            if (value != null) value = value.replace(",", "");

            map.put(code, value);
        }

        // snake → camel
        String jsonStr = JSON.toJSONString(map);
        jsonStr = StrUtil.toCamelCase(jsonStr);

        UnbindNoteDetailEntity entity = JSON.parseObject(jsonStr, UnbindNoteDetailEntity.class);
        entity.setDateKey(day);

        return entity;
    }

    @Transactional
    public void batchInsertOrUpdateUnbindNotes(List<UnbindNoteDetailEntity> list) {

        if (list.isEmpty()) return;

        List<String> noteIds = list.stream().map(UnbindNoteDetailEntity::getNoteId).toList();
        List<LocalDate> dates  = list.stream().map(UnbindNoteDetailEntity::getDateKey).toList();

        // 一次查旧数据
        List<UnbindNoteDetailEntity> oldList = list(
                new QueryWrapper().create()
                        .in(UnbindNoteDetailEntity::getNoteId, noteIds)
                        .in(UnbindNoteDetailEntity::getDateKey, dates)
        );

        Map<String, UnbindNoteDetailEntity> oldMap = oldList.stream()
                .collect(Collectors.toMap(
                        e -> e.getNoteId() + "-" + e.getDateKey() + "-" + e.getVirtualSellerId(),
                        e -> e
                ));

        List<UnbindNoteDetailEntity> addList = new ArrayList<>();
        List<UnbindNoteDetailEntity> updateList = new ArrayList<>();

        for (UnbindNoteDetailEntity e : list) {
            String key = e.getNoteId() + "-" + e.getDateKey() + "-" + e.getVirtualSellerId();
            if (oldMap.containsKey(key)) {
                e.setId(oldMap.get(key).getId());
                updateList.add(e);
            } else {
                addList.add(e);
            }
        }

        if (!addList.isEmpty()) saveBatch(addList);
        if (!updateList.isEmpty()) updateBatch(updateList);
    }


    @Override
    public Page<UnbindNotePageVo> unbindNotePage(cn.hutool.json.JSONObject params, Page<UnbindNotePageVo> page) {

        QueryWrapper qw = new QueryWrapper()
                .select(
                        UNBIND_NOTE_DETAIL_ENTITY.TWO_MONTH.as("doubleMonth"),
                        UNBIND_NOTE_DETAIL_ENTITY.NOTE_ID.as("noteId"),
                        UNBIND_NOTE_DETAIL_ENTITY.NOTE_TITLE.as("noteTitle"),
                        UNBIND_NOTE_DETAIL_ENTITY.BRAND_COMPANY_NAME.as("brandCompanyName"),
                        UNBIND_NOTE_DETAIL_ENTITY.VIRTUAL_SELLER_ID.as("virtualSellerId"),
                        UNBIND_NOTE_DETAIL_ENTITY.VIRTUAL_SELLER_NAME.as("virtualSellerName"),

                        UNBIND_NOTE_DETAIL_ENTITY.PERSON.as("person"),
                        UNBIND_NOTE_DETAIL_ENTITY.BINDING_STATUS.as("bindingStatus"),
                        UNBIND_NOTE_DETAIL_ENTITY.BINDING_DATE.as("bindingDate"),
                        UNBIND_NOTE_DETAIL_ENTITY.BINDING_REVIEW_STATUS.as("bindingReviewStatus"),
                        UNBIND_NOTE_DETAIL_ENTITY.REMARK.as("remark"),
                        UNBIND_NOTE_DETAIL_ENTITY.IS_NEED_CONNECT.as("isNeedConnect"),

                        QueryMethods.sum(UNBIND_NOTE_DETAIL_ENTITY.COST).as("noteCostAll"),
                        QueryMethods.count(UNBIND_NOTE_DETAIL_ENTITY.NOTE_ID).as("noteCount")
                )
                .from(UNBIND_NOTE_DETAIL_ENTITY);

        // ====== 动态 where 条件（值非空才生效）======
        if (params != null) {

            String noteId = params.getStr("noteId");
            if (StrUtil.isNotBlank(noteId)) {
                qw.and(UNBIND_NOTE_DETAIL_ENTITY.NOTE_ID.like(noteId));
            }

            String brandCompanyName = params.getStr("brandCompanyName");
            if (StrUtil.isNotBlank(brandCompanyName)) {
                qw.and(UNBIND_NOTE_DETAIL_ENTITY.BRAND_COMPANY_NAME.like(brandCompanyName));
            }

            String virtualSellerName = params.getStr("virtualSellerName");
            if (StrUtil.isNotBlank(virtualSellerName)) {
                qw.and(UNBIND_NOTE_DETAIL_ENTITY.VIRTUAL_SELLER_NAME.like(virtualSellerName));
            }

            String person = params.getStr("person");
            if (StrUtil.isNotBlank(person)) {
                qw.and(UNBIND_NOTE_DETAIL_ENTITY.PERSON.like(person));
            }

            String bindingStatus = params.getStr("bindingStatus");
            if (StrUtil.isNotBlank(bindingStatus)) {
                qw.and(UNBIND_NOTE_DETAIL_ENTITY.BINDING_STATUS.eq(bindingStatus));
            }

            String bindingReviewStatus = params.getStr("bindingReviewStatus");
            if (StrUtil.isNotBlank(bindingReviewStatus)) {
                qw.and(UNBIND_NOTE_DETAIL_ENTITY.BINDING_REVIEW_STATUS.eq(bindingReviewStatus));
            }

            String doubleMonth = params.getStr("doubleMonth");
            if (StrUtil.isNotBlank(doubleMonth)) {
                qw.and(UNBIND_NOTE_DETAIL_ENTITY.TWO_MONTH.eq(doubleMonth));
            }
        }

        // ✅ groupBy 放最后
        qw.groupBy(
                UNBIND_NOTE_DETAIL_ENTITY.TWO_MONTH,
                UNBIND_NOTE_DETAIL_ENTITY.NOTE_ID,
                UNBIND_NOTE_DETAIL_ENTITY.NOTE_TITLE,
                UNBIND_NOTE_DETAIL_ENTITY.BRAND_COMPANY_NAME,
                UNBIND_NOTE_DETAIL_ENTITY.VIRTUAL_SELLER_ID,
                UNBIND_NOTE_DETAIL_ENTITY.VIRTUAL_SELLER_NAME,
                UNBIND_NOTE_DETAIL_ENTITY.PERSON,
                UNBIND_NOTE_DETAIL_ENTITY.BINDING_STATUS,
                UNBIND_NOTE_DETAIL_ENTITY.BINDING_DATE,
                UNBIND_NOTE_DETAIL_ENTITY.BINDING_REVIEW_STATUS,
                UNBIND_NOTE_DETAIL_ENTITY.REMARK,
                UNBIND_NOTE_DETAIL_ENTITY.IS_NEED_CONNECT
        );

        return mapper.paginateAs(page, qw, UnbindNotePageVo.class);
    }

    @Override
    @Transactional
    public void updateFieldByNoteId(UnbindNoteDetailEntity dto) {

        if (dto.getNoteId() == null) {
            throw new RuntimeException("noteId 不能为空");
        }
        String username = CoolSecurityUtil.getAdminUsername();

        UpdateChain<UnbindNoteDetailEntity> chain =
                UpdateChain.of(UnbindNoteDetailEntity.class)
                        .setRaw(UnbindNoteDetailEntity::getUpdateTime, "NOW()")   // 更新时间
                        .set(UnbindNoteDetailEntity::getPerson, username)
                        .where(UnbindNoteDetailEntity::getNoteId).eq(dto.getNoteId());

        // 下面根据前端传值动态加入 set（null 不更新）

        if (dto.getPerson() != null) {
            chain.set(UnbindNoteDetailEntity::getPerson, dto.getPerson());
        }

        if (dto.getBindingStatus() != null) {
            chain.set(UnbindNoteDetailEntity::getBindingStatus, dto.getBindingStatus());
        }

        if (dto.getBindingDate() != null) {
            chain.set(UnbindNoteDetailEntity::getBindingDate, dto.getBindingDate());
        }

        if (dto.getBindingReviewStatus() != null) {
            chain.set(UnbindNoteDetailEntity::getBindingReviewStatus, dto.getBindingReviewStatus());
        }

        if (dto.getRemark() != null) {
            chain.set(UnbindNoteDetailEntity::getRemark, dto.getRemark());
        }

        if (dto.getIsNeedConnect() != null) {
            chain.set(UnbindNoteDetailEntity::getIsNeedConnect, dto.getIsNeedConnect());
        }

        // 执行批量更新
        chain.update();
    }

}