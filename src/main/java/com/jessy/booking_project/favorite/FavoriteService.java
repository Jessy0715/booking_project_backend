package com.jessy.booking_project.favorite;

import com.jessy.booking_project.room.RoomMapper;
import com.jessy.booking_project.room.RoomService;
import com.jessy.booking_project.room.dto.RoomResponse;
import com.jessy.booking_project.security.AuthPrincipal;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/** 收藏場地。身分一律取自 token（AuthPrincipal），不收前端傳的 userId。 */
@Service
@RequiredArgsConstructor
public class FavoriteService {

    private final FavoriteRepository favoriteRepository;
    private final RoomService roomService;
    private final RoomMapper roomMapper;

    @Transactional(readOnly = true)
    public List<RoomResponse> listMine(AuthPrincipal me) {
        return favoriteRepository.findRoomsByUserId(me.uid()).stream()
                .map(roomMapper::toResponse)
                .toList();
    }

    /** 冪等：已收藏再加一次不報錯。場地不存在回 404。 */
    @Transactional
    public void add(Long roomId, AuthPrincipal me) {
        roomService.requireRoom(roomId);
        favoriteRepository.insertIfAbsent(me.uid(), roomId);
    }

    /** 冪等：沒收藏過也當成功。取消收藏不檢查場地是否存在，場地被刪時前端仍能清掉殘留狀態。 */
    @Transactional
    public void remove(Long roomId, AuthPrincipal me) {
        favoriteRepository.deleteByUserIdAndRoomId(me.uid(), roomId);
    }
}
