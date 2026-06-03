package com.cool.modules.xhs.service.impl;

import com.alibaba.fastjson2.JSONArray;
import com.alibaba.fastjson2.JSONObject;
import com.cool.core.base.BaseServiceImpl;
import com.cool.core.publics.xiaohongshu.XhsApiUtil;
import com.cool.core.publics.xiaohongshu.XhsEnum;
import com.cool.modules.general.entity.TokenEntity;
import com.cool.modules.general.service.TokenService;
import com.cool.modules.xhs.entity.ManagementEntity;
import com.cool.modules.xhs.mapper.ManagementMapper;
import com.cool.modules.xhs.service.ManagementService;
import com.mybatisflex.core.query.QueryWrapper;
import jakarta.annotation.Resource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;


import java.time.LocalDate;
import java.time.DayOfWeek;


@Service
public class ManagementServiceImpl
        extends BaseServiceImpl<ManagementMapper, ManagementEntity>
        implements ManagementService {

    private static final Logger log = LoggerFactory.getLogger(ManagementServiceImpl.class);

    @Resource
    private TokenService tokenService;

    /**
     * 获取 ads-partner-sid cookie
     */
    private String getPartnerCookie() {
        TokenEntity token = tokenService.getOne(
                QueryWrapper.create()
                        .where(TokenEntity::getTokenType).eq("ads-partner-sid")
        );

        if (token == null || token.getAccessToken() == null) {
            log.error("❌ 未找到 ads-partner-sid 的 token，请在 token 表写入正确值");
            return null;
        }

        return "ads-partner-sid=" + token.getAccessToken();
    }

    /**
     * 同步小红书合作平台「用户管理」列表
     * 会自动分页 + 更新/插入
     */
    @Override
    public void syncUserManagement() {

        String cookie = getPartnerCookie();
        if (cookie == null) {
            log.error("❌ cookie 获取失败，中断同步");
            return;
        }

        int pageIndex = 1;
        int pageSize = 50;

        log.info("🚀 开始同步用户管理列表...");

        while (true) {

            JSONObject pageResult = XhsApiUtil.getUserPage(cookie, pageIndex, pageSize);
            if (pageResult == null) {
                log.error("❌ 第 {} 页请求失败，停止同步", pageIndex);
                break;
            }

            if (!pageResult.getBoolean("success")) {
                log.error("❌ 请求失败: {}", pageResult.getString("msg"));
                break;
            }

            JSONObject data = pageResult.getJSONObject("data");
            int total = data.getIntValue("total");

            JSONArray list = data.getJSONArray("list");
            if (list == null || list.isEmpty()) {
                log.warn("⚠️ 第 {} 页无数据，结束同步", pageIndex);
                break;
            }

            log.info("📦 第 {} 页 / 共 {} 条", pageIndex, total);

            // 逐条处理
            for (int i = 0; i < list.size(); i++) {
                JSONObject item = list.getJSONObject(i);

                String userId = item.getString("userId");
                if (userId == null) userId = item.getString("id");

                // 查是否存在
                ManagementEntity exist = this.getOne(
                        QueryWrapper.create()
                                .where(ManagementEntity::getUserId).eq(userId)
                );

                if (exist == null) {
                    exist = new ManagementEntity();
                }

// 英文 → 中文 映射（写在方法里最直接）
// 状态
                String statusEn = item.getString("status");
                String statusZh = switch (statusEn) {
                    case "ACTIVE" -> "已开通";
                    case "DEACTIVED" -> "已注销";
                    default -> statusEn;
                };

// businessType 业务端口
                String bpEn = item.getString("businessType");
                String bpZh = switch (bpEn) {
                    case "PRICING_BRAND_AGENT" -> "代理商-纯定价广告端口";
                    case "RTB_AGENT" -> "代理商-竞价广告端口";
                    case "DANDELION_AGENT" -> "蒲公英端口";
                    case "MCN" -> "MCN型供应商";
                    case "RTB_SERVICE" -> "服务商-竞价广告端口（非走账）";
                    case "STUDIO_AGENT" -> "个人对公结算账号";
                    case "COMMERCE_MCN" -> "商业MCN";
                    case "CRM_SERVICE_BILLING" -> "服务商-竞价广告端口（走账）";
                    case "CRM_RTB_AGENT" -> "代理商-竞价广告端口II";
                    case "CID_E_COMMERCE" -> "CID非闭环电商";
                    case "XHS_E_COMMERCE" -> "闭环电商";
                    case "BRAND_AGENT" -> "品牌代理";
                    case "BRAND_RTB_AGENT" -> "品牌效果代理";
                    case "BRAND_SERVICE" -> "品牌服务商";
                    case "OTHERS" -> "其他";
                    default -> bpEn;
                };

// accountType
                String atEn = item.getString("type");
                String atZh = switch (atEn) {
                    case "COMMON" -> "通用账号";
                    case "OPERATOR" -> "运营账号";
                    case "PRIMARY" -> "主账号";
                    case "SECONDARY" -> "二级代理商管理账号";
                    default -> atEn;
                };

// 实名认证状态
                Integer auth = item.getInteger("realNameAuthStatus");
                String authZh = switch (auth) {
                    case 0 -> "未实名";
                    case 1 -> "已实名";
                    case 2 -> "审核中";
                    case 3 -> "认证失败";
                    default -> String.valueOf(auth);
                };

// 映射字段写入
                exist.setUserId(userId);
                exist.setUsername(item.getString("name"));
                exist.setStatus(statusZh);
                exist.setBusinessPort(bpZh);
                exist.setAccountType(atZh);
                exist.setAuthStatus(authZh);


                // 保存（自动判断 insert/update）
                this.saveOrUpdate(exist);
                // ★★★ 同步时自动维护当前周（追加模式，不覆盖历史数据）
                maintainWeekStatus(exist);

// 保存（自动判断 insert/update）
                this.saveOrUpdate(exist);

            }

            // 如果不足一页，结束
            if (list.size() < pageSize) break;

            pageIndex++;

            try {
                Thread.sleep(XhsEnum.REQUEST_DELAY);
            } catch (InterruptedException ignored) {
            }
        }

        log.info("🎉 用户管理同步完成！");
    }


    private String getCurrentWeekLabel() {
        LocalDate today = LocalDate.now();
        LocalDate monday = today.with(DayOfWeek.MONDAY);   // 本周周一
        LocalDate sunday = monday.plusDays(6);             // 本周周日
        return monday + " —— " + sunday;
    }

    /**
     * 自动补齐 week_status_json：从 2025-11-01 所在周 → 当前周
     * 已有周保持不变；缺失周全部补 0
     */
    private void maintainWeekStatus(ManagementEntity exist) {

        // 解析 JSON
        JSONObject obj;
        String json = exist.getWeekStatusJson();
        if (json == null || json.isEmpty()) {
            obj = new JSONObject();
        } else {
            obj = JSONObject.parseObject(json);
        }

        // 起始周（你指定的开始时间）
        LocalDate start = LocalDate.of(2025, 11, 1);

        // 对齐到该周的周一
        LocalDate firstMonday = start.with(DayOfWeek.MONDAY);
        if (firstMonday.isBefore(start)) {
            firstMonday = firstMonday.plusWeeks(1);
        }

        // 当前周
        LocalDate today = LocalDate.now();
        LocalDate currentWeekMonday = today.with(DayOfWeek.MONDAY);

        // 从第一周循环补齐直到当前周
        LocalDate monday = firstMonday;
        while (!monday.isAfter(currentWeekMonday)) {

            LocalDate sunday = monday.plusDays(6);
            String label = monday + " —— " + sunday;

            // 只补缺的，不动已有值
            obj.putIfAbsent(label, 0);

            monday = monday.plusWeeks(1);
        }

        exist.setWeekStatusJson(obj.toJSONString());
    }

    @Override
    public void updateWeekStatus(String userId, String weekKey, Integer weekValue) {

        ManagementEntity exist = this.getOne(
                QueryWrapper.create()
                        .where(ManagementEntity::getUserId).eq(userId)
        );

        if (exist == null) {
            throw new RuntimeException("用户不存在：" + userId);
        }

        // 解析 week_status_json
        String json = exist.getWeekStatusJson();
        JSONObject obj = (json == null || json.isEmpty())
                ? new JSONObject()
                : JSONObject.parseObject(json);

        // 只更新指定周
        obj.put(weekKey, weekValue);

        exist.setWeekStatusJson(obj.toJSONString());

        this.updateById(exist);
    }


}
