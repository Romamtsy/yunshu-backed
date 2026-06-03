package com.cool.modules.xhs.entity.util;

import lombok.Data;

import java.time.LocalDate;


@Data
public class XhsAdvancePayment {

    private LocalDate startDate;

    private LocalDate endDate;

    private String advancePayment;

}
