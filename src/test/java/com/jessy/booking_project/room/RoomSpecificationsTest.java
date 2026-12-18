package com.jessy.booking_project.room;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** 用真的 PostgreSQL 驗證篩選條件（與 CI 一致）；@DataJpaTest 每個測試結束自動回滾。 */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class RoomSpecificationsTest {

    private static final String UNIQUE = "SpecTest-";

    @Autowired
    private RoomRepository roomRepository;

    @BeforeEach
    void setUp() {
        save("小棚", 4, "閃燈組,柔光箱");
        save("中棚", 10, "大型柔光箱,背景架");
        save("大棚", 20, null);
    }

    private void save(String title, int capacity, String facilities) {
        roomRepository.save(Room.builder()
                .roomImg("").title(UNIQUE + title).description("")
                .priceMorning(0).priceAfternoon(0).priceNight(0)
                .capacity(capacity).area(0).floor("1F").facilities(facilities)
                .build());
    }

    private List<String> titles(String keyword, Integer minCapacity, String facility) {
        return roomRepository.findAll(RoomSpecifications.filter(keyword, minCapacity, facility))
                .stream().map(Room::getTitle)
                // 開發用資料庫可能已有別的場地，只看本測試建立的
                .filter(t -> t.startsWith(UNIQUE))
                .map(t -> t.substring(UNIQUE.length())).toList();
    }

    @Test
    @DisplayName("全部條件為 null 時回全部場地")
    void filter_withNoCriteria_returnsAll() {
        assertThat(titles(null, null, null)).containsExactlyInAnyOrder("小棚", "中棚", "大棚");
    }

    @Test
    @DisplayName("minCapacity 含邊界：capacity >= 10")
    void filter_minCapacity_includesBoundary() {
        assertThat(titles(null, 10, null)).containsExactlyInAnyOrder("中棚", "大棚");
    }

    @Test
    @DisplayName("facility 須完整比對：柔光箱不會命中大型柔光箱")
    void filter_facility_matchesWholeItemOnly() {
        assertThat(titles(null, null, "柔光箱")).containsExactly("小棚");
    }

    @Test
    @DisplayName("facility 的 % 不是萬用字元")
    void filter_facilityWithPercent_matchesNothing() {
        assertThat(titles(null, null, "%")).isEmpty();
    }

    @Test
    @DisplayName("keyword 的 %、_、'、-- 只當一般文字：不命中任何場地也不報錯")
    void filter_keywordWithSpecialChars_matchesNothing() {
        for (String text : List.of("%", "_", "'", "--", "' OR '1'='1", "\\", "棚%", "_棚")) {
            assertThat(titles(text, null, null)).as(text).isEmpty();
        }
    }

    @Test
    @DisplayName("keyword 含 % 的場地名稱可被字面比對到")
    void filter_keywordLiteralPercent_matchesTitleContainingIt() {
        save("100%_棚'--", 1, null);
        assertThat(titles("100%_", null, null)).containsExactly("100%_棚'--");
        assertThat(titles("'--", null, null)).containsExactly("100%_棚'--");
    }

    @Test
    @DisplayName("facility 的 _、'、-- 只當一般文字")
    void filter_facilityWithSpecialChars_matchesNothing() {
        for (String text : List.of("_", "'", "--", "' OR '1'='1")) {
            assertThat(titles(null, null, text)).as(text).isEmpty();
        }
    }

    @Test
    @DisplayName("keyword、minCapacity、facility 同時帶入為 AND")
    void filter_combined_isAnd() {
        assertThat(titles("棚", 5, "背景架")).containsExactly("中棚");
        assertThat(titles("棚", 11, "背景架")).isEmpty();
    }
}
