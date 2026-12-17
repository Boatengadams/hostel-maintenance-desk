package com.bagsgraphics.hmd.campus;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

public interface RoomRepository extends JpaRepository<Room, UUID> {
    List<Room> findByHostelIdOrderByBlockAscRoomNoAsc(UUID hostelId);

    boolean existsByHostelIdAndBlockAndRoomNo(UUID hostelId, String block, String roomNo);
}
