package kr.ac.hansung.smartrent.domain.rental;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import kr.ac.hansung.smartrent.support.RentalSupport;
import org.junit.jupiter.api.Test;
import kr.ac.hansung.smartrent.domain.user.entity.*;
import kr.ac.hansung.smartrent.domain.board.entity.PurchaseRequest;
import kr.ac.hansung.smartrent.domain.rental.entity.RentalStatus;
import static org.hamcrest.Matchers.*;
class AdminRentalApiTest extends RentalSupport {
 @Test void B2_22_priority_times_are_readable() throws Exception {
  clearRentals(); at("2026-10-07T13:00:00+09:00");
  var late=record(model("17"),student(),RentalStatus.RENTING,"09:00","12:00");
  var pickup=record(model("1"),other(),RentalStatus.RESERVED,"15:00","16:00");
  mvc.perform(get("/api/v1/admin/summary").header("Authorization",adminToken())).andExpect(status().isOk())
   .andExpect(jsonPath("$.data.priorities[?(@.type == 'LATE' && @.targetId == " + late.getId() + ")].subtitle",hasItem("반납 기한 2026.10.07 12:00")))
   .andExpect(jsonPath("$.data.priorities[?(@.type == 'PICKUP_SOON' && @.targetId == " + pickup.getId() + ")].subtitle",hasItem("수령 시각 2026.10.07 15:00")));
 }
 private User staff(String email, Approval approval, int minute) {
  var u=User.builder().email(email).passwordHash("test").name("테스트 직원").department("공학관 기자재실")
   .role(Role.STAFF).approval(approval).staffRequestedAt(time("09:00").plusMinutes(minute)).build();
  em.persist(u); return u;
 }
 private PurchaseRequest purchase(String title) {
  var p=PurchaseRequest.builder().userId(student()).title(title).body("구매 요청").build(); em.persist(p); return p;
 }
 @Test void B2_18_01_pending_staff() throws Exception {
  var u=staff("staff01@hansung.ac.kr",Approval.PENDING,0);
  mvc.perform(get("/api/v1/admin/summary").header("Authorization",adminToken())).andExpect(status().isOk())
   .andExpect(jsonPath("$.data.priorities[?(@.type == 'STAFF_PENDING' && @.targetId == " + u.getId() + ")].subtitle",hasItem("테스트 직원(공학관 기자재실)")));
 }
 @Test void B2_18_02_processed_staff_disappears() throws Exception {
  var u=staff("staff02@hansung.ac.kr",Approval.PENDING,0); u.approveStaff(); em.flush();
  mvc.perform(get("/api/v1/admin/summary").header("Authorization",adminToken())).andExpect(status().isOk())
   .andExpect(jsonPath("$.data.priorities[?(@.type == 'STAFF_PENDING' && @.targetId == " + u.getId() + ")]").isEmpty());
 }
 @Test void B2_18_03_unanswered_purchase() throws Exception {
  var p=purchase("시험 구매 요청");
  mvc.perform(get("/api/v1/admin/summary").header("Authorization",adminToken())).andExpect(status().isOk())
   .andExpect(jsonPath("$.data.priorities[?(@.type == 'PURCHASE_REQUEST' && @.targetId == " + p.getId() + ")].subtitle",hasItem("시험 구매 요청")));
 }
 @Test void B2_18_04_answered_purchase_disappears() throws Exception {
  var p=purchase("답변한 구매 요청"); p.answer("답변",time("09:00")); em.flush();
  mvc.perform(get("/api/v1/admin/summary").header("Authorization",adminToken())).andExpect(status().isOk())
   .andExpect(jsonPath("$.data.priorities[?(@.type == 'PURCHASE_REQUEST' && @.targetId == " + p.getId() + ")]").isEmpty());
 }
 @Test void B2_18_05_B2_20_01_rejected_staff_and_approved_student_excluded() throws Exception {
  var u=staff("staff05@hansung.ac.kr",Approval.REJECTED,0);
  org.assertj.core.api.Assertions.assertThat(users.findById(student()).orElseThrow().getApproval()).isEqualTo(Approval.APPROVED);
  mvc.perform(get("/api/v1/admin/summary").header("Authorization",adminToken())).andExpect(status().isOk())
   .andExpect(jsonPath("$.data.priorities[?(@.type == 'STAFF_PENDING' && (@.targetId == " + u.getId() + " || @.targetId == " + student() + "))]").isEmpty())
   .andExpect(jsonPath("$.data.priorities[?(@.type == 'STUDENT_PENDING' && @.targetId == " + student() + ")]").isEmpty());
 }
 @Test void B2_18_06_student_forbidden() throws Exception {
  mvc.perform(get("/api/v1/admin/summary").header("Authorization",studentToken())).andExpect(status().isForbidden())
   .andExpect(jsonPath("$.errorCode").value("FORBIDDEN"));
 }
 @Test void B2_18_order_and_limit() throws Exception {
  em.createQuery("select u from User u where u.role=:role and u.approval=:approval",User.class)
   .setParameter("role",Role.STAFF).setParameter("approval",Approval.PENDING).getResultList().forEach(User::approveStaff);
  em.createQuery("select p from PurchaseRequest p where p.response is null",PurchaseRequest.class).getResultList()
   .forEach(p->p.answer("답변",time("09:00")));
  for(int i=20;i>=0;i--) staff("ordering"+i+"@hansung.ac.kr",Approval.PENDING,i);
  for(int i=0;i<21;i++) purchase("정렬 구매 "+i);
  em.flush();
  mvc.perform(get("/api/v1/admin/summary").header("Authorization",adminToken())).andExpect(status().isOk())
   .andExpect(jsonPath("$.data.priorities[?(@.type == 'STAFF_PENDING')]",hasSize(20)))
   .andExpect(jsonPath("$.data.priorities[?(@.type == 'PURCHASE_REQUEST')]",hasSize(20)))
   .andExpect(jsonPath("$.data.priorities[?(@.type == 'PURCHASE_REQUEST')].subtitle",hasItem("정렬 구매 0")))
   .andExpect(jsonPath("$.data.priorities[?(@.type == 'STAFF_PENDING')].targetId",hasItem(users.findByEmail("ordering0@hansung.ac.kr").orElseThrow().getId().intValue())))
   .andExpect(jsonPath("$.data.priorities[?(@.type == 'STAFF_PENDING')].targetId",not(hasItem(users.findByEmail("ordering20@hansung.ac.kr").orElseThrow().getId().intValue()))));
 }
 @Test void B2_15_01_fixture_summary() throws Exception {
  mvc.perform(get("/api/v1/admin/summary").header("Authorization",adminToken())).andExpect(status().isOk())
   .andExpect(jsonPath("$.data.renting").value(2)).andExpect(jsonPath("$.data.pickupWaiting").value(0))
   .andExpect(jsonPath("$.data.pendingStudents").value(1));
 }
 @Test void B2_15_02_status_and_unit_search() throws Exception {
  mvc.perform(get("/api/v1/admin/rentals?status=RENTING").header("Authorization",adminToken())).andExpect(status().isOk())
   .andExpect(jsonPath("$.data.items.length()").value(2)).andExpect(jsonPath("$.data.items[0].student.id").exists())
   .andExpect(jsonPath("$.data.items[0].brokenNote").hasJsonPath());
  mvc.perform(get("/api/v1/admin/rentals?q=36").header("Authorization",adminToken())).andExpect(status().isOk())
   .andExpect(jsonPath("$.data.items[0].unit.code").value("36"));
 }
 @Test void B2_15_03_paging_and_permissions() throws Exception {
  mvc.perform(get("/api/v1/admin/rentals?page=0&size=2").header("Authorization",adminToken())).andExpect(status().isOk())
   .andExpect(jsonPath("$.data.items.length()").value(2)).andExpect(jsonPath("$.data.page.totalElements").value(7));
  mvc.perform(get("/api/v1/admin/rentals").header("Authorization",studentToken())).andExpect(status().isForbidden());
 }
}
