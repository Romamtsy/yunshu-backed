package com.cool.modules.xhs.service.impl;

import com.cool.core.base.BaseServiceImpl;
import com.cool.modules.xhs.entity.BimonthlyGoalEntity;
import com.cool.modules.xhs.mapper.BimonthlyGoalMapper;
import com.cool.modules.xhs.service.BimonthlyGoalService;
import com.mybatisflex.core.query.QueryWrapper;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;

/**
 * 小红书-双月目标配置
 */
@Service
public class BimonthlyGoalServiceImpl extends BaseServiceImpl<BimonthlyGoalMapper, BimonthlyGoalEntity> implements BimonthlyGoalService {



    @Override
    public BigDecimal getTargetByPeriod(String bimonthPeriod) {

        BimonthlyGoalEntity goal = this.getOne(
                QueryWrapper.create()
                        .eq("bimonth_period", bimonthPeriod)
        );

        if (goal == null || goal.getTarget_amount() == null) {
            return BigDecimal.ZERO;
        }

        return new BigDecimal(goal.getTarget_amount());
    }

    @Override
    public void saveOrUpdateTarget(String bimonthPeriod, BigDecimal target) {

        BimonthlyGoalEntity exist = this.getOne(
                QueryWrapper.create()
                        .eq("bimonth_period", bimonthPeriod)
        );

        if (exist == null) {
            BimonthlyGoalEntity entity = new BimonthlyGoalEntity();
            entity.setBimonth_period(bimonthPeriod);
            entity.setTarget_amount(target.toPlainString());
            this.save(entity);
        } else {
            exist.setTarget_amount(target.toPlainString());
            this.updateById(exist);
        }
    }

}