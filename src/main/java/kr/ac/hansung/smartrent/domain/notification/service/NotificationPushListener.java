package kr.ac.hansung.smartrent.domain.notification.service;
import kr.ac.hansung.smartrent.domain.notification.entity.NotificationKind;
import kr.ac.hansung.smartrent.domain.notification.repository.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.*;
import org.springframework.transaction.event.*;
@Slf4j @Component @RequiredArgsConstructor
public class NotificationPushListener {
 private final PushSender sender;
 private final PushTokenRepository tokens;
 private final NotificationSettingsRepository settings;
 private final kr.ac.hansung.smartrent.domain.warning.repository.WarningRepository warnings;
 @TransactionalEventListener(phase=TransactionPhase.AFTER_COMMIT)
 @Transactional(propagation=Propagation.REQUIRES_NEW)
 public void created(NotificationService.NotificationCreated event) {
  var kind=event.notification().kind();
  boolean required=kind==NotificationKind.DUE || kind==NotificationKind.RETURN_REQUIRED || kind==NotificationKind.CANCEL;
  // 상태가 바뀌는 순간을 바로 알 수 있게 휴대폰으로도 보낸다: 학생에게 대여 시작·반납 완료·문의 답변, 관리자에게 파손 신고·새 문의
  boolean instant=kind==NotificationKind.PICKUP || kind==NotificationKind.RETURN || kind==NotificationKind.RESPONSE
   || kind==NotificationKind.DAMAGE || kind==NotificationKind.REQUEST;
  required=required || instant;
  boolean noShow=kind==NotificationKind.WARNING && event.notification().relatedType()==kr.ac.hansung.smartrent.domain.notification.entity.RelatedType.WARNING
   && warnings.findById(event.notification().relatedId()).map(w->w.getKind()==kr.ac.hansung.smartrent.domain.warning.entity.WarningKind.NO_SHOW && w.getRevokedAt()==null).orElse(false);
  if(!required && !noShow) return;
  if(event.notification().kind()==NotificationKind.DUE &&
   !settings.findById(event.userId()).map(s->s.isDueEnabled()).orElse(true)) return;
  for(var token:tokens.findByUserId(event.userId())) {
   try {
    var result=sender.send(token.getToken(),event.notification());
    if(result==PushSender.Result.UNREGISTERED) tokens.delete(token);
    else if(result==PushSender.Result.FAILED) log.warn("푸시 발송 실패: 알림 id {}",event.notification().id());
   } catch(RuntimeException ex) { log.warn("푸시 발송 실패: 알림 id {}",event.notification().id()); }
  }
 }
}
