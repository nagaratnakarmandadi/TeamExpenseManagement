package com.vcube.teamexpensemanager.service;

import java.util.List;

import com.vcube.teamexpensemanager.dto.BudgetSummaryDTO;
import com.vcube.teamexpensemanager.dto.EventRequest;
import com.vcube.teamexpensemanager.entity.Event;
import com.vcube.teamexpensemanager.entity.EventStatus;

public interface EventService {

	public Event createEvent(EventRequest request);

	List<Event> getAllEvents();

	public Event getEventById(Long id);

	public Event updateEvent(Long id, EventRequest request);

	public Event updateEventStatus(Long id, EventStatus status);

	public BudgetSummaryDTO getEventBudgetSummary(Long id);

	public Event addMember(Long eventId, Long userId);

	public Event removeMember(Long eventId, Long userId);

}
