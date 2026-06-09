package pk.sm.pasir_siedlarz_mateusz.service;

import org.springframework.stereotype.Service;
import pk.sm.pasir_siedlarz_mateusz.config.GroupNotificationWebSocketHandler;
import pk.sm.pasir_siedlarz_mateusz.model.Group;

import java.util.LinkedHashMap;
import java.util.Map;

@Service
public class GroupNotificationService {

    private final GroupNotificationWebSocketHandler groupNotificationWebSocketHandler;

    public GroupNotificationService(GroupNotificationWebSocketHandler groupNotificationWebSocketHandler) {
        this.groupNotificationWebSocketHandler = groupNotificationWebSocketHandler;
    }

    public void notifyGroupExpenseAdded(
            String userEmail,
            Group group,
            String title,
            Double amount,
            Double userShare,
            String createdByEmail) {

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("type", "GROUP_EXPENSE_ADDED");
        payload.put("groupId", group.getId());
        payload.put("groupName", group.getName());
        payload.put("title", title);
        payload.put("amount", amount);
        payload.put("userShare", userShare);
        payload.put("createdByEmail", createdByEmail);
        payload.put(
                "message",
                createdByEmail + " dodał wydatek \"" + title + "\" w grupie "
                        + group.getName() + ". Twoja część: "
                        + String.format("%.2f", userShare) + " zł."
        );

        groupNotificationWebSocketHandler.sendToUser(userEmail, payload);
    }
}