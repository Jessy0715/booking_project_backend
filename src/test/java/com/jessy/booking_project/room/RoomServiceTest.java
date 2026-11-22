package com.jessy.booking_project.room;

import com.jessy.booking_project.common.BusinessException;
import com.jessy.booking_project.common.ErrorCode;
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

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** RoomService.search 單元測試：Repository mock 掉，只驗分頁換算與參數驗證。 */
@ExtendWith(MockitoExtension.class)
class RoomServiceTest {

    @Mock
    private RoomRepository roomRepository;
    @Mock
    private ApplicationEventPublisher events;

    private RoomService service;

    @BeforeEach
    void setUp() {
        service = new RoomService(roomRepository, new RoomMapper(), events);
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
}
