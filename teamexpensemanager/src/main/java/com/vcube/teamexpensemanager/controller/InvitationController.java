package com.vcube.teamexpensemanager.controller;

import java.util.List;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.vcube.teamexpensemanager.entity.EventInvitation;
import com.vcube.teamexpensemanager.service.InvitationService;

@RestController
@RequestMapping("/api/v1/invitations")
public class InvitationController {

    @Autowired
    private InvitationService invitationService;

    @GetMapping("/my")
    public ResponseEntity<List<EventInvitation>> getMyInvitations() {
        return ResponseEntity.ok(invitationService.getMyInvitations());
    }

    @PostMapping("/{token}/accept")
    public ResponseEntity<EventInvitation> acceptInvitation(@PathVariable String token) {
        return ResponseEntity.ok(invitationService.acceptInvitation(token));
    }

    @PostMapping("/{token}/decline")
    public ResponseEntity<EventInvitation> declineInvitation(@PathVariable String token) {
        return ResponseEntity.ok(invitationService.declineInvitation(token));
    }
}
