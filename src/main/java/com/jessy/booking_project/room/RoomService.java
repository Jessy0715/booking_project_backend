package com.jessy.booking_project.room;

import com.jessy.booking_project.common.BusinessException;
import com.jessy.booking_project.common.ErrorCode;
import com.jessy.booking_project.review.ReviewRepository;
import com.jessy.booking_project.review.RoomRatingRow;
import com.jessy.booking_project.room.dto.RoomCreateRequest;
import com.jessy.booking_project.room.dto.RoomOptionResponse;
import com.jessy.booking_project.room.dto.RoomResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** 場地的業務邏輯。進出都是 DTO，Entity 只活在這個 class 內部。 */
@Slf4j
@Service
@RequiredArgsConstructor
public class RoomService {

    /** 單頁筆數上限，擋掉 ?pageSize=999999 一次撈全表。 */
    private static final int MAX_PAGE_SIZE = 100;
    /** 搜尋文字上限：場地名稱與設備名稱都很短，限制長度避免超長字串打進 LIKE。 */
    private static final int MAX_SEARCH_TEXT_LENGTH = 50;
    private static final int MAX_MIN_CAPACITY = 1000;

    private final RoomRepository roomRepository;
    private final RoomMapper roomMapper;
    private final ReviewRepository reviewRepository;

    /** 發「圖片沒人用了」的事件。RoomService 不知道圖片存在哪，也不負責刪。 */
    private final ApplicationEventPublisher events;

    @Transactional(readOnly = true)
    public RoomResponse getById(Long id) {
        Room room = roomRepository.findById(id)
                .orElseThrow(() -> new BusinessException(ErrorCode.ROOM_NOT_FOUND));
        return toResponses(List.of(room)).getFirst();
    }

    /**
     * 一批場地 → Response，順序不變，並帶上平均星等與評價則數。
     * 評價彙總一次查完（不是每間場地各查一次），給列表、收藏等「回場地陣列」的地方共用。
     */
    @Transactional(readOnly = true)
    public List<RoomResponse> toResponses(List<Room> rooms) {
        Map<Long, RoomRatingRow> ratings = ratingsOf(rooms);
        return rooms.stream()
                .map(room -> roomMapper.toResponse(room, ratings.get(room.getId())))
                .toList();
    }

    private Map<Long, RoomRatingRow> ratingsOf(List<Room> rooms) {
        if (rooms.isEmpty()) {
            return Map.of();
        }
        List<Long> ids = rooms.stream().map(Room::getId).toList();
        return reviewRepository.summarizeByRoomIds(ids).stream()
                .collect(Collectors.toMap(RoomRatingRow::roomId, Function.identity()));
    }

    /**
     * 依關鍵字分頁查詢場地。
     *
     * <p>{@code @Transactional} 把方法內的資料庫操作包成一個交易，要嘛全成功、要嘛全失敗；
     * {@code readOnly = true} 再向 Hibernate 宣告「我只讀不寫」，可跳過髒檢查。
     *
     * @param page 從 1 開始（契約的規則，不是 Spring 的）
     */
    @Transactional(readOnly = true)
    public Page<RoomResponse> search(String keyword, Integer minCapacity, String facility,
                                     int page, int pageSize) {
        if (minCapacity != null && minCapacity < 1) {
            throw new BusinessException(ErrorCode.INVALID_MIN_CAPACITY);
        }
        if (minCapacity != null && minCapacity > MAX_MIN_CAPACITY) {
            throw new BusinessException(ErrorCode.MIN_CAPACITY_TOO_LARGE);
        }
        // 空白等同沒給：交給 Specification 略過該條件，不帶任何篩選時等於全表
        String cleanKeyword = blankToNull(keyword);
        String cleanFacility = blankToNull(facility);
        if (cleanKeyword != null && cleanKeyword.length() > MAX_SEARCH_TEXT_LENGTH) {
            throw new BusinessException(ErrorCode.KEYWORD_TOO_LONG);
        }
        if (cleanFacility != null && cleanFacility.length() > MAX_SEARCH_TEXT_LENGTH) {
            throw new BusinessException(ErrorCode.FACILITY_TOO_LONG);
        }
        Pageable pageable = PageRequest.of(toZeroBased(page), toSafePageSize(pageSize), Sort.by("id"));

        Page<Room> rooms = roomRepository.findAll(
                RoomSpecifications.filter(cleanKeyword, minCapacity, cleanFacility), pageable);

        // 先整頁算好評價彙總（1 次查詢），再逐筆轉換；頁碼與總筆數原封不動帶著走
        Map<Long, RoomRatingRow> ratings = ratingsOf(rooms.getContent());
        return rooms.map(room -> roomMapper.toResponse(room, ratings.get(room.getId())));
    }

    /**
     * 下拉選單用的全部場地。不分頁、只有 id + title。
     *
     * <p>不經過 Mapper：Repository 直接回 Projection record，沒有 Entity → DTO 的轉換步驟。
     * 這是 Projection 的好處之一 —— 資料庫吐出來的形狀就是要給前端的形狀。
     */
    @Transactional(readOnly = true)
    public List<RoomOptionResponse> listOptions() {
        return roomRepository.findAllBy(Sort.by("id"));
    }

    /** 建立場地。@Transactional 不加 readOnly —— 這裡要寫入。 */
    @Transactional
    public RoomResponse create(RoomCreateRequest request) {
        Room room = roomMapper.toEntity(request);
        Room saved = roomRepository.save(room);
        return roomMapper.toResponse(saved);
    }

    @Transactional
    public RoomResponse update(Long id, RoomCreateRequest request) {
        Room room = roomRepository.findById(id)
                .orElseThrow(() -> new BusinessException(ErrorCode.ROOM_NOT_FOUND));

        // 先記住舊圖網址，等下要比對哪些被換掉或移除
        List<String> oldImages = imagesOf(room);

        // 不用呼叫 save()：交易內撈出的 Entity 受 Hibernate 管理，
        // 方法結束時它會自己比對有沒有被改過並發 UPDATE（髒檢查）。
        roomMapper.applyRequest(room, request);

        // 只刪真的不再使用的圖。沒換圖的編輯、或只是把某張照片換成封面，都不能刪檔
        List<String> newImages = imagesOf(room);
        oldImages.stream()
                .filter(url -> !newImages.contains(url))
                .forEach(this::publishOrphaned);

        return toResponses(List.of(room)).getFirst();
    }

    @Transactional
    public void delete(Long id) {
        // 改用 findById：要先拿到照片網址才知道等下該刪哪些圖
        Room room = roomRepository.findById(id)
                .orElseThrow(() -> new BusinessException(ErrorCode.ROOM_NOT_FOUND));

        List<String> images = imagesOf(room);
        roomRepository.delete(room);
        images.forEach(this::publishOrphaned);
    }

    /**
     * 批次刪除。全有全無：只要有一個 id 找不到，整批都不刪。
     *
     * <p>@Transactional 在這裡是真的有用 —— 中途丟例外時，前面已經刪掉的會一起回滾。
     *
     * @return 刪掉幾筆
     */
    @Transactional
    public int deleteAll(List<Long> ids) {
        // 前端可能送出重複的 id（例如清單選了兩次），先去重，數量才會正確
        List<Long> distinctIds = ids.stream().distinct().toList();

        List<Room> rooms = roomRepository.findAllById(distinctIds);

        // 撈到的筆數少於要求的 → 一定有 id 不存在
        if (rooms.size() != distinctIds.size()) {
            throw new BusinessException(ErrorCode.ROOM_NOT_FOUND);
        }

        // 刪除前先取網址：照片列會跟著場地一起消失
        List<String> images = rooms.stream().flatMap(room -> imagesOf(room).stream()).toList();

        // deleteAllInBatch 發一句 DELETE ... WHERE id IN (...)，
        // 不是每筆各發一句，10 筆就少 9 次來回
        roomRepository.deleteAllInBatch(rooms);

        // 破壞性操作：一次刪多筆要留紀錄，事後才能回答「這些場地是什麼時候不見的」
        log.info("批次刪除場地：ids={}", distinctIds);

        images.forEach(this::publishOrphaned);
        return rooms.size();
    }

    /**
     * 清空所有場地並重建種子資料。只給 Demo 站每日重置用。
     *
     * <p>不發 ImageOrphanedEvent：重置會把整個圖片儲存空間清空，不需要一張一張刪。
     *
     * @return 重建了幾間場地
     */
    @Transactional
    public int resetToSeedData() {
        roomRepository.deleteAllInBatch();
        return roomRepository.saveAll(RoomSeedData.rooms()).size();
    }

    /** 這個場地用到的全部圖片：封面加其他照片。回複本，之後修改 Entity 不受影響。 */
    private List<String> imagesOf(Room room) {
        return Stream.concat(Stream.ofNullable(room.getRoomImg()), room.getExtraImages().stream())
                .distinct()
                .toList();
    }

    /**
     * 宣告某張圖沒人用了。事件的接收端設定成「交易 commit 之後」才真的刪檔，
     * 所以這裡即使之後交易回滾，檔案也不會被誤刪。
     */
    private void publishOrphaned(String imageUrl) {
        if (imageUrl != null && !imageUrl.isBlank()) {
            events.publishEvent(new ImageOrphanedEvent(imageUrl));
        }
    }


    /**
     * 給其他模組的 Service 用（例如 BookingService）。
     * 回 Entity 是刻意的：Service 之間可以傳 Entity，Controller 不行。
     */
    @Transactional(readOnly = true)
    public Room requireRoom(Long id) {
        return roomRepository.findById(id)
                .orElseThrow(() -> new BusinessException(ErrorCode.ROOM_NOT_FOUND));
    }

    /** 給統計模組用：全部場地（含沒有任何預約的），依 id 排序。回 Entity 的理由同 {@link #requireRoom}。 */
    @Transactional(readOnly = true)
    public List<Room> findAllRooms() {
        return roomRepository.findAll(Sort.by("id"));
    }

    private String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    /** 契約的 page 從 1 開始，Spring Data 的 PageRequest 從 0 開始。 */
    private int toZeroBased(int page) {
        return Math.max(page, 1) - 1;
    }

    /** pageSize 夾在 1..MAX_PAGE_SIZE。0 會讓 PageRequest 直接丟例外，太大則是 DoS 風險。 */
    private int toSafePageSize(int pageSize) {
        return Math.clamp(pageSize, 1, MAX_PAGE_SIZE);
    }
}
