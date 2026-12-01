package com.vcube.teamexpensemanager.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.vcube.teamexpensemanager.entity.EventInvitation;
import com.vcube.teamexpensemanager.entity.InvitationStatus;

@Repository
public interface EventInvitationRepository extends JpaRepository<EventInvitation, Long> {

    List<EventInvitation> findByEventIdOrderByCreatedAtDesc(Long eventId);

    List<EventInvitation> findByInvitedEmailIgnoreCaseOrderByCreatedAtDesc(String email);

    Optional<EventInvitation> findByToken(String token);

    boolean existsByEventIdAndInvitedEmailIgnoreCaseAndStatus(Long eventId, String email, InvitationStatus status);
}
