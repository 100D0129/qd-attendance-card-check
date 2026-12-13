package com.qidian.attendance.util;

public final class AuthorizationNormalizer {

    private static final String SCHEME = "Bearer";

    private AuthorizationNormalizer() {
    }

    /** 前端粘贴的 token 可带 Bearer 前缀也可不带，统一补全为 "Bearer <token>"。 */
    public static String normalize(String raw) {
        String value = raw == null ? "" : raw.trim();
        if (value.isEmpty()) {
            throw new IllegalArgumentException("请先在页面填写 Authorization");
        }
        if (value.equalsIgnoreCase(SCHEME)) {
            throw new IllegalArgumentException("Authorization 中的 Bearer token 不能为空");
        }
        if (value.regionMatches(true, 0, SCHEME + " ", 0, SCHEME.length() + 1)) {
            String token = value.substring(SCHEME.length()).trim();
            if (token.isEmpty()) {
                throw new IllegalArgumentException("Authorization 中的 Bearer token 不能为空");
            }
            return SCHEME + " " + token;
        }
        return SCHEME + " " + value;
    }
}
