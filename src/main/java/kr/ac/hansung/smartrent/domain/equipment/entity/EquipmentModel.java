package kr.ac.hansung.smartrent.domain.equipment.entity;

import java.time.LocalTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import kr.ac.hansung.smartrent.global.entity.BaseTimeEntity;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** 기자재 모델(예약 단위) (DB 설계 3절 equipment_models) */
@Getter
@Entity
@Table(name = "equipment_models")
@Builder
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor(access = AccessLevel.PRIVATE)
public class EquipmentModel extends BaseTimeEntity {

	/** 운영 중인 모델끼리 이름이 겹치는지 볼 때 쓰는 값: 소문자로 바꾸고 공백을 모두 뺌(DB 설계 3절 name_key) */
	public static String nameKeyOf(String name) {
		return name.toLowerCase(java.util.Locale.ROOT).replaceAll("\\s+", "");
	}

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Enumerated(EnumType.STRING)
	@JdbcTypeCode(SqlTypes.VARCHAR)
	@Column(name = "source", nullable = false, length = 10)
	private ModelSource source;

	@Enumerated(EnumType.STRING)
	@JdbcTypeCode(SqlTypes.VARCHAR)
	@Column(name = "example_for", nullable = true, length = 10)
	private ExampleFor exampleFor;

	@Column(name = "model_key", nullable = false, length = 20)
	private String modelKey;

	@Column(name = "site_number", nullable = true, length = 10)
	private String siteNumber;

	@Column(name = "category", nullable = false, length = 20)
	private String category;

	@Column(name = "name", nullable = false, length = 100)
	private String name;

	@Column(name = "name_key", nullable = true, length = 100)
	private String nameKey;

	@Column(name = "manufacturer", nullable = true, length = 50)
	private String manufacturer;

	@Column(name = "purchase_year", nullable = true, length = 4)
	private String purchaseYear;

	@Column(name = "purpose", nullable = true, length = 200)
	private String purpose;

	/** 사양(화면 크기·무게·해상도 등). 등록하지 않았으면 null */
	@Column(name = "spec", nullable = true, length = 300)
	private String spec;

	@Enumerated(EnumType.STRING)
	@JdbcTypeCode(SqlTypes.VARCHAR)
	@Column(name = "rental_type", nullable = false, length = 10)
	private RentalType rentalType;

	@Column(name = "multi_day", nullable = false)
	private boolean multiDay;

	@Column(name = "max_rental_days", nullable = true)
	private Integer maxRentalDays;

	@Column(name = "max_rental_minutes", nullable = true)
	private Integer maxRentalMinutes;

	@Column(name = "carry_out", nullable = false)
	private boolean carryOut;

	@Column(name = "location", nullable = false, length = 100)
	private String location;

	@Column(name = "contact", nullable = true, length = 30)
	private String contact;

	@Column(name = "open_time", nullable = false)
	private LocalTime openTime;

	@Column(name = "close_time", nullable = false)
	private LocalTime closeTime;

	@Column(name = "interval_minutes", nullable = false)
	private int intervalMinutes;

	@Column(name = "guide", nullable = true, columnDefinition = "TEXT")
	private String guide;

	@Column(name = "archived", nullable = false)
	private boolean archived;

	/** 관리자 모델 수정(B1-17). 운영 중이면 name_key도 새 이름으로, 운영 종료 모델은 비워 둠 */
	public void update(String category, String name, String manufacturer, String purchaseYear, String purpose,
		String spec, RentalType rentalType, boolean multiDay, Integer maxRentalDays, Integer maxRentalMinutes, boolean carryOut,
		String location, String contact, LocalTime openTime, LocalTime closeTime, int intervalMinutes, String guide) {
		this.category = category;
		this.name = name;
		this.nameKey = archived ? null : nameKeyOf(name);
		this.manufacturer = manufacturer;
		this.purchaseYear = purchaseYear;
		this.purpose = purpose;
		this.spec = spec;
		this.rentalType = rentalType;
		this.multiDay = multiDay;
		this.maxRentalDays = maxRentalDays;
		this.maxRentalMinutes = maxRentalMinutes;
		this.carryOut = carryOut;
		this.location = location;
		this.contact = contact;
		this.openTime = openTime;
		this.closeTime = closeTime;
		this.intervalMinutes = intervalMinutes;
		this.guide = guide;
	}

	/** 모델 운영 종료(B1-17, DB 설계 3·4절): archived = true, 같은 이름을 다시 쓸 수 있게 name_key를 비움 */
	public void archive() {
		this.archived = true;
		this.nameKey = null;
	}
}
