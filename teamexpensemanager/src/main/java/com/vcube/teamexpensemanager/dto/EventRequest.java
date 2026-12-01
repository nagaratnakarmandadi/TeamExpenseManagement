package com.vcube.teamexpensemanager.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

import com.vcube.teamexpensemanager.entity.EventStatus;
import com.vcube.teamexpensemanager.entity.EventType;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.PositiveOrZero;

public record EventRequest(
		@NotBlank(message = "Event name is required") String eventName,
		@NotBlank(message = "Location is required") String location,
		String description,
		EventType eventType,
		EventStatus status,
		LocalDate startDate,
		LocalDate endDate,
		@PositiveOrZero(message = "Budget cannot be negative") BigDecimal budget) {
}
