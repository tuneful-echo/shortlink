package com.example.shortlink.dto;

/**
 * 访问统计：PV 用精确计数，UV 用 HyperLogLog 估算（误差约 1%）。
 */
public class StatsResponse {

    private String code;
    private long pv;
    private long uv;

    public StatsResponse() {
    }

    public StatsResponse(String code, long pv, long uv) {
        this.code = code;
        this.pv = pv;
        this.uv = uv;
    }

    public String getCode() {
        return code;
    }

    public void setCode(String code) {
        this.code = code;
    }

    public long getPv() {
        return pv;
    }

    public void setPv(long pv) {
        this.pv = pv;
    }

    public long getUv() {
        return uv;
    }

    public void setUv(long uv) {
        this.uv = uv;
    }
}
