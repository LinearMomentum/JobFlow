package com.jobflow.questionbank.domain;

import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * 题库资格编码：ap=応用情報技術者，fe=基本情報技術者，toeic=TOEIC，spi=SPI，jlpt_n1=JLPT N1。
 */
public final class ExamCode {

    public static final String AP = "ap";
    public static final String FE = "fe";
    public static final String TOEIC = "toeic";
    public static final String SPI = "spi";
    public static final String JLPT_N1 = "jlpt_n1";

    public static final List<String> ALL = List.of(AP, FE, TOEIC, SPI, JLPT_N1);

    private ExamCode() {
    }

    public static boolean isValid(String value) {
        return ALL.contains(value);
    }

    /**
     * 兼容 CSV 契约中的日文资格名与编码。
     */
    public static Optional<String> fromCsvValue(String value) {
        if (value == null) {
            return Optional.empty();
        }
        String normalized = value.trim();
        return switch (normalized.toLowerCase(Locale.ROOT)) {
            case "ap", "応用情報技術者" -> Optional.of(AP);
            case "fe", "基本情報技術者" -> Optional.of(FE);
            case "toeic" -> Optional.of(TOEIC);
            case "spi" -> Optional.of(SPI);
            case "jlpt_n1", "jlpt n1", "日本語能力試験n1" -> Optional.of(JLPT_N1);
            default -> Optional.empty();
        };
    }
}
