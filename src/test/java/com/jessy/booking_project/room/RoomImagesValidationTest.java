package com.jessy.booking_project.room;

import com.jessy.booking_project.booking.BookingService;
import com.jessy.booking_project.common.GlobalExceptionHandler;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.Collections;
import java.util.stream.Collectors;

import static org.mockito.Mockito.mock;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** extraImages 的輸入驗證：回 400 與中文訊息。只掛 Controller 與例外處理器，不起資料庫。 */
class RoomImagesValidationTest {

    private final MockMvc mockMvc = MockMvcBuilders
            .standaloneSetup(new RoomController(mock(RoomService.class), mock(BookingService.class)))
            .setControllerAdvice(new GlobalExceptionHandler())
            .build();

    private void assertRejected(String extraImagesJson, String message) throws Exception {
        mockMvc.perform(post("/api/rooms")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"棚\",\"extraImages\":" + extraImagesJson + "}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value(message));
    }

    @Test
    @DisplayName("超過 10 張時回 400")
    void create_whenTooManyImages_returns400() throws Exception {
        String urls = Collections.nCopies(11, "\"a\"").stream().collect(Collectors.joining(",", "[", "]"));

        assertRejected(urls, "其他照片最多 10 張");
    }

    @Test
    @DisplayName("網址空白時回 400")
    void create_whenImageUrlBlank_returns400() throws Exception {
        assertRejected("[\" \"]", "照片網址不可空白");
    }

    @Test
    @DisplayName("陣列裡有 null 時回 400")
    void create_whenImageUrlNull_returns400() throws Exception {
        assertRejected("[null]", "照片網址不可空白");
    }

    @Test
    @DisplayName("網址超過 255 字時回 400")
    void create_whenImageUrlTooLong_returns400() throws Exception {
        assertRejected("[\"" + "a".repeat(256) + "\"]", "照片網址過長");
    }
}
