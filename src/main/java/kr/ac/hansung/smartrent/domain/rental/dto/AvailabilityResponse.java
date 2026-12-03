package kr.ac.hansung.smartrent.domain.rental.dto;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

public record AvailabilityResponse(LocalDate date, boolean closed, String closedReason,
	List<Slot> slots, LongTerm longTerm, List<LocalDate> multiDayReturnDates, List<MultiDayReturn> multiDayReturns) {
	public record Slot(OffsetDateTime start, OffsetDateTime end, int available) { }
	public record LongTerm(LocalDate pickupDate, OffsetDateTime returnDue) { }
	public record MultiDayReturn(LocalDate date, OffsetDateTime returnDue) { }
}
