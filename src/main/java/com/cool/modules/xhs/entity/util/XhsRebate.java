package com.cool.modules.xhs.entity.util;

import lombok.Data;

import java.time.LocalDate;


@Data
public class XhsRebate {

    private LocalDate startDate;

    private LocalDate endDate;

    private String publicOrPrivate;

    private Double rebateNum;

}
