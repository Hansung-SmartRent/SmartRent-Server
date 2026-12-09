package kr.ac.hansung.smartrent.domain.recommendation.service;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import kr.ac.hansung.smartrent.domain.equipment.dto.ModelSummaryResponse;
import kr.ac.hansung.smartrent.domain.equipment.entity.EquipmentModel;
import kr.ac.hansung.smartrent.domain.equipment.entity.RentalType;
import kr.ac.hansung.smartrent.domain.equipment.service.ModelQueryService;
import kr.ac.hansung.smartrent.domain.rental.dto.RentalResponse;
import kr.ac.hansung.smartrent.domain.rental.entity.RentalStatus;
import kr.ac.hansung.smartrent.domain.rental.service.RentalCalendarReader;
import kr.ac.hansung.smartrent.domain.rental.service.RentalReader;
import kr.ac.hansung.smartrent.domain.user.repository.UserRepository;
import kr.ac.hansung.smartrent.global.port.ActiveWarningCounter;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * 도우미(B1-31)에게 넘기는 정보를 모읍니다: 기자재 정보, 오늘부터 7일 운영일, 이 학생의 진행 중인 예약·대여와 경고·정지 상태.
 * 학생의 이메일·이름·학번과 다른 학생 정보는 넣지 않습니다.
 */
@Component
public class AssistantContext {

	static final int DAYS = 7;
	private static final DateTimeFormatter HM = DateTimeFormatter.ofPattern("HH:mm");
	private static final DateTimeFormatter WHEN = DateTimeFormatter.ofPattern("yyyy-MM-dd(E) HH:mm", Locale.KOREAN);
	private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("yyyy-MM-dd(E)", Locale.KOREAN);

	private final ModelQueryService modelQueries;
	private final RentalReader rentals;
	private final RentalCalendarReader calendars;
	private final ActiveWarningCounter warnings;
	private final UserRepository users;
	private final Clock clock;

	public AssistantContext(ModelQueryService modelQueries, RentalReader rentals, RentalCalendarReader calendars,
		ActiveWarningCounter warnings, UserRepository users, Clock clock) {
		this.modelQueries = modelQueries;
		this.rentals = rentals;
		this.calendars = calendars;
		this.warnings = warnings;
		this.users = users;
		this.clock = clock.withZone(ZoneId.of("Asia/Seoul"));
	}

	/** 지금 시각 */
	public String now() {
		return LocalDateTime.now(clock).format(WHEN);
	}

	/** 기자재 정보: 대여 가능 대수는 지금 시각 기준 */
	public List<Map<String, Object>> models(List<EquipmentModel> models) {
		Map<Long, ModelSummaryResponse> summaries = modelQueries.list(null, null, null).stream()
			.collect(Collectors.toMap(ModelSummaryResponse::id, Function.identity()));
		List<Map<String, Object>> list = new ArrayList<>();
		for (EquipmentModel m : models) {
			ModelSummaryResponse s = summaries.get(m.getId());
			Map<String, Object> row = new LinkedHashMap<>();
			row.put("modelId", m.getId());
			row.put("name", m.getName());
			row.put("category", m.getCategory());
			row.put("purpose", m.getPurpose());
			if (m.getSpec() != null) {
				row.put("spec", m.getSpec());
			}
			row.put("rental", m.getRentalType() == RentalType.LONG_TERM ? "장기 대여(6개월)"
				: m.isMultiDay() ? "여러 날 대여 가능" : "당일 대여");
			if (m.getMaxRentalMinutes() != null) {
				row.put("maxRentalMinutes", m.getMaxRentalMinutes());
			}
			if (m.getMaxRentalDays() != null) {
				row.put("maxRentalDays", m.getMaxRentalDays());
			}
			row.put("carryOut", m.isCarryOut() ? "반출 가능" : "현장 이용");
			row.put("location", m.getLocation());
			row.put("contact", m.getContact());
			row.put("hours", m.getOpenTime().format(HM) + "~" + m.getCloseTime().format(HM));
			if (s != null) {
				row.put("units", s.normalUnits());
				row.put("availableNow", s.availableNow());
			}
			list.add(row);
		}
		return list;
	}

	/** 오늘부터 7일의 운영일. 휴무 판단은 기자재 공통이라 첫 일반 대여 모델의 달력으로 봄 */
	public List<Map<String, Object>> days(List<EquipmentModel> models) {
		EquipmentModel sample = models.stream().filter(m -> m.getRentalType() == RentalType.GENERAL).findFirst()
			.orElse(models.isEmpty() ? null : models.getFirst());
		List<Map<String, Object>> list = new ArrayList<>();
		if (sample == null) {
			return list;
		}
		var calendar = calendars.read(sample);
		LocalDate today = LocalDate.now(clock);
		for (int i = 0; i < DAYS; i++) {
			LocalDate d = today.plusDays(i);
			Map<String, Object> row = new LinkedHashMap<>();
			row.put("date", d.format(DAY));
			boolean closed = calendar.isClosed(d);
			row.put("open", !closed);
			if (closed) {
				row.put("closedReason", calendar.closedReason(d));
			}
			list.add(row);
		}
		return list;
	}

	/** 이 학생의 진행 중인 예약·대여와 경고·정지 상태(이름·이메일·학번 없음) */
	@Transactional(readOnly = true)
	public Map<String, Object> student(Long userId) {
		Map<String, Object> state = new LinkedHashMap<>();
		var user = users.findById(userId).orElse(null);
		if (user == null) {
			return state;
		}
		LocalDateTime now = LocalDateTime.now(clock);
		state.put("approval", String.valueOf(user.getApproval()));
		state.put("activeWarnings", warnings.count(userId));
		state.put("suspended", user.isSuspended(now));
		if (user.getSuspendedUntil() != null && user.isSuspended(now)) {
			state.put("suspendedUntil", user.getSuspendedUntil().format(WHEN));
		}
		if (user.isSuspendedUntilReturn()) {
			state.put("mustReturnFirst", true);
		}
		List<Map<String, Object>> list = new ArrayList<>();
		for (RentalResponse r : rentals.mine(userId, "ALL")) {
			if (r.status() != RentalStatus.RESERVED && r.status() != RentalStatus.RENTING) {
				continue;
			}
			Map<String, Object> row = new LinkedHashMap<>();
			row.put("model", r.modelName());
			row.put("status", r.status() == RentalStatus.RESERVED ? "예약(수령 전)" : "대여 중");
			row.put("start", r.startAt().format(WHEN));
			row.put("end", r.endAt().format(WHEN));
			if (r.status() == RentalStatus.RENTING && r.endAt().isBefore(now)) {
				row.put("overdue", true);
			}
			if (r.extended()) {
				row.put("extended", true);
			}
			row.put("canCancel", r.canCancel());
			row.put("canExtend", r.canExtend());
			if (r.returnRequired()) {
				row.put("returnRequired", true);
			}
			list.add(row);
		}
		state.put("rentals", list);
		return state;
	}
}
