package com.vcube.teamexpensemanager.service;

import java.util.List;

import com.vcube.teamexpensemanager.dto.InvitationRequest;
import com.vcube.teamexpensemanager.entity.EventInvitation;

public interface InvitationService {

    EventInvitation sendInvitation(Long eventId, InvitationRequest request);

    List<EventInvitation> getInvitationsForEvent(Long eventId);

    List<EventInvitation> getMyInvitations();

    EventInvitation acceptInvitation(String token);

    EventInvitation declineInvitation(String token);
}
