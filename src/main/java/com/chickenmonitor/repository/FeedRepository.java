package com.chickenmonitor.repository;

import com.chickenmonitor.dto.response.FeedDeviceSummaryResponse;
import com.chickenmonitor.entity.Feed;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;

@Repository
public interface FeedRepository extends JpaRepository<Feed, Long> {

    @Query("""
            select new com.chickenmonitor.dto.response.FeedDeviceSummaryResponse(
                d.deviceId, d.name, sum(f.load), count(f))
            from Feed f
            join f.actor a
            join a.device d
            where d.farm.user.userId = :userId
              and f.createdAt >= :from
              and (:farmId is null or d.farm.farmId = :farmId)
              and (:deviceId is null or d.deviceId = :deviceId)
            group by d.deviceId, d.name
            order by d.name
            """)
    List<FeedDeviceSummaryResponse> summarizeByDevice(
            @Param("userId") Long userId,
            @Param("from") LocalDateTime from,
            @Param("farmId") Long farmId,
            @Param("deviceId") Long deviceId);

    @EntityGraph(attributePaths = {"actor", "actor.device"})
    @Query("""
            select f from Feed f
            join f.actor a
            join a.device d
            where d.farm.user.userId = :userId
              and f.createdAt >= :from
              and (:farmId is null or d.farm.farmId = :farmId)
              and (:deviceId is null or d.deviceId = :deviceId)
            order by f.createdAt desc
            """)
    List<Feed> findRecentRecords(
            @Param("userId") Long userId,
            @Param("from") LocalDateTime from,
            @Param("farmId") Long farmId,
            @Param("deviceId") Long deviceId,
            Pageable pageable);
}
