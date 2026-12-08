package com.jessy.booking_project.ai;

import com.jessy.booking_project.ai.dto.RoomRecommendRequest;
import com.jessy.booking_project.ai.dto.RoomRecommendResponse;
import com.jessy.booking_project.common.BusinessException;
import com.jessy.booking_project.common.ErrorCode;
import com.jessy.booking_project.room.Room;
import com.jessy.booking_project.room.RoomRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Sort;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** AiRoomRecommendService 單元測試：Claude 與 Repository 都 mock，不會打真實 AI API。 */
@ExtendWith(MockitoExtension.class)
class AiRoomRecommendServiceTest {

    private static final RoomRecommendRequest REQUEST = new RoomRecommendRequest("6 人服裝外拍、要自然光");

    @Mock
    private RoomRepository roomRepository;
    @Mock
    private ClaudeTextClient claude;

    private AiRoomRecommendService service;

    @BeforeEach
    void setUp() {
        service = new AiRoomRecommendService(roomRepository, claude);
    }

    private static Room room(long id, String title) {
        return Room.builder().id(id).title(title).description("說明" + id).capacity(8).area(30)
                .facilities("閃燈組,柔光箱").build();
    }

    private void givenRooms() {
        when(roomRepository.findAll(any(Sort.class))).thenReturn(List.of(room(1, "Studio A"), room(2, "Studio B")));
    }

    private void givenReply(String reply) {
        when(claude.complete(any(), any(), anyLong(), eq(ErrorCode.AI_RECOMMEND_FAILED))).thenReturn(reply);
    }

    @Test
    @DisplayName("模型回正常 JSON：回傳場地名稱與理由")
    void recommend_whenValidReply_returnsItemsWithTitle() {
        givenRooms();
        givenReply("{\"recommendations\":[{\"roomId\":2,\"reason\":\"自然光充足\"},{\"roomId\":1,\"reason\":\"空間大\"}]}");

        RoomRecommendResponse result = service.recommend(REQUEST);

        assertThat(result.recommendations()).extracting(RoomRecommendResponse.Item::roomId).containsExactly(2L, 1L);
        assertThat(result.recommendations().get(0).title()).isEqualTo("Studio B");
        assertThat(result.recommendations().get(0).reason()).isEqualTo("自然光充足");
    }

    @Test
    @DisplayName("JSON 被 markdown 圍欄包住也能解析")
    void recommend_whenReplyWrappedInCodeFence_stillParses() {
        givenRooms();
        givenReply("```json\n{\"recommendations\":[{\"roomId\":1,\"reason\":\"適合\"}]}\n```");

        assertThat(service.recommend(REQUEST).recommendations()).hasSize(1);
    }

    @Test
    @DisplayName("模型臆造不存在的場地 id：丟掉，只留真實場地")
    void recommend_whenUnknownRoomId_dropsIt() {
        givenRooms();
        givenReply("{\"recommendations\":[{\"roomId\":999,\"reason\":\"假的\"},{\"roomId\":1,\"reason\":\"真的\"}]}");

        assertThat(service.recommend(REQUEST).recommendations())
                .extracting(RoomRecommendResponse.Item::roomId).containsExactly(1L);
    }

    @Test
    @DisplayName("重複的場地只算一次")
    void recommend_whenDuplicateRoomId_keepsFirstOnly() {
        givenRooms();
        givenReply("{\"recommendations\":[{\"roomId\":1,\"reason\":\"甲\"},{\"roomId\":1,\"reason\":\"乙\"}]}");

        assertThat(service.recommend(REQUEST).recommendations()).hasSize(1);
    }

    @Test
    @DisplayName("模型回超過 3 筆：最多只取 3 筆")
    void recommend_whenMoreThanThree_capsAtThree() {
        when(roomRepository.findAll(any(Sort.class)))
                .thenReturn(List.of(room(1, "A"), room(2, "B"), room(3, "C"), room(4, "D")));
        givenReply("{\"recommendations\":[{\"roomId\":1,\"reason\":\"a\"},{\"roomId\":2,\"reason\":\"b\"},"
                + "{\"roomId\":3,\"reason\":\"c\"},{\"roomId\":4,\"reason\":\"d\"}]}");

        assertThat(service.recommend(REQUEST).recommendations()).hasSize(AiRoomRecommendService.MAX_RECOMMENDATIONS);
    }

    @Test
    @DisplayName("模型回的不是 JSON：回 AI_RECOMMEND_FAILED")
    void recommend_whenReplyNotJson_throwsAiRecommendFailed() {
        givenRooms();
        givenReply("抱歉，我無法推薦");

        assertThatThrownBy(() -> service.recommend(REQUEST))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getCode()).isEqualTo(ErrorCode.AI_RECOMMEND_FAILED));
    }

    @Test
    @DisplayName("推薦的場地全都不存在：回 AI_RECOMMEND_FAILED")
    void recommend_whenNoValidRoom_throwsAiRecommendFailed() {
        givenRooms();
        givenReply("{\"recommendations\":[{\"roomId\":999,\"reason\":\"假的\"}]}");

        assertThatThrownBy(() -> service.recommend(REQUEST))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getCode()).isEqualTo(ErrorCode.AI_RECOMMEND_FAILED));
    }

    @Test
    @DisplayName("AI 呼叫失敗：錯誤原樣往上拋（友善訊息，不是 500）")
    void recommend_whenClaudeFails_propagatesBusinessException() {
        givenRooms();
        when(claude.complete(any(), any(), anyLong(), any()))
                .thenThrow(new BusinessException(ErrorCode.AI_RECOMMEND_FAILED));

        assertThatThrownBy(() -> service.recommend(REQUEST))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getCode()).isEqualTo(ErrorCode.AI_RECOMMEND_FAILED));
    }

    @Test
    @DisplayName("沒有任何場地：不呼叫 AI，直接回 AI_RECOMMEND_FAILED")
    void recommend_whenNoRooms_doesNotCallClaude() {
        when(roomRepository.findAll(any(Sort.class))).thenReturn(List.of());

        assertThatThrownBy(() -> service.recommend(REQUEST)).isInstanceOf(BusinessException.class);
        verify(claude, never()).complete(any(), any(), anyLong(), any());
    }
}
