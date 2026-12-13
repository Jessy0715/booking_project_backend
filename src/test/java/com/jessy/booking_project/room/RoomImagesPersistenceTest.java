package com.jessy.booking_project.room;

import jakarta.persistence.EntityManager;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** 用真的 PostgreSQL 驗證照片表的對應：順序保存、批次刪除不被外鍵擋住。 */
@DataJpaTest(properties = "spring.jpa.properties.hibernate.generate_statistics=true")
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class RoomImagesPersistenceTest {

    @Autowired
    private RoomRepository roomRepository;
    @Autowired
    private EntityManager entityManager;

    private Long saveRoomWithImages(String... urls) {
        Room room = roomRepository.save(Room.builder()
                .roomImg("cover").title("ImagesTest").description("")
                .priceMorning(0).priceAfternoon(0).priceNight(0)
                .extraImages(new ArrayList<>(List.of(urls)))
                .build());
        entityManager.flush();
        entityManager.clear();
        return room.getId();
    }

    @Test
    @DisplayName("其他照片依儲存時的順序讀回")
    void extraImages_keepOrder() {
        Long id = saveRoomWithImages("c", "a", "b");

        assertThat(roomRepository.findById(id).orElseThrow().getExtraImages())
                .containsExactly("c", "a", "b");
    }

    @Test
    @DisplayName("讀多間場地的照片只多一次查詢（沒有 N+1）")
    void extraImages_areBatchLoaded() {
        List<Long> ids = List.of(saveRoomWithImages("a"), saveRoomWithImages("b"), saveRoomWithImages("c"));
        Statistics statistics = entityManager.getEntityManagerFactory()
                .unwrap(SessionFactory.class).getStatistics();
        statistics.clear();

        roomRepository.findAllById(ids).forEach(room -> assertThat(room.getExtraImages()).hasSize(1));

        // 1 次查場地 + 1 次把三間的照片一起撈回
        assertThat(statistics.getPrepareStatementCount()).isEqualTo(2);
    }

    @Test
    @DisplayName("批次刪除有照片的場地，照片列一起清掉")
    void deleteAllInBatch_removesImageRows() {
        Long id = saveRoomWithImages("a", "b");

        roomRepository.deleteAllInBatch(List.of(roomRepository.findById(id).orElseThrow()));
        entityManager.flush();

        Number rows = (Number) entityManager
                .createNativeQuery("SELECT COUNT(*) FROM room_images WHERE room_id = :id")
                .setParameter("id", id)
                .getSingleResult();
        assertThat(rows.intValue()).isZero();
    }
}
