package com.cool.modules.xhs.service.impl;

import com.alibaba.fastjson2.JSONObject;
import com.cool.core.base.BaseServiceImpl;
import com.cool.core.publics.xiaohongshu.XhsApiUtil;
import com.cool.core.publics.xiaohongshu.XhsEnum;
import com.cool.modules.general.entity.TokenEntity;
import com.cool.modules.general.service.TokenService;
import com.cool.modules.x2.entity.TargetDetailEntity;
import com.cool.modules.x2.service.TargetDetailService;
import com.cool.modules.xhs.dto.SubAccount;
import com.cool.modules.xhs.dto.SubAccountResp;
import com.cool.modules.xhs.entity.UserEntity;
import com.cool.modules.xhs.mapper.UserMapper;
import com.cool.modules.xhs.service.UserService;
import com.mybatisflex.core.query.QueryWrapper;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class UserServiceImpl extends BaseServiceImpl<UserMapper, UserEntity> implements UserService {

    private final TokenService tokenService;
    private final TargetDetailService targetDetailService;

    private static final LocalDate SELF_ACTIVE_START_DATE = LocalDate.of(2026, 1, 1);


    /**
     * ★ 这里必须注入两个 Service
     */
    public UserServiceImpl(TokenService tokenService, TargetDetailService targetDetailService) {
        this.tokenService = tokenService;
        this.targetDetailService = targetDetailService;
    }

    /**
     * 同步小红书子账户信息（OpenAPI）
     */
    @Override
    public int syncSubAccounts() {

        TokenEntity token = tokenService.list()
                .stream()
                .filter(t -> "xhs-token".equals(t.getTokenType()))
                .findFirst()
                .orElseThrow(() -> new RuntimeException("未找到小红书 OAuth Token，请先授权！"));

        String accessToken = token.getAccessToken();
        String userId = XhsEnum.MAIN_USER_ID;

        int page = 1;
        int pageSize = XhsEnum.PAGE_SIZE;

        // ★ 使用 Map 自动完成去重
        Map<String, SubAccount> map = new LinkedHashMap<>();

        while (true) {

            SubAccountResp resp = XhsApiUtil.getSubAccounts(accessToken, userId, page, pageSize);

            if (resp == null || resp.getData() == null || resp.getData().getSubAccounts() == null) {
                break;
            }

            List<SubAccount> list = resp.getData().getSubAccounts();

            for (SubAccount sa : list) {

                // ★ 过滤 VirtualSellerId 为空的记录
                if (sa.getVirtualSellerId() == null || sa.getVirtualSellerId().trim().isEmpty()) {
                    continue;
                }

                // ★ Map 自动去重：后出现的会覆盖之前的
                map.put(sa.getVirtualSellerId(), sa);
            }

            if (list.size() < pageSize) {
                break;
            }

            page++;

            try {
                Thread.sleep(XhsEnum.REQUEST_DELAY);
            } catch (InterruptedException ignored) {}
        }

        // ★ 转化为最终唯一、非空的列表
        List<SubAccount> allList = new ArrayList<>(map.values());

        int count = 0;

        for (SubAccount sa : allList) {

            UserEntity exist = getOne(
                    QueryWrapper.create()
                            .eq(UserEntity::getVirtualSellerId, sa.getVirtualSellerId())
            );

            UserEntity u = new UserEntity();
            u.setVirtualSellerId(sa.getVirtualSellerId());
            u.setVirtualSellerName(sa.getVirtualSellerName());
            u.setVirtualSellerStatus(sa.getVirtualSellerStatus());
            u.setBrandUserId(sa.getBrandUserId());
            u.setBrandUserName(sa.getBrandUserName());
            u.setBrandType(sa.getBrandType());
            u.setBrandStatus(sa.getBrandStatus());
            u.setCompanyName(sa.getCompanyName());
            u.setAdvertiserId(sa.getAdvertiserId());
            u.setCreateTimeMs(sa.getCreateTimeMs());

            if (exist == null) {
                add(u);
            } else {
                u.setId(exist.getId());
                update(u);
            }

            // ★ 同步双月消耗
            calcBiMonthConsumeBySellerId(u.getVirtualSellerId());

            count++;
        }

        return count;
    }


    /**
     * 计算单个子账户的双月消耗
     */
    @Override
    public void calcBiMonthConsumeBySellerId(String virtualSellerId) {

        List<TargetDetailEntity> details = targetDetailService.list(
                QueryWrapper.create()
                        .eq(TargetDetailEntity::getVirtualSellerId, virtualSellerId)
                        .ge(TargetDetailEntity::getDateKey, SELF_ACTIVE_START_DATE)
        );


        Map<String, BigDecimal> sumByBiMonth = new LinkedHashMap<>();

        for (TargetDetailEntity d : details) {
            String biMonth = getBiMonth(d.getDateKey());
            BigDecimal amount = d.getJjCashAmount() == null ?
                    BigDecimal.ZERO : d.getJjCashAmount();
            sumByBiMonth.merge(biMonth, amount, BigDecimal::add);
        }

        // ★ 从 Map 中只留下金额 > 0 的双月
        List<String> consumedMonths = new ArrayList<>();
        for (Map.Entry<String, BigDecimal> entry : sumByBiMonth.entrySet()) {
            if (entry.getValue().compareTo(BigDecimal.ZERO) > 0) {
                consumedMonths.add(entry.getKey());
            }
        }

        // ★ 如果全部是 0 → 写 null
        if (consumedMonths.isEmpty()) {
            UserEntity user = getOne(
                    QueryWrapper.create().eq(UserEntity::getVirtualSellerId, virtualSellerId)
            );
            if (user != null) {
                user.setBiMonthConsumeStatus(null);
                update(user);
            }
            return;
        }

        // ★ 有消耗 → 保存 JSON 的数组，而不是 key-value
        String json = JSONObject.toJSONString(consumedMonths);

        UserEntity user = getOne(
                QueryWrapper.create().eq(UserEntity::getVirtualSellerId, virtualSellerId)
        );

        if (user != null) {
            user.setBiMonthConsumeStatus(json);
            update(user);
        }
    }


    /**
     * 双月区间计算方法：例如 1→1-2，2→1-2，3→3-4...
     */
    private String getBiMonth(LocalDate date) {
        int month = date.getMonthValue();
        int start = (month % 2 == 0) ? month - 1 : month;
        int end = start + 1;
        return start + "-" + end;
    }
}
