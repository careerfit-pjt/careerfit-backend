package com.careerfit.global.code;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.Collection;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

/**
 * resources/codes/*.json 코드표를 서버가 뜰 때 한 번 읽어 둔다 (2-07).
 * 가입 폼 값 검사와 GET /codes 가 같이 쓴다. 파일이 없거나 코드가 겹치면 서버가 뜨지 않는다.
 */
@Component
public class CodeTable {

    private static final TypeReference<List<CodeItem>> ITEM_LIST = new TypeReference<>() {
    };

    private final Map<CodeType, List<CodeItem>> items = new EnumMap<>(CodeType.class);
    private final Map<CodeType, Map<String, String>> names = new EnumMap<>(CodeType.class);

    public CodeTable(JsonMapper jsonMapper) {
        for (CodeType type : CodeType.values()) {
            List<CodeItem> loaded = List.copyOf(read(jsonMapper, type));
            Map<String, String> loadedNames = new HashMap<>();
            for (CodeItem item : loaded) {
                if (item.code() == null || item.name() == null
                        || loadedNames.putIfAbsent(item.code(), item.name()) != null) {
                    throw new IllegalStateException(type.fileName() + " 에 비었거나 겹치는 코드가 있어요: " + item);
                }
            }
            if (loaded.isEmpty()) {
                throw new IllegalStateException(type.fileName() + " 이 비어 있어요.");
            }
            items.put(type, loaded);
            names.put(type, Map.copyOf(loadedNames));
        }
    }

    /** 파일 순서 그대로 */
    public List<CodeItem> list(CodeType type) {
        return items.get(type);
    }

    public boolean contains(CodeType type, String code) {
        return names.get(type).containsKey(code);
    }

    /** 코드표에 없는 값만 (보낸 순서대로, 중복 없이) */
    public List<String> unknownCodes(CodeType type, Collection<String> values) {
        Set<String> unknown = new LinkedHashSet<>();
        for (String value : values) {
            if (!contains(type, value)) {
                unknown.add(value);
            }
        }
        return List.copyOf(unknown);
    }

    /** 코드 → 이름 (보낸 순서대로). 코드표에서 없어진 코드는 뺀다 */
    public List<String> names(CodeType type, Collection<String> values) {
        return values.stream().map(names.get(type)::get).filter(Objects::nonNull).toList();
    }

    /** 구 · 군 코드 → 그 시 · 도 코드 (중복 없이). 시 · 도 코드이거나 코드표에 없으면 뺀다 */
    public List<String> parentCodes(CodeType type, Collection<String> values) {
        return items.get(type).stream()
                .filter(item -> item.parentCode() != null && values.contains(item.code()))
                .map(CodeItem::parentCode)
                .distinct()
                .toList();
    }

    private static List<CodeItem> read(JsonMapper jsonMapper, CodeType type) {
        try (InputStream in = new ClassPathResource(type.fileName()).getInputStream()) {
            return jsonMapper.readValue(in, ITEM_LIST);
        } catch (IOException e) {
            throw new UncheckedIOException(type.fileName() + " 을 읽지 못했어요.", e);
        }
    }
}
