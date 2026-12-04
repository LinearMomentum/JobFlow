package com.jobflow.questionbank.application;

import java.io.IOException;
import java.io.StringReader;
import java.net.URI;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import com.jobflow.common.error.BusinessException;
import com.jobflow.common.error.ErrorCode;
import com.jobflow.questionbank.api.dto.ImportErrorResponse;
import com.jobflow.questionbank.api.dto.ImportResultResponse;
import com.jobflow.questionbank.domain.ExamCode;
import com.jobflow.questionbank.domain.Question;
import com.jobflow.questionbank.domain.QuestionImageUrls;
import com.jobflow.questionbank.domain.QuestionPassage;
import com.jobflow.questionbank.infrastructure.QuestionJpaRepository;
import com.jobflow.questionbank.infrastructure.QuestionPassageJpaRepository;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVRecord;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

/**
 * M7 CSV 导入：逐行校验、题组材料校验、按 exam + external_id 判重、统计成功/跳过/失败。
 */
@Service
public class QuestionImportService {

    private static final long MAX_FILE_BYTES = 10L * 1024 * 1024;
    private static final List<String> REQUIRED_COLUMNS = List.of(
            "exam", "question_text", "option_a", "option_b", "option_c", "option_d", "answer");
    private static final int MAX_SECTION_LENGTH = 100;
    private static final int MAX_YEAR_LENGTH = 32;
    private static final int MAX_QUESTION_NO_LENGTH = 32;
    private static final int MAX_CATEGORY_LENGTH = 100;
    private static final int MAX_PASSAGE_KEY_LENGTH = 100;
    private static final int MAX_SOURCE_URL_LENGTH = 500;
    private static final int MAX_EXTERNAL_ID_LENGTH = 100;
    private static final int MAX_IMAGE_COUNT = 20;
    private static final int MAX_IMAGE_URL_LENGTH = 1000;
    private static final int MAX_IMAGE_JSON_LENGTH = 20_000;

    private final QuestionJpaRepository questionRepository;
    private final QuestionPassageJpaRepository passageRepository;

    public QuestionImportService(QuestionJpaRepository questionRepository,
            QuestionPassageJpaRepository passageRepository) {
        this.questionRepository = questionRepository;
        this.passageRepository = passageRepository;
    }

    @Transactional
    public ImportResultResponse importCsv(MultipartFile file) {
        validateFile(file);
        ParseOutcome parsed = parse(file);
        Map<PassageGroupKey, QuestionPassage> passages = resolvePassages(parsed.passageMaterials());

        Set<String> knownExternalIds = new HashSet<>();
        Map<String, Question> existingByExternalId = new HashMap<>();
        if (!parsed.rows().isEmpty()) {
            List<String> examCodes = parsed.rows().stream()
                    .map(ParsedRow::examCode)
                    .distinct()
                    .toList();
            for (Question question : questionRepository
                    .findByExamCodeInAndExternalIdIsNotNull(examCodes)) {
                String key = externalKey(question.getExamCode(), question.getExternalId());
                existingByExternalId.put(key, question);
                knownExternalIds.add(key);
            }
        }

        List<Question> toSave = new ArrayList<>();
        List<Question> existingUpdates = new ArrayList<>();
        int skipped = 0;
        for (ParsedRow row : parsed.rows()) {
            QuestionPassage passage = row.passageKey() == null ? null
                    : passages.get(new PassageGroupKey(row.examCode(), row.passageKey()));
            Long passageId = passage == null ? null : passage.getId();
            String key = row.externalId() == null ? null
                    : externalKey(row.examCode(), row.externalId());
            if (key != null && !knownExternalIds.add(key)) {
                Question existing = existingByExternalId.get(key);
                if (existing != null) {
                    boolean changed = false;
                    if (row.imageUrls() != null
                            && !row.imageUrls().equals(existing.getImageUrls())) {
                        existing.updateImageUrls(row.imageUrls());
                        changed = true;
                    }
                    if (passageId != null && !passageId.equals(existing.getPassageId())) {
                        existing.updatePassageId(passageId);
                        changed = true;
                    }
                    if (changed) {
                        existingUpdates.add(existing);
                    }
                }
                skipped++;
                continue;
            }
            toSave.add(Question.create(row.examCode(), passageId,
                    row.sourceSection(), row.sourceYear(), row.sourceQuestionNo(), row.category(),
                    row.questionText(), row.options(), row.answer(), row.explanation(),
                    row.imageUrls(), row.sourceUrl(), row.externalId()));
        }
        if (!existingUpdates.isEmpty()) {
            questionRepository.saveAll(existingUpdates);
        }
        List<Question> saved = toSave.isEmpty() ? List.of() : questionRepository.saveAll(toSave);
        return new ImportResultResponse(parsed.total(), saved.size(), skipped, parsed.failed(),
                parsed.errors());
    }

    /**
     * 题组材料先落库，保证题目写入时能拿到 passage_id；重复导入时按 CSV 材料覆盖。
     */
    private Map<PassageGroupKey, QuestionPassage> resolvePassages(
            Map<PassageGroupKey, PassageMaterial> materials) {
        if (materials.isEmpty()) {
            return Map.of();
        }
        List<String> examCodes = materials.keySet().stream()
                .map(PassageGroupKey::examCode)
                .distinct()
                .toList();
        List<String> passageKeys = materials.keySet().stream()
                .map(PassageGroupKey::passageKey)
                .distinct()
                .toList();
        Map<PassageGroupKey, QuestionPassage> existing = new HashMap<>();
        // 大文件可能包含大量题组 key，分批查询避免 PostgreSQL 参数上限。
        int queryBatchSize = 1000;
        for (int start = 0; start < passageKeys.size(); start += queryBatchSize) {
            List<String> batch = passageKeys.subList(start,
                    Math.min(start + queryBatchSize, passageKeys.size()));
            for (QuestionPassage passage : passageRepository
                    .findByExamCodeInAndPassageKeyIn(examCodes, batch)) {
                existing.put(new PassageGroupKey(passage.getExamCode(), passage.getPassageKey()),
                        passage);
            }
        }

        List<QuestionPassage> newPassages = new ArrayList<>();
        List<QuestionPassage> updatedPassages = new ArrayList<>();
        Map<PassageGroupKey, QuestionPassage> resolved = new HashMap<>();
        for (Map.Entry<PassageGroupKey, PassageMaterial> entry : materials.entrySet()) {
            PassageGroupKey key = entry.getKey();
            PassageMaterial material = entry.getValue();
            QuestionPassage passage = existing.get(key);
            if (passage == null) {
                passage = QuestionPassage.create(key.examCode(), key.passageKey(),
                        material.text(), material.imageUrls());
                newPassages.add(passage);
            }
            else if (passage.updateMaterial(material.text(), material.imageUrls())) {
                updatedPassages.add(passage);
            }
            resolved.put(key, passage);
        }
        if (!newPassages.isEmpty()) {
            for (QuestionPassage passage : passageRepository.saveAll(newPassages)) {
                resolved.put(new PassageGroupKey(passage.getExamCode(), passage.getPassageKey()),
                        passage);
            }
        }
        if (!updatedPassages.isEmpty()) {
            passageRepository.saveAll(updatedPassages);
        }
        return resolved;
    }

    private void validateFile(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new BusinessException(ErrorCode.IMPORT_FILE_INVALID, "CSV 文件不能为空");
        }
        if (file.getSize() > MAX_FILE_BYTES) {
            throw new BusinessException(ErrorCode.FILE_TOO_LARGE);
        }
        String name = file.getOriginalFilename();
        if (name == null || !name.toLowerCase(Locale.ROOT).endsWith(".csv")) {
            throw new BusinessException(ErrorCode.UNSUPPORTED_FILE_TYPE);
        }
    }

    private ParseOutcome parse(MultipartFile file) {
        String text = decodeUtf8(file);
        if (text.startsWith("﻿")) {
            text = text.substring(1);
        }
        CSVFormat format = CSVFormat.DEFAULT.builder()
                .setIgnoreSurroundingSpaces(true)
                .setIgnoreEmptyLines(true)
                .build();
        try (CSVParser parser = CSVParser.parse(new StringReader(text), format)) {
            Iterator<CSVRecord> records = parser.iterator();
            if (!records.hasNext()) {
                throw new BusinessException(ErrorCode.IMPORT_FILE_INVALID, "CSV 文件为空");
            }
            Map<String, Integer> columns = readHeader(records.next());
            List<ParsedRow> rows = new ArrayList<>();
            List<ImportErrorResponse> errors = new ArrayList<>();
            int total = 0;
            int failed = 0;
            while (records.hasNext()) {
                CSVRecord record = records.next();
                total++;
                int rowNumber = (int) record.getRecordNumber();
                List<ImportErrorResponse> rowErrors = new ArrayList<>();
                ParsedRow row = parseRow(record, columns, rowNumber, rowErrors);
                if (!rowErrors.isEmpty()) {
                    failed++;
                    errors.addAll(rowErrors);
                    continue;
                }
                rows.add(row);
            }
            PassageValidation passageValidation = validatePassages(rows);
            errors.addAll(passageValidation.errors());
            return new ParseOutcome(total, failed + passageValidation.failedRows(),
                    passageValidation.rows(), errors, passageValidation.materials());
        }
        catch (BusinessException ex) {
            throw ex;
        }
        catch (IOException | IllegalArgumentException ex) {
            throw new BusinessException(ErrorCode.IMPORT_FILE_INVALID, "CSV 文件格式不正确");
        }
    }

    private Map<String, Integer> readHeader(CSVRecord header) {
        Map<String, Integer> columns = new HashMap<>();
        for (int index = 0; index < header.size(); index++) {
            String name = header.get(index);
            if (name == null || name.isBlank()) {
                continue;
            }
            String normalized = name.trim();
            if (columns.putIfAbsent(normalized, index) != null) {
                throw new BusinessException(ErrorCode.IMPORT_FILE_INVALID,
                        "CSV 表头存在重复列：" + normalized);
            }
        }
        for (String required : REQUIRED_COLUMNS) {
            if (!columns.containsKey(required)) {
                throw new BusinessException(ErrorCode.IMPORT_FILE_INVALID,
                        "CSV 缺少必填列：" + required);
            }
        }
        return columns;
    }

    private ParsedRow parseRow(CSVRecord record, Map<String, Integer> columns, int rowNumber,
            List<ImportErrorResponse> errors) {
        String examRaw = value(record, columns, "exam");
        String examCode = ExamCode.fromCsvValue(examRaw).orElse(null);
        if (examRaw == null || examRaw.isBlank()) {
            errors.add(error(rowNumber, "exam", "exam 不能为空"));
        }
        else if (examCode == null) {
            errors.add(error(rowNumber, "exam",
                    "exam 必须为 応用情報技術者 / 基本情報技術者 / TOEIC / SPI / JLPT N1"));
        }

        String questionText = required(record, columns, "question_text", rowNumber, errors);
        List<String> options = new ArrayList<>();
        boolean optionGap = false;
        for (int index = 0; index < 10; index++) {
            String name = "option_" + (char) ('a' + index);
            String value;
            if (index < 4) {
                value = required(record, columns, name, rowNumber, errors);
            }
            else {
                value = optional(record, columns, name, Integer.MAX_VALUE, name, rowNumber,
                        errors);
                if (value == null) {
                    optionGap = true;
                }
                else if (optionGap) {
                    errors.add(error(rowNumber, name, "选项必须从 A 开始连续填写"));
                    value = null;
                }
            }
            if (value != null && !value.isBlank()) {
                options.add(value);
            }
        }

        String answerRaw = value(record, columns, "answer");
        String answer = answerRaw == null ? null : answerRaw.trim().toUpperCase(Locale.ROOT);
        if (answer == null || answer.isBlank()) {
            errors.add(error(rowNumber, "answer", "answer 不能为空"));
            answer = null;
        }
        else if (!answer.matches("[A-J]")) {
            errors.add(error(rowNumber, "answer", "answer 必须为 A〜J"));
            answer = null;
        }
        else if (answer.charAt(0) - 'A' >= options.size()) {
            errors.add(error(rowNumber, "answer", "answer 超出了已填写的选项范围"));
            answer = null;
        }

        String sourceSection = optional(record, columns, "section", MAX_SECTION_LENGTH,
                "section", rowNumber, errors);
        String sourceYear = optional(record, columns, "year", MAX_YEAR_LENGTH, "year", rowNumber,
                errors);
        String sourceQuestionNo = optional(record, columns, "question_no",
                MAX_QUESTION_NO_LENGTH, "question_no", rowNumber, errors);
        String category = optional(record, columns, "category", MAX_CATEGORY_LENGTH, "category",
                rowNumber, errors);
        String explanation = optional(record, columns, "explanation", Integer.MAX_VALUE,
                "explanation", rowNumber, errors);
        String imageUrls = parseImageUrls(record, columns, "image_urls", "image_urls", rowNumber,
                errors);
        String sourceUrl = optional(record, columns, "source_url", MAX_SOURCE_URL_LENGTH,
                "source_url", rowNumber, errors);
        String externalId = optional(record, columns, "external_id", MAX_EXTERNAL_ID_LENGTH,
                "external_id", rowNumber, errors);
        String passageKey = optional(record, columns, "passage_key", MAX_PASSAGE_KEY_LENGTH,
                "passage_key", rowNumber, errors);
        String passageText = optional(record, columns, "passage_text", Integer.MAX_VALUE,
                "passage_text", rowNumber, errors);
        String passageImageUrls = parseImageUrls(record, columns, "passage_image_urls",
                "passage_image_urls", rowNumber, errors);
        if (passageKey == null && (passageText != null || passageImageUrls != null)) {
            errors.add(error(rowNumber, "passage_key",
                    "passage_text / passage_image_urls 必须配合 passage_key 使用"));
        }

        return new ParsedRow(rowNumber, examCode, sourceSection, sourceYear, sourceQuestionNo,
                category, questionText, options, answer, explanation, imageUrls, sourceUrl,
                externalId, passageKey, passageText, passageImageUrls);
    }

    /**
     * 同一 exam + passage_key 的合法行必须共享完全一致的材料；缺失或不一致时整组失败。
     */
    private PassageValidation validatePassages(List<ParsedRow> rows) {
        Map<PassageGroupKey, List<ParsedRow>> groups = new LinkedHashMap<>();
        for (ParsedRow row : rows) {
            if (row.passageKey() != null) {
                groups.computeIfAbsent(new PassageGroupKey(row.examCode(), row.passageKey()),
                        key -> new ArrayList<>()).add(row);
            }
        }

        Set<PassageGroupKey> failedGroups = new HashSet<>();
        Map<PassageGroupKey, PassageMaterial> materials = new LinkedHashMap<>();
        List<ImportErrorResponse> errors = new ArrayList<>();
        int failedRows = 0;
        for (Map.Entry<PassageGroupKey, List<ParsedRow>> entry : groups.entrySet()) {
            PassageGroupKey key = entry.getKey();
            List<ParsedRow> groupRows = entry.getValue();
            String passageText = null;
            String passageImageUrls = null;
            boolean inconsistent = false;
            for (ParsedRow row : groupRows) {
                if (row.passageText() != null) {
                    if (passageText == null) {
                        passageText = row.passageText();
                    }
                    else if (!passageText.equals(row.passageText())) {
                        inconsistent = true;
                    }
                }
                if (row.passageImageUrls() != null) {
                    if (passageImageUrls == null) {
                        passageImageUrls = row.passageImageUrls();
                    }
                    else if (!passageImageUrls.equals(row.passageImageUrls())) {
                        inconsistent = true;
                    }
                }
            }
            if (passageText == null && passageImageUrls == null) {
                inconsistent = true;
            }
            if (inconsistent) {
                failedGroups.add(key);
                failedRows += groupRows.size();
                String rowNumbers = groupRows.stream()
                        .map(row -> String.valueOf(row.rowNumber()))
                        .collect(Collectors.joining(", "));
                errors.add(error(groupRows.get(0).rowNumber(), "passage_key",
                        "同一 passage_key 的材料缺失或不一致：" + key.passageKey()
                                + "（行 " + rowNumbers + "）"));
            }
            else {
                materials.put(key, new PassageMaterial(passageText, passageImageUrls));
            }
        }

        List<ParsedRow> kept = rows.stream()
                .filter(row -> row.passageKey() == null
                        || !failedGroups.contains(new PassageGroupKey(row.examCode(),
                                row.passageKey())))
                .toList();
        return new PassageValidation(kept, failedRows, errors, materials);
    }

    private String parseImageUrls(CSVRecord record, Map<String, Integer> columns, String column,
            String field, int rowNumber, List<ImportErrorResponse> errors) {
        String raw = value(record, columns, column);
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String trimmed = raw.trim();
        if (trimmed.length() > MAX_IMAGE_JSON_LENGTH) {
            errors.add(error(rowNumber, field, field + " 内容过长"));
            return null;
        }
        List<String> urls;
        try {
            urls = QuestionImageUrls.parseStrict(trimmed);
        }
        catch (IllegalArgumentException ex) {
            errors.add(error(rowNumber, field,
                    field + " 必须为 JSON 字符串数组，例如 [\"https://...\"]"));
            return null;
        }
        if (urls.size() > MAX_IMAGE_COUNT) {
            errors.add(error(rowNumber, field,
                    field + " 最多包含 " + MAX_IMAGE_COUNT + " 个地址"));
            return null;
        }
        for (String url : urls) {
            if (url.length() > MAX_IMAGE_URL_LENGTH) {
                errors.add(error(rowNumber, field,
                        "单个图片 URL 长度不能超过 " + MAX_IMAGE_URL_LENGTH + " 个字符"));
                return null;
            }
            if (!isHttpUrl(url)) {
                errors.add(error(rowNumber, field,
                        "图片 URL 必须以 http:// 或 https:// 开头"));
                return null;
            }
        }
        return QuestionImageUrls.toJson(urls);
    }

    private boolean isHttpUrl(String value) {
        try {
            URI uri = URI.create(value);
            String scheme = uri.getScheme();
            return ("http".equalsIgnoreCase(scheme) || "https".equalsIgnoreCase(scheme))
                    && uri.getHost() != null && !uri.getHost().isBlank();
        }
        catch (IllegalArgumentException ex) {
            return false;
        }
    }

    private String required(CSVRecord record, Map<String, Integer> columns, String name,
            int rowNumber, List<ImportErrorResponse> errors) {
        String value = value(record, columns, name);
        if (value == null || value.isBlank()) {
            errors.add(error(rowNumber, name, name + " 不能为空"));
            return null;
        }
        return value.trim();
    }

    private String optional(CSVRecord record, Map<String, Integer> columns, String name,
            int maxLength, String field, int rowNumber, List<ImportErrorResponse> errors) {
        String value = value(record, columns, name);
        if (value == null || value.isBlank()) {
            return null;
        }
        String trimmed = value.trim();
        if (trimmed.length() > maxLength) {
            errors.add(error(rowNumber, field, field + " 长度不能超过 " + maxLength + " 个字符"));
            return null;
        }
        return trimmed;
    }

    private String value(CSVRecord record, Map<String, Integer> columns, String name) {
        Integer index = columns.get(name);
        if (index == null || index >= record.size() || !record.isSet(index)) {
            return null;
        }
        return record.get(index);
    }

    private ImportErrorResponse error(int rowNumber, String field, String message) {
        return new ImportErrorResponse(rowNumber, field, message);
    }

    private String externalKey(String examCode, String externalId) {
        return examCode + "\u0000" + externalId;
    }

    private String decodeUtf8(MultipartFile file) {
        try {
            byte[] bytes = file.getBytes();
            String text = StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(bytes))
                    .toString();
            return text;
        }
        catch (CharacterCodingException ex) {
            throw new BusinessException(ErrorCode.IMPORT_FILE_INVALID,
                    "CSV 文件必须为 UTF-8 编码");
        }
        catch (IOException ex) {
            throw new BusinessException(ErrorCode.IMPORT_FILE_INVALID, "无法读取 CSV 文件");
        }
    }

    private record ParsedRow(int rowNumber, String examCode, String sourceSection,
            String sourceYear, String sourceQuestionNo, String category, String questionText,
            List<String> options, String answer, String explanation, String imageUrls,
            String sourceUrl, String externalId, String passageKey, String passageText,
            String passageImageUrls) {
    }

    private record PassageGroupKey(String examCode, String passageKey) {
    }

    private record PassageMaterial(String text, String imageUrls) {
    }

    private record PassageValidation(List<ParsedRow> rows, int failedRows,
            List<ImportErrorResponse> errors, Map<PassageGroupKey, PassageMaterial> materials) {
    }

    private record ParseOutcome(int total, int failed, List<ParsedRow> rows,
            List<ImportErrorResponse> errors,
            Map<PassageGroupKey, PassageMaterial> passageMaterials) {
    }
}
