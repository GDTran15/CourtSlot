package com.courtslot.courtslot_backend.booking.repo;

import com.courtslot.courtslot_backend.booking.model.IdempotencyRequest;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface IdempotencyRequestRepository extends Repository<IdempotencyRequest, UUID> {
    @Modifying
    @Query(value = """
            insert into idempotency_requests (user_id, request_key, request_hash, status)
            values (:userId, :key, :hash, 'PROCESSING')
            on conflict (user_id, request_key) do nothing
            """, nativeQuery = true)
    int claim(@Param("userId") UUID userId, @Param("key") String key, @Param("hash") String hash);

    Optional<IdempotencyRequest> findByUser_IdAndRequestKey(UUID userId, String requestKey);
}
