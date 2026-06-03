package com.cool.modules.policy.entity.util;

import lombok.Data;

import java.time.LocalDate;


@Data
public class AdvancePayment {

    private LocalDate startDate;

    private LocalDate endDate;

    private String advancePayment;

}
