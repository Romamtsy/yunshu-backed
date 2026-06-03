package com.cool.modules.xhs.dto;

public class SubAccountResp {

    private Boolean success;
    private Integer code;
    private String msg;
    private SubAccountData data;

    public Boolean getSuccess() {
        return success;
    }

    public void setSuccess(Boolean success) {
        this.success = success;
    }

    public Integer getCode() {
        return code;
    }

    public void setCode(Integer code) {
        this.code = code;
    }

    public String getMsg() {
        return msg;
    }

    public void setMsg(String msg) {
        this.msg = msg;
    }

    public SubAccountData getData() {
        return data;
    }

    public void setData(SubAccountData data) {
        this.data = data;
    }
}
