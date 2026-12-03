package com.vcube.teamexpensemanager.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.vcube.teamexpensemanager.entity.Event;
import com.vcube.teamexpensemanager.entity.EventStatus;

@Repository
public interface EventRepository extends JpaRepository<Event, Long> {

    List<Event> findByStatus(EventStatus status);
}
