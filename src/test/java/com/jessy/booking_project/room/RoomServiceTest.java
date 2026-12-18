package com.jessy.booking_project.room;

import com.jessy.booking_project.common.BusinessException;
import com.jessy.booking_project.common.ErrorCode;
import com.jessy.booking_project.review.ReviewRepository;
import com.jessy.booking_project.review.RoomRatingRow;
import com.jessy.booking_project.room.dto.RoomCreateRequest;
import com.jessy.booking_project.room.dto.RoomResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** RoomService.search 單元測試：Repository mock 掉，只驗分頁換算與參數驗證。 */
@ExtendWith(MockitoExtension.class)
class RoomServiceTest {

    @Mock
    private RoomRepository roomRepository;
    @Mock
    private ReviewRepository reviewRepository;
    @Mock
    private ApplicationEventPublisher events;

    private RoomService service;

    @BeforeEach
    void setUp() {
        service = new RoomService(roomRepository, new RoomMapper(), reviewRepository, events);
    }

    @SuppressWarnings("unchecked")
    private Page<Room> stubEmptyPage() {
        Page<Room> empty = new PageImpl<>(List.of());
        when(roomRepository.findAll(any(Specification.class), any(Pageable.class))).thenReturn(empty);
        return empty;
    }

    @Test
    @DisplayName("search：minCapacity 為 0 時丟 INVALID_MIN_CAPACITY，且不查資料庫")
    @SuppressWarnings("unchecked")
    void search_whenMinCapacityZero_throwsInvalidMinCapacity() {
        assertThatThrownBy(() -> service.search(null, 0, null, 1, 5))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getCode())
                .isEqualTo(ErrorCode.INVALID_MIN_CAPACITY);
        verify(roomRepository, never()).findAll(any(Specification.class), any(Pageable.class));
    }

    @Test
    @DisplayName("search：minCapacity 為負數時丟 INVALID_MIN_CAPACITY")
    void search_whenMinCapacityNegative_throwsInvalidMinCapacity() {
        assertThatThrownBy(() -> service.search(null, -3, null, 1, 5))
                .isInstanceOf(BusinessException.class);
    }

    private void assertRejected(Runnable call, ErrorCode expected) {
        assertThatThrownBy(call::run)
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getCode())
                .isEqualTo(expected);
    }

    @Test
    @DisplayName("search：minCapacity 超過 1000 丟 MIN_CAPACITY_TOO_LARGE，1000 本身可通過")
    void search_whenMinCapacityOverLimit_throws() {
        assertRejected(() -> service.search(null, 1001, null, 1, 5), ErrorCode.MIN_CAPACITY_TOO_LARGE);
        stubEmptyPage();
        assertThat(service.search(null, 1000, null, 1, 5).getContent()).isEmpty();
    }

    @Test
    @DisplayName("search：keyword 超過 50 字丟 KEYWORD_TOO_LONG")
    void search_whenKeywordTooLong_throws() {
        assertRejected(() -> service.search("a".repeat(51), null, null, 1, 5), ErrorCode.KEYWORD_TOO_LONG);
    }

    @Test
    @DisplayName("search：facility 超過 50 字丟 FACILITY_TOO_LONG")
    void search_whenFacilityTooLong_throws() {
        assertRejected(() -> service.search(null, null, "b".repeat(51), 1, 5), ErrorCode.FACILITY_TOO_LONG);
    }

    @Test
    @DisplayName("search：恰好 50 字（前後空白不計）可通過")
    void search_whenKeywordExactlyLimitWithSpaces_passes() {
        stubEmptyPage();
        assertThat(service.search("  " + "a".repeat(50) + "  ", null, null, 1, 5).getContent()).isEmpty();
    }

    @Test
    @DisplayName("search：空白字串視為不篩選，且前後空白被去掉")
    @SuppressWarnings("unchecked")
    void search_whenBlankKeyword_treatedAsNoFilter() {
        stubEmptyPage();
        service.search("   ", null, "  ", 1, 5);
        verify(roomRepository).findAll(any(Specification.class), any(Pageable.class));
    }

    @Test
    @DisplayName("search：不帶任何篩選也能查詢，頁碼 1 換算成 Spring 的 0")
    @SuppressWarnings("unchecked")
    void search_withoutFilters_usesZeroBasedPage() {
        stubEmptyPage();

        Page<RoomResponse> result = service.search(null, null, null, 1, 5);

        ArgumentCaptor<Pageable> captor = ArgumentCaptor.forClass(Pageable.class);
        verify(roomRepository).findAll(any(Specification.class), captor.capture());
        assertThat(captor.getValue().getPageNumber()).isZero();
        assertThat(captor.getValue().getPageSize()).isEqualTo(5);
        assertThat(result.getContent()).isEmpty();
    }

    @Test
    @DisplayName("search：全部篩選條件齊備時正常查詢")
    @SuppressWarnings("unchecked")
    void search_withAllFilters_queriesRepository() {
        stubEmptyPage();

        service.search("A", 6, "柔光箱", 2, 500);

        ArgumentCaptor<Pageable> captor = ArgumentCaptor.forClass(Pageable.class);
        verify(roomRepository).findAll(any(Specification.class), captor.capture());
        assertThat(captor.getValue().getPageNumber()).isEqualTo(1);
        assertThat(captor.getValue().getPageSize()).isEqualTo(100);
    }

    private Room roomWithId(long id) {
        Room room = new Room();
        room.setId(id);
        room.setTitle("棚" + id);
        room.setCreatedAt(java.time.Instant.parse("2026-01-01T00:00:00Z"));
        return room;
    }

    @Test
    @DisplayName("toResponses：有評價的場地帶四捨五入的平均星等與則數，沒評價的是 0")
    void toResponses_attachesRatingSummary() {
        when(reviewRepository.summarizeByRoomIds(List.of(1L, 2L)))
                .thenReturn(List.of(new RoomRatingRow(1L, 4.3333, 3L)));

        List<RoomResponse> result = service.toResponses(List.of(roomWithId(1), roomWithId(2)));

        assertThat(result.get(0).averageRating()).isEqualTo(4.3);
        assertThat(result.get(0).reviewCount()).isEqualTo(3);
        assertThat(result.get(1).averageRating()).isZero();
        assertThat(result.get(1).reviewCount()).isZero();
    }

    private void stubRoomWithImages(String cover, String... extras) {
        Room room = roomWithId(1);
        room.setRoomImg(cover);
        room.getExtraImages().addAll(List.of(extras));
        when(roomRepository.findById(1L)).thenReturn(Optional.of(room));
    }

    private RoomCreateRequest requestWithImages(String cover, List<String> extras) {
        return new RoomCreateRequest("棚", cover, null, null, null, null, null, null, extras);
    }

    private List<String> orphanedUrls(int expected) {
        ArgumentCaptor<ImageOrphanedEvent> captor = ArgumentCaptor.forClass(ImageOrphanedEvent.class);
        verify(events, times(expected)).publishEvent(captor.capture());
        return captor.getAllValues().stream().map(ImageOrphanedEvent::imageUrl).toList();
    }

    @Test
    @DisplayName("update：移除其中一張照片時，只宣告那一張沒人用")
    void update_whenExtraImageRemoved_orphansOnlyThatImage() {
        stubRoomWithImages("cover", "a", "b");

        RoomResponse result = service.update(1L, requestWithImages("cover", List.of("b")));

        assertThat(result.extraImages()).containsExactly("b");
        assertThat(orphanedUrls(1)).containsExactly("a");
    }

    @Test
    @DisplayName("update：沒帶 extraImages 時保留原有照片，不刪任何圖")
    void update_whenExtraImagesOmitted_keepsThem() {
        stubRoomWithImages("cover", "a", "b");

        RoomResponse result = service.update(1L, requestWithImages("cover", null));

        assertThat(result.extraImages()).containsExactly("a", "b");
        assertThat(orphanedUrls(0)).isEmpty();
    }

    @Test
    @DisplayName("update：送空陣列時清空照片並宣告全部沒人用")
    void update_whenExtraImagesEmpty_removesAll() {
        stubRoomWithImages("cover", "a", "b");

        RoomResponse result = service.update(1L, requestWithImages("cover", List.of()));

        assertThat(result.extraImages()).isEmpty();
        assertThat(orphanedUrls(2)).containsExactly("a", "b");
    }

    @Test
    @DisplayName("update：把其他照片換成封面時不刪那張圖，只刪舊封面")
    void update_whenExtraPromotedToCover_keepsThatImage() {
        stubRoomWithImages("cover", "a", "b");

        RoomResponse result = service.update(1L, requestWithImages("a", List.of("a", "b", "b")));

        assertThat(result.extraImages()).containsExactly("b");
        assertThat(orphanedUrls(1)).containsExactly("cover");
    }

    @Test
    @DisplayName("delete：封面與其他照片都宣告沒人用")
    void delete_orphansAllImages() {
        stubRoomWithImages("cover", "a");

        service.delete(1L);

        assertThat(orphanedUrls(2)).containsExactly("cover", "a");
    }

    @Test
    @DisplayName("toResponses：空清單不查評價彙總")
    void toResponses_whenEmpty_skipsRatingQuery() {
        assertThat(service.toResponses(List.of())).isEmpty();
        verify(reviewRepository, never()).summarizeByRoomIds(any());
    }
}
