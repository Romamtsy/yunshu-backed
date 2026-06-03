package com.cool.modules.policy.entity.util;

import com.cool.core.base.BaseEntity;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDate;


@Data
public class Rebate{

    private LocalDate startDate;

    private LocalDate endDate;

    private Double rebateNum;

}
