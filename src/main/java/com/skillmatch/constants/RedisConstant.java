package com.skillmatch.constants;

public interface RedisConstant {
    //登录token
    String LOGIN_TOKEN_KEY = "user:token:";
    //用户地理位置
    String USER_LOCATION_KEY = "user:location:";
    //搜索建议缓存（SQL LIKE 前缀匹配结果，TTL 60s）
    String SUGGEST_CACHE_KEY = "suggest:";

}
