package com.example.library.service;

import com.example.library.exception.BusinessException;
import java.security.SecureRandom;

public final class LoanPolicy {
    private static final int[] LIMITS = {0, 1, 3, 5, 7, 10};
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final String CHARS = "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz";
    private LoanPolicy() {}

    public static int limit(int score) {
        if (score < 1 || score > 5) throw new BusinessException("信誉分应在 1 至 5 分之间");
        return LIMITS[score];
    }

    public static int renewals(int score) { limit(score); return score == 5 ? 2 : score >= 3 ? 1 : 0; }

    public static void checkRenewal(int score, int used, int days, boolean overdue) {
        limit(score);
        if (used < 0) throw new BusinessException("续借次数无效");
        if (overdue) throw new BusinessException("已逾期，请到柜台还书");
        if (score < 3) throw new BusinessException("信誉分达到 3 分才可续借");
        if (used >= renewals(score)) throw new BusinessException("这本书的续借次数已用完");
        if (days < 1 || days > 7) throw new BusinessException("每次可续借 1 至 7 天");
    }

    public static void checkLoan(int score, int min, long occupied) {
        limit(score);
        if (min < 0 || min > 5 || occupied < 0) throw new BusinessException("借阅条件无效");
        if (min == 0) throw new BusinessException("这本书仅供馆内阅览");
        if (score < min) throw new BusinessException("借阅这本书需要 " + min + " 分信誉");
        if (occupied >= limit(score)) throw new BusinessException("借阅名额已满，待领取图书也占用名额");
    }

    public static String newCode() {
        String code;
        do {
            StringBuilder out = new StringBuilder(10);
            for (int i = 0; i < 10; i++) out.append(CHARS.charAt(RANDOM.nextInt(CHARS.length())));
            code = out.toString();
        } while (!code.matches(".*[0-9].*") || !code.matches(".*[A-Z].*") || !code.matches(".*[a-z].*"));
        return code;
    }
}
