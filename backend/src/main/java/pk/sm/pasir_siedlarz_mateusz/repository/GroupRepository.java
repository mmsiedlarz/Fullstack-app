package pk.sm.pasir_siedlarz_mateusz.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import pk.sm.pasir_siedlarz_mateusz.model.Group;
import pk.sm.pasir_siedlarz_mateusz.model.User;

import java.util.List;

public interface GroupRepository extends JpaRepository<Group, Long> {

    List<Group> findByMemberships_User(User user);
}