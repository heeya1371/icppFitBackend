package com.icppfit.backend.program;

import java.util.*;

/** 쉼표로 저장된 태그를 다루는 공통 규칙. */
public final class Tags {

    private Tags() {}

    public static List<String> split(String tags) {
        return tags == null ? List.of()
                : Arrays.stream(tags.split(",")).map(String::trim).filter(t -> !t.isEmpty()).toList();
    }

    /** 비교용 값. 대소문자, 띄어쓰기, 앞의 #은 구분하지 않는다. */
    public static String key(String tag) {
        return tag.replaceAll("[\\s#]", "").toLowerCase(Locale.ROOT);
    }

    /** 비교용 값 -> 처음 나온 표기. */
    public static Map<String, String> vocabulary(Collection<String> tagColumns) {
        Map<String, String> known = new LinkedHashMap<>();
        tagColumns.stream().flatMap(c -> split(c).stream()).filter(t -> !key(t).isEmpty())
                .forEach(t -> known.putIfAbsent(key(t), t));
        return known;
    }
}
