package kr.ac.hansung.smartrent.domain.rental.service;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import kr.ac.hansung.smartrent.domain.equipment.entity.UnitCondition;

final class RentalMessageFormat {
 private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("yyyy.MM.dd HH:mm");
 private RentalMessageFormat() {}
 static String time(LocalDateTime time) { return time == null ? "없음" : time.format(TIME); }
 static String condition(UnitCondition condition) {
  return switch (condition) {
   case NORMAL -> "정상";
   case INSPECTION -> "점검 중";
   case DAMAGED -> "파손";
  };
 }
}
