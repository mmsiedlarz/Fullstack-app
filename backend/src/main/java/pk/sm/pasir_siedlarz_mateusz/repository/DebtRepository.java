package pk.sm.pasir_siedlarz_mateusz.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import pk.sm.pasir_siedlarz_mateusz.model.Debt;

import java.util.List;

public interface DebtRepository extends JpaRepository<Debt, Long> {

    List<Debt> findByGroupId(Long groupId);

    void deleteByGroupId(Long groupId);
}