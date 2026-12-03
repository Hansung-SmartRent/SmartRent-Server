package kr.ac.hansung.smartrent.domain.user.repository;

import java.util.List;
import java.util.Optional;

import kr.ac.hansung.smartrent.domain.user.entity.Role;
import kr.ac.hansung.smartrent.domain.user.entity.User;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface UserRepository extends JpaRepository<User, Long> {

	Optional<User> findByEmail(String email);

	Optional<User> findByStudentNumber(String studentNumber);

	List<User> findAllByRole(Role role);

	/** 승인·거절·다시 요청 때 그 계정 행을 잠그고 읽음(B1-28). 먼저 잡은 요청이 끝날 때까지 기다린 뒤 바뀐 상태를 읽음 */
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select u from User u where u.id = :id")
	Optional<User> findByIdForUpdate(@Param("id") Long id);
}
