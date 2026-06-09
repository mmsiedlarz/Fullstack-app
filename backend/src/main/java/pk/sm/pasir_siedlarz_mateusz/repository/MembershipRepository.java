package pk.sm.pasir_siedlarz_mateusz.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import pk.sm.pasir_siedlarz_mateusz.model.Membership;

import java.util.List;

public interface MembershipRepository extends JpaRepository<Membership, Long> {

    List<Membership> findByGroupId(Long groupId);

    boolean existsByGroupIdAndUserId(Long groupId, Long userId);

    void deleteByGroupId(Long groupId);
}