package com.jessy.booking_project.room;

import jakarta.persistence.criteria.Predicate;
import org.springframework.data.jpa.domain.Specification;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** 場地列表的動態查詢條件。參數為 null 就略過，有值就加一條 AND。 */
public final class RoomSpecifications {

    private static final char LIKE_ESCAPE = '\\';

    private RoomSpecifications() {
    }

    /**
     * @param keyword     title 模糊比對（不分大小寫）；null 略過
     * @param minCapacity 容納人數下限（capacity &gt;= 值）；null 略過
     * @param facility    單一設備名稱，須完整等於 facilities 逗號字串中的某一項；null 略過
     */
    public static Specification<Room> filter(String keyword, Integer minCapacity, String facility) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();

            if (keyword != null) {
                predicates.add(cb.like(cb.lower(root.get("title")),
                        "%" + escapeLike(keyword.toLowerCase(Locale.ROOT)) + "%", LIKE_ESCAPE));
            }
            if (minCapacity != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("capacity"), minCapacity));
            }
            if (facility != null) {
                // 前後補逗號再比對 ",x,"：「柔光箱」不會誤中「大型柔光箱」
                var wrapped = cb.concat(cb.concat(",", cb.lower(root.get("facilities"))), ",");
                predicates.add(cb.like(wrapped,
                        "%," + escapeLike(facility.toLowerCase(Locale.ROOT)) + ",%", LIKE_ESCAPE));
            }

            return cb.and(predicates.toArray(new Predicate[0]));
        };
    }

    /** 使用者輸入的 % _ \ 當一般字元，不讓它們變成萬用字元。 */
    private static String escapeLike(String value) {
        return value.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }
}
