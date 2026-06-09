package pk.sm.pasir_siedlarz_mateusz;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.*;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
public class Lab05Test {

    @LocalServerPort
    private int port;

    private final HttpClient client = HttpClient.newHttpClient();
    private final ObjectMapper mapper = new ObjectMapper();

    private String tokenOwner;
    private String tokenMember;
    private String tokenOther;

    private Long ownerId;
    private Long memberId;
    private Long otherId;

    private Long groupId;
    private Long membershipId;
    private Long debtId;

    private final String suffix = String.valueOf(System.currentTimeMillis());

    private final String ownerEmail = "owner" + suffix + "@example.com";
    private final String memberEmail = "member" + suffix + "@example.com";
    private final String otherEmail = "other" + suffix + "@example.com";

    @BeforeAll
    void setupUsers() throws Exception {
        register("owner" + suffix, ownerEmail, "password123");
        register("member" + suffix, memberEmail, "password123");
        register("other" + suffix, otherEmail, "password123");

        tokenOwner = login(ownerEmail, "password123");
        tokenMember = login(memberEmail, "password123");
        tokenOther = login(otherEmail, "password123");

        ownerId = extractUserIdFromToken(tokenOwner);
        memberId = extractUserIdFromToken(tokenMember);
        otherId = extractUserIdFromToken(tokenOther);
    }

    @Test
    @Order(1)
    void utworzenieGrupyDodajeWlascicielaJakoCzlonkaIWidacWMyGroups() throws Exception {
        JsonNode result = gql(tokenOwner, """
                mutation {
                  createGroup(groupDTO: { name: "Grupa testowa" }) {
                    id
                    name
                    ownerId
                  }
                }
                """);

        groupId = result.at("/data/createGroup/id").asLong();

        assertTrue(groupId > 0);
        assertEquals("Grupa testowa", result.at("/data/createGroup/name").asText());
        assertEquals(ownerId, result.at("/data/createGroup/ownerId").asLong());

        JsonNode myGroups = gql(tokenOwner, """
                query {
                  myGroups {
                    id
                    name
                    ownerId
                  }
                }
                """);

        assertTrue(myGroups.at("/data/myGroups").toString().contains(String.valueOf(groupId)));
    }

    @Test
    @Order(2)
    void tylkoWlascicielGrupyMozeDodawacCzlonkow() throws Exception {
        JsonNode added = gql(tokenOwner, """
                mutation {
                  addMember(membershipDTO: {
                    userEmail: "%s"
                    groupId: %d
                  }) {
                    id
                    userEmail
                    groupId
                    userId
                  }
                }
                """.formatted(memberEmail, groupId));

        membershipId = added.at("/data/addMember/id").asLong();

        assertEquals(memberEmail, added.at("/data/addMember/userEmail").asText());
        assertEquals(groupId, added.at("/data/addMember/groupId").asLong());

        JsonNode error = gql(tokenMember, """
                mutation {
                  addMember(membershipDTO: {
                    userEmail: "%s"
                    groupId: %d
                  }) {
                    id
                  }
                }
                """.formatted(otherEmail, groupId));

        assertTrue(hasErrors(error));
    }

    @Test
    @Order(3)
    void groupMembersZwracaCzlonkowTylkoCzlonkowiGrupy() throws Exception {
        JsonNode memberResult = gql(tokenOwner, """
                query {
                  groupMembers(groupId: %d) {
                    id
                    userEmail
                    userId
                    groupId
                  }
                }
                """.formatted(groupId));

        assertFalse(hasErrors(memberResult));
        assertTrue(memberResult.at("/data/groupMembers").toString().contains(ownerEmail));
        assertTrue(memberResult.at("/data/groupMembers").toString().contains(memberEmail));

        JsonNode otherResult = gql(tokenOther, """
                query {
                  groupMembers(groupId: %d) {
                    id
                    userEmail
                  }
                }
                """.formatted(groupId));

        assertTrue(hasErrors(otherResult));
    }

    @Test
    @Order(4)
    void groupDebtsZwracaDugiGrupyTylkoCzlonkowiGrupy() throws Exception {
        JsonNode memberResult = gql(tokenMember, """
                query {
                  groupDebts(groupId: %d) {
                    id
                    amount
                    title
                  }
                }
                """.formatted(groupId));

        assertFalse(hasErrors(memberResult));

        JsonNode otherResult = gql(tokenOther, """
                query {
                  groupDebts(groupId: %d) {
                    id
                    amount
                    title
                  }
                }
                """.formatted(groupId));

        assertTrue(hasErrors(otherResult));
    }

    @Test
    @Order(5)
    void nowyCzlonekDostajeTylkoDugiPoDolaczeniu() throws Exception {
        gql(tokenOwner, """
                mutation {
                  addGroupTransaction(groupTransactionDTO: {
                    groupId: %d
                    amount: 100
                    type: "EXPENSE"
                    title: "Pizza przed nowym"
                  })
                }
                """.formatted(groupId));

        JsonNode addOther = gql(tokenOwner, """
                mutation {
                  addMember(membershipDTO: {
                    userEmail: "%s"
                    groupId: %d
                  }) {
                    id
                  }
                }
                """.formatted(otherEmail, groupId));

        assertFalse(hasErrors(addOther));

        gql(tokenOwner, """
                mutation {
                  addGroupTransaction(groupTransactionDTO: {
                    groupId: %d
                    amount: 90
                    type: "EXPENSE"
                    title: "Pizza po nowym"
                  })
                }
                """.formatted(groupId));

        JsonNode debts = gql(tokenOther, """
        query {
          groupDebts(groupId: %d) {
            title
            debtor { email }
            creditor { email }
          }
        }
        """.formatted(groupId));

        String body = debts.toString();

        assertFalse(body.contains("\"title\":\"Pizza przed nowym\",\"debtor\":{\"email\":\"" + otherEmail));
        assertFalse(body.contains("\"title\":\"Pizza przed nowym\",\"creditor\":{\"email\":\"" + otherEmail));
        assertTrue(body.contains("Pizza po nowym"));
    }

    @Test
    @Order(6)
    void transakcjaGrupowaIncomeTworzyDugiOdAktualnegoUzytkownikaDoPozostalych() throws Exception {
        JsonNode result = gql(tokenOwner, """
                mutation {
                  addGroupTransaction(groupTransactionDTO: {
                    groupId: %d
                    amount: 120
                    type: "INCOME"
                    title: "Zwrot"
                  })
                }
                """.formatted(groupId));

        assertFalse(hasErrors(result));
        assertTrue(result.at("/data/addGroupTransaction").asBoolean());

        JsonNode debts = gql(tokenOwner, """
                query {
                  groupDebts(groupId: %d) {
                    title
                    debtor { id email }
                    creditor { id email }
                  }
                }
                """.formatted(groupId));

        String body = debts.toString();

        assertTrue(body.contains("Zwrot"));
        assertTrue(body.contains(ownerEmail));
    }

    @Test
    @Order(7)
    void usuniecieCzlonkaNieUsuwaJegoHistorycznychDlugow() throws Exception {
        String tempEmail = "temp" + suffix + "@example.com";
        register("temp" + suffix, tempEmail, "password123");
        String tempToken = login(tempEmail, "password123");
        Long tempId = extractUserIdFromToken(tempToken);

        JsonNode added = gql(tokenOwner, """
            mutation {
              addMember(membershipDTO: {
                userEmail: "%s"
                groupId: %d
              }) {
                id
              }
            }
            """.formatted(tempEmail, groupId));

        Long tempMembershipId = added.at("/data/addMember/id").asLong();

        gql(tokenOwner, """
            mutation {
              createDebt(debtDTO: {
                debtorId: %d
                creditorId: %d
                groupId: %d
                amount: 25
                title: "Historyczny dlug"
              }) {
                id
              }
            }
            """.formatted(tempId, ownerId, groupId));

        gql(tokenOwner, """
            mutation {
              removeMember(membershipId: %d)
            }
            """.formatted(tempMembershipId));

        JsonNode debts = gql(tokenOwner, """
            query {
              groupDebts(groupId: %d) {
                title
              }
            }
            """.formatted(groupId));

        assertTrue(debts.toString().contains("Historyczny dlug"));
    }

    @Test
    @Order(8)
    void nieMoznaUsunacWlascicielaZJegoGrupyPrzezRemoveMember() throws Exception {
        JsonNode members = gql(tokenOwner, """
                query {
                  groupMembers(groupId: %d) {
                    id
                    userId
                  }
                }
                """.formatted(groupId));

        Long ownerMembershipId = null;

        for (JsonNode node : members.at("/data/groupMembers")) {
            if (node.get("userId").asLong() == ownerId) {
                ownerMembershipId = node.get("id").asLong();
                break;
            }
        }

        assertNotNull(ownerMembershipId);

        JsonNode result = gql(tokenOwner, """
                mutation {
                  removeMember(membershipId: %d)
                }
                """.formatted(ownerMembershipId));

        assertTrue(hasErrors(result));
    }

    @Test
    @Order(9)
    void czlonekNiebedacyWlascicielemNieMozeUsunacGrupy() throws Exception {
        JsonNode result = gql(tokenOther, """
                mutation {
                  deleteGroup(id: %d)
                }
                """.formatted(groupId));

        assertTrue(hasErrors(result));
    }

    @Test
    @Order(10)
    void createDebtTworzyRecznyDlugTylkoMiedzyCzlonkamiTejSamejGrupy() throws Exception {
        JsonNode result = gql(tokenOwner, """
                mutation {
                  createDebt(debtDTO: {
                    debtorId: %d
                    creditorId: %d
                    groupId: %d
                    amount: 50
                    title: "Reczny dlug"
                  }) {
                    id
                    amount
                    title
                  }
                }
                """.formatted(otherId, ownerId, groupId));

        debtId = result.at("/data/createDebt/id").asLong();

        assertFalse(hasErrors(result));
        assertTrue(debtId > 0);
        assertEquals("Reczny dlug", result.at("/data/createDebt/title").asText());
    }

    @Test
    @Order(11)
    void createDebtOdrzucaUzytkownikaSpozaGrupyIDlugDoSamegoSiebie() throws Exception {
        String outsideEmail = "outside" + suffix + "@example.com";
        register("outside" + suffix, outsideEmail, "password123");
        String outsideToken = login(outsideEmail, "password123");
        Long outsideId = extractUserIdFromToken(outsideToken);

        JsonNode outsideResult = gql(tokenOwner, """
                mutation {
                  createDebt(debtDTO: {
                    debtorId: %d
                    creditorId: %d
                    groupId: %d
                    amount: 20
                    title: "Spoza grupy"
                  }) {
                    id
                  }
                }
                """.formatted(outsideId, ownerId, groupId));

        assertTrue(hasErrors(outsideResult));

        JsonNode selfDebtResult = gql(tokenOwner, """
                mutation {
                  createDebt(debtDTO: {
                    debtorId: %d
                    creditorId: %d
                    groupId: %d
                    amount: 20
                    title: "Sam do siebie"
                  }) {
                    id
                  }
                }
                """.formatted(ownerId, ownerId, groupId));

        assertTrue(hasErrors(selfDebtResult));
    }

    @Test
    @Order(12)
    void wlascicielGrupyMozeUtworzycDlugMiedzyInnymiCzlonkami() throws Exception {
        JsonNode result = gql(tokenOwner, """
                mutation {
                  createDebt(debtDTO: {
                    debtorId: %d
                    creditorId: %d
                    groupId: %d
                    amount: 35
                    title: "Miedzy innymi"
                  }) {
                    id
                    title
                  }
                }
                """.formatted(otherId, memberId, groupId));

        assertFalse(hasErrors(result));
        assertEquals("Miedzy innymi", result.at("/data/createDebt/title").asText());
    }

    @Test
    @Order(13)
    void czlonekMozeUtworzycDlugTylkoGdyJestJegoUczestnikiem() throws Exception {
        JsonNode good = gql(tokenOther, """
                mutation {
                  createDebt(debtDTO: {
                    debtorId: %d
                    creditorId: %d
                    groupId: %d
                    amount: 15
                    title: "Jest uczestnikiem"
                  }) {
                    id
                  }
                }
                """.formatted(otherId, ownerId, groupId));

        assertFalse(hasErrors(good));

        JsonNode bad = gql(tokenOther, """
                mutation {
                  createDebt(debtDTO: {
                    debtorId: %d
                    creditorId: %d
                    groupId: %d
                    amount: 15
                    title: "Nie jest uczestnikiem"
                  }) {
                    id
                  }
                }
                """.formatted(ownerId, memberId, groupId));

        assertTrue(hasErrors(bad));
    }

    @Test
    @Order(14)
    void deleteDebtUsuwaDlugDostepnyDlaUczestnikaDlugu() throws Exception {
        JsonNode create = gql(tokenOwner, """
                mutation {
                  createDebt(debtDTO: {
                    debtorId: %d
                    creditorId: %d
                    groupId: %d
                    amount: 40
                    title: "Do usuniecia przez uczestnika"
                  }) {
                    id
                  }
                }
                """.formatted(otherId, ownerId, groupId));

        Long id = create.at("/data/createDebt/id").asLong();

        JsonNode deleted = gql(tokenOther, """
                mutation {
                  deleteDebt(debtId: %d)
                }
                """.formatted(id));

        assertFalse(hasErrors(deleted));
        assertTrue(deleted.at("/data/deleteDebt").asBoolean());
    }

    @Test
    @Order(15)
    void deleteDebtOdrzucaCzlonkaKtoryNieJestWlascicielemAniUczestnikiemDlugu() throws Exception {
        JsonNode create = gql(tokenOwner, """
                mutation {
                  createDebt(debtDTO: {
                    debtorId: %d
                    creditorId: %d
                    groupId: %d
                    amount: 60
                    title: "Nie dla innego"
                  }) {
                    id
                  }
                }
                """.formatted(ownerId, memberId, groupId));

        Long id = create.at("/data/createDebt/id").asLong();

        JsonNode deleted = gql(tokenOther, """
                mutation {
                  deleteDebt(debtId: %d)
                }
                """.formatted(id));

        assertTrue(hasErrors(deleted));
    }

    @Test
    @Order(16)
    void wlascicielMozeUsunacDlugKtoregoNieJestUczestnikiem() throws Exception {
        JsonNode create = gql(tokenOwner, """
                mutation {
                  createDebt(debtDTO: {
                    debtorId: %d
                    creditorId: %d
                    groupId: %d
                    amount: 70
                    title: "Owner usuwa cudzy"
                  }) {
                    id
                  }
                }
                """.formatted(otherId, memberId, groupId));

        Long id = create.at("/data/createDebt/id").asLong();

        JsonNode deleted = gql(tokenOwner, """
                mutation {
                  deleteDebt(debtId: %d)
                }
                """.formatted(id));

        assertFalse(hasErrors(deleted));
        assertTrue(deleted.at("/data/deleteDebt").asBoolean());
    }

    @Test
    @Order(17)
    void walidacjeGraphQLOdrzucajaPusteLubNiepoprawneWartosci() throws Exception {
        JsonNode emptyGroup = gql(tokenOwner, """
                mutation {
                  createGroup(groupDTO: { name: "" }) {
                    id
                  }
                }
                """);

        assertTrue(hasErrors(emptyGroup));

        JsonNode badDebt = gql(tokenOwner, """
                mutation {
                  createDebt(debtDTO: {
                    debtorId: %d
                    creditorId: %d
                    groupId: %d
                    amount: -10
                    title: ""
                  }) {
                    id
                  }
                }
                """.formatted(ownerId, memberId, groupId));

        assertTrue(hasErrors(badDebt));
    }

    @Test
    @Order(18)
    void usuniecieGrupyPrzezWlascicielaUsuwaPowiazaneDługiIGrupę() throws Exception {
        JsonNode deleted = gql(tokenOwner, """
                mutation {
                  deleteGroup(id: %d)
                }
                """.formatted(groupId));

        assertFalse(hasErrors(deleted));
        assertTrue(deleted.at("/data/deleteGroup").asBoolean());

        JsonNode debtsAfterDelete = gql(tokenOwner, """
                query {
                  groupDebts(groupId: %d) {
                    id
                  }
                }
                """.formatted(groupId));

        assertTrue(hasErrors(debtsAfterDelete));
    }

    private void register(String username, String email, String password) throws Exception {
        String json = """
                {
                  "username": "%s",
                  "email": "%s",
                  "password": "%s",
                  "currency": "PLN"
                }
                """.formatted(username, email, password);

        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create("http://localhost:" + port + "/api/auth/register"))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(json))
                .build();

        client.send(request, HttpResponse.BodyHandlers.ofString());
    }

    private String login(String email, String password) throws Exception {
        String json = """
                {
                  "email": "%s",
                  "password": "%s"
                }
                """.formatted(email, password);

        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create("http://localhost:" + port + "/api/auth/login"))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(json))
                .build();

        HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());

        assertTrue(response.statusCode() >= 200 && response.statusCode() < 300);

        String body = response.body();

        if (body != null && body.trim().startsWith("{")) {
            JsonNode jsonNode = mapper.readTree(body);

            if (jsonNode.has("token")) {
                return jsonNode.get("token").asText();
            }

            if (jsonNode.has("jwt")) {
                return jsonNode.get("jwt").asText();
            }
        }

        return body;
    }

    private JsonNode gql(String token, String query) throws Exception {
        String escapedQuery = mapper.writeValueAsString(query);

        String json = """
                {
                  "query": %s
                }
                """.formatted(escapedQuery);

        HttpRequest.Builder builder = HttpRequest.newBuilder()
                .uri(URI.create("http://localhost:" + port + "/graphql"))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(json));

        if (token != null && !token.isBlank()) {
            builder.header("Authorization", "Bearer " + token);
        }

        HttpResponse<String> response = client.send(
                builder.build(),
                HttpResponse.BodyHandlers.ofString()
        );

        assertTrue(response.statusCode() >= 200 && response.statusCode() < 300);

        return mapper.readTree(response.body());
    }

    private boolean hasErrors(JsonNode node) {
        return node.has("errors") && node.get("errors").isArray() && !node.get("errors").isEmpty();
    }

    private Long extractUserIdFromToken(String token) throws Exception {
        String[] parts = token.split("\\.");
        String payload = new String(java.util.Base64.getUrlDecoder().decode(parts[1]));
        JsonNode json = mapper.readTree(payload);
        return json.get("id").asLong();
    }
}