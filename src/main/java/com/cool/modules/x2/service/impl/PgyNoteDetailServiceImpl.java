package com.cool.modules.x2.service.impl;

import cn.hutool.core.util.StrUtil;
import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONArray;
import com.alibaba.fastjson2.JSONObject;
import com.cool.core.base.BaseServiceImpl;
import com.cool.core.publics.xiaohongshu.XhsApiUtil;
import com.cool.core.publics.xiaohongshu.XhsPgyLoginUtil;
import com.cool.modules.general.entity.TokenEntity;
import com.cool.modules.general.service.TokenService;
import com.cool.modules.x2.entity.PgyNoteDetailEntity;
import com.cool.modules.x2.mapper.PgyNoteDetailMapper;
import com.cool.modules.x2.service.PgyNoteDetailService;
import com.mybatisflex.core.query.QueryWrapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 小红书x2-蒲公英笔记合作数据
 */
@Service
public class PgyNoteDetailServiceImpl extends BaseServiceImpl<PgyNoteDetailMapper, PgyNoteDetailEntity> implements PgyNoteDetailService {

    private static final Logger log = LoggerFactory.getLogger(TargetDetailServiceImpl.class);
    private TokenService tokenService;

    public PgyNoteDetailServiceImpl(TokenService tokenService) {
        this.tokenService  = tokenService;

    }


    /**
     * 蒲公英平台 - 获取笔记列表（分页抓取 + 批量入库）
     */
    @Transactional
    @Override
    public void getPgyNoteListSync() throws Exception {

        // 读取 cookie
        TokenEntity token = tokenService.list(
                new QueryWrapper().create().eq(TokenEntity::getTokenType, "xhs-access-token-pgy")
        ).stream().findFirst().orElse(null);

        if (token == null) {
            throw new RuntimeException("❌ 未找到 xhs-access-token-pgy");
        }

        String cookie = "access-token-pgy.xiaohongshu.com=" + token.getAccessToken();

        // 时间范围
        LocalDate end = LocalDate.now().minusDays(1);
        LocalDate start = end.minusDays(7);

        String startDate = start.toString();
        String endDate   = end.toString();

        log.info("🚀 蒲公英 NoteList 数据同步开始：{} 至 {}", startDate, endDate);

        int pageNum = 1;
        int pageSize = 20;

        List<PgyNoteDetailEntity> totalList = new ArrayList<>();

        while (true) {

            String body = XhsApiUtil.getPgyNoteList(cookie, pageNum, pageSize, startDate, endDate);

            JSONObject json = JSON.parseObject(body);
            JSONObject data = json.getJSONObject("data");

            if (data == null) break;

            JSONArray list = data.getJSONArray("list");   // 关键字段
            int totalPage = data.getIntValue("totalPage"); // 总页数

            log.info("➡ 第 {}/{} 页，{} 条", pageNum, totalPage, list.size());

            for (Object obj : list) {
                totalList.add(parsePgyNote((JSONObject) obj));
            }

            if (pageNum >= totalPage) break;

            pageNum++;
        }

        // 🚀 批量入库
        batchInsertOrUpdatePgyNote(totalList);

        log.info("🎉 蒲公英 NoteList 数据同步完成！共 {} 条", totalList.size());
    }

    private PgyNoteDetailEntity parsePgyNote(JSONObject obj) {

        // 直接把 JSON 转成实体
        return obj.toJavaObject(PgyNoteDetailEntity.class);
    }


    @Transactional
    public void batchInsertOrUpdatePgyNote(List<PgyNoteDetailEntity> list) {

        if (list.isEmpty()) return;

        // 1) 提取所有笔记 ID
        List<String> noteIds = list.stream()
                .map(PgyNoteDetailEntity::getNoteId)
                .toList();

        // 2) 一次查出所有旧数据
        List<PgyNoteDetailEntity> oldList = list(
                new QueryWrapper().create()
                        .in(PgyNoteDetailEntity::getNoteId, noteIds)
        );

        // 3) oldList → Map (key = noteId)
        Map<String, PgyNoteDetailEntity> oldMap = oldList.stream()
                .collect(Collectors.toMap(
                        PgyNoteDetailEntity::getNoteId,
                        e -> e
                ));

        List<PgyNoteDetailEntity> insertList = new ArrayList<>();
        List<PgyNoteDetailEntity> updateList = new ArrayList<>();

        // 4) 分批构建 insert / update 列表
        for (PgyNoteDetailEntity e : list) {

            PgyNoteDetailEntity old = oldMap.get(e.getNoteId());

            if (old != null) {
                // 更新：设置旧记录 ID
                e.setId(old.getId());
                updateList.add(e);
            } else {
                // 新增
                insertList.add(e);
            }
        }

        // 5) 批量插入 / 更新
        if (!insertList.isEmpty()) {
            saveBatch(insertList);
            log.info("🟢 新增 {} 条蒲公英笔记", insertList.size());
        }

        if (!updateList.isEmpty()) {
            updateBatch(updateList);
            log.info("🟡 更新 {} 条蒲公英笔记", updateList.size());
        }
    }





}