package com.copymylife.copymylife.repository;

import com.copymylife.copymylife.model.EmailChangeRequest;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface EmailChangeRequestRepository extends JpaRepository<EmailChangeRequest, Long> {

    Optional<EmailChangeRequest> findByTokenHash(String tokenHash);

    @Modifying
    @Query("DELETE FROM EmailChangeRequest r WHERE r.user.id = :userId")
    void deleteByUserId(@Param("userId") Long userId);
}
