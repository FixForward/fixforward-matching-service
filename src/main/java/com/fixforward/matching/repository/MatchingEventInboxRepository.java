package com.fixforward.matching.repository;

import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import com.fixforward.matching.entity.MatchingEventInboxEntity;

public interface MatchingEventInboxRepository
        extends JpaRepository<MatchingEventInboxEntity, UUID> {
}
