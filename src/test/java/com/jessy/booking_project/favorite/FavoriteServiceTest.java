package com.jessy.booking_project.favorite;

import com.jessy.booking_project.common.BusinessException;
import com.jessy.booking_project.common.ErrorCode;
import com.jessy.booking_project.room.Room;
import com.jessy.booking_project.room.RoomMapper;
import com.jessy.booking_project.room.RoomService;
import com.jessy.booking_project.room.dto.RoomResponse;
import com.jessy.booking_project.security.AuthPrincipal;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** FavoriteService 單元測試：Repository 與 RoomService 都 mock 掉。 */
@ExtendWith(MockitoExtension.class)
class FavoriteServiceTest {

    private static final AuthPrincipal ME = new AuthPrincipal(7L, "jessy", "USER");

    @Mock
    private FavoriteRepository favoriteRepository;
    @Mock
    private RoomService roomService;

    private FavoriteService service;

    @BeforeEach
    void setUp() {
        service = new FavoriteService(favoriteRepository, roomService);
    }

    private Room room(String title) {
        Room room = new Room();
        room.setTitle(title);
        room.setRoomImg("");
        room.setDescription("");
        room.setFloor("");
        room.setFacilities("");
        room.setCreatedAt(Instant.parse("2026-01-01T00:00:00Z"));
        return room;
    }

    @Test
    @DisplayName("add：場地存在時以 token 的 uid 寫入收藏")
    void add_whenRoomExists_insertsWithTokenUid() {
        service.add(3L, ME);

        verify(roomService).requireRoom(3L);
        verify(favoriteRepository).insertIfAbsent(7L, 3L);
    }

    @Test
    @DisplayName("add：已收藏過（insert 回 0）仍然成功，不丟例外")
    void add_whenAlreadyFavorited_isIdempotent() {
        when(favoriteRepository.insertIfAbsent(7L, 3L)).thenReturn(0);

        assertThatCode(() -> service.add(3L, ME)).doesNotThrowAnyException();
    }

    @Test
    @DisplayName("add：場地不存在時丟 ROOM_NOT_FOUND，且不寫入")
    void add_whenRoomMissing_throwsRoomNotFound() {
        when(roomService.requireRoom(99L)).thenThrow(new BusinessException(ErrorCode.ROOM_NOT_FOUND));

        assertThatThrownBy(() -> service.add(99L, ME))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getCode())
                .isEqualTo(ErrorCode.ROOM_NOT_FOUND);
        verify(favoriteRepository, never()).insertIfAbsent(anyLong(), anyLong());
    }

    @Test
    @DisplayName("remove：沒收藏過（delete 回 0）仍然成功，不丟例外")
    void remove_whenNotFavorited_isIdempotent() {
        when(favoriteRepository.deleteByUserIdAndRoomId(7L, 3L)).thenReturn(0);

        assertThatCode(() -> service.remove(3L, ME)).doesNotThrowAnyException();
        verify(favoriteRepository).deleteByUserIdAndRoomId(7L, 3L);
    }

    @Test
    @DisplayName("listMine：把收藏的場地轉成 RoomResponse，順序不變")
    void listMine_mapsRoomsInOrder() {
        List<Room> rooms = List.of(room("B 棚"), room("A 棚"));
        when(favoriteRepository.findRoomsByUserId(7L)).thenReturn(rooms);
        when(roomService.toResponses(rooms)).thenReturn(rooms.stream().map(new RoomMapper()::toResponse).toList());

        List<RoomResponse> result = service.listMine(ME);

        assertThat(result).extracting(RoomResponse::title).containsExactly("B 棚", "A 棚");
    }

    @Test
    @DisplayName("listMine：沒有收藏時回空 List")
    void listMine_whenNone_returnsEmptyList() {
        when(favoriteRepository.findRoomsByUserId(7L)).thenReturn(List.of());
        when(roomService.toResponses(List.of())).thenReturn(List.of());

        assertThat(service.listMine(ME)).isEmpty();
    }
}
