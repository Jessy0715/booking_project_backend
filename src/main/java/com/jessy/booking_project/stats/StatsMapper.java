package com.jessy.booking_project.stats;

import com.jessy.booking_project.booking.TimeSlot;
import com.jessy.booking_project.room.Room;
import com.jessy.booking_project.stats.dto.RoomStatResponse;
import com.jessy.booking_project.stats.dto.TimeSlotStatResponse;
import org.springframework.stereotype.Component;

@Component
public class StatsMapper {

    public RoomStatResponse toRoomStat(Room room, long bookingCount) {
        return new RoomStatResponse(room.getId(), room.getTitle(), bookingCount);
    }

    public TimeSlotStatResponse toTimeSlotStat(TimeSlot slot, long bookingCount) {
        return new TimeSlotStatResponse(slot.value(), bookingCount);
    }
}
