package com.vcube.teamexpensemanager;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

import com.jayway.jsonpath.JsonPath;

import jakarta.servlet.Filter;

@SpringBootTest
@Transactional
class ApiIntegrationTest {

    @Autowired
    private WebApplicationContext context;

    @Autowired
    @Qualifier("springSecurityFilterChain")
    private Filter springSecurityFilterChain;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context)
                .addFilters(springSecurityFilterChain)
                .build();
    }

    @Test
    void healthEndpoint_isPublicAndReturnsUp() throws Exception {
        mockMvc.perform(get("/api/auth/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));
    }

    @Test
    void unauthenticatedRequestsToProtectedApis_return401() throws Exception {
        mockMvc.perform(get("/api/expenses"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/v1/events"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/v1/reports/summary"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/auth/me"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/auth/change-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"currentPassword":"a","newPassword":"newpassword123"}
                                """))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void invalidLoginCredentials_return401() throws Exception {
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"admin@team.io","password":"wrong-password"}
                                """))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void fullWorkflow_authRbacSplitsBudgetsInvitationsApprovalsAttachmentsSettlementsUpiAndReports() throws Exception {
        // 1. Login seeded ADMIN
        MvcResult adminLogin = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"admin@team.io","password":"password123"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("ADMIN"))
                .andReturn();

        String adminToken = JsonPath.read(adminLogin.getResponse().getContentAsString(), "$.token");
        Number adminId = JsonPath.read(adminLogin.getResponse().getContentAsString(), "$.id");

        // 2. Register a fresh MEMBER user (auto-rolled back by @Transactional)
        MvcResult memberReg = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Test Member","email":"testmember_ci@team.io","password":"password123","role":"MEMBER"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.role").value("MEMBER"))
                .andReturn();

        String memberToken = JsonPath.read(memberReg.getResponse().getContentAsString(), "$.token");
        Number memberId = JsonPath.read(memberReg.getResponse().getContentAsString(), "$.id");

        // 3. Admin updates UPI handle for settlement deep link
        mockMvc.perform(put("/api/users/me/profile")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Admin User","upiId":"admin@okhdfc","department":"Finance","phone":"9999999999"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.upiId").value("admin@okhdfc"))
                .andExpect(jsonPath("$.department").value("Finance"));

        // 4. Create Event with type, status, dates, and budget cap
        MvcResult eventRes = mockMvc.perform(post("/api/v1/events")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "eventName":"Integration Offsite",
                                  "location":"Mumbai",
                                  "eventType":"OFFSITE",
                                  "status":"ACTIVE",
                                  "startDate":"2026-12-15",
                                  "endDate":"2026-12-17",
                                  "budget":1000.00
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.eventType").value("OFFSITE"))
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andReturn();

        Number eventId = JsonPath.read(eventRes.getResponse().getContentAsString(), "$.id");

        // Add admin as member and invite test member via email
        mockMvc.perform(post("/api/v1/events/" + eventId + "/members/" + adminId)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());

        MvcResult inviteRes = mockMvc.perform(post("/api/v1/events/" + eventId + "/invitations")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"testmember_ci@team.io","message":"Welcome to offsite"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andReturn();

        String inviteToken = JsonPath.read(inviteRes.getResponse().getContentAsString(), "$.token");

        // Test Member accepts invitation
        mockMvc.perform(post("/api/v1/invitations/" + inviteToken + "/accept")
                        .header("Authorization", "Bearer " + memberToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACCEPTED"));

        // 5. Create Expense (900.00 = 90% of budget -> WARNING) with PERCENTAGE split, GSTIN & requireApproval=true
        String expensePayload = """
                {
                  "description":"Client Hotel",
                  "amount":900.00,
                  "category":"Accommodation",
                  "expenseDate":"2026-12-15",
                  "eventId":%d,
                  "userId":%d,
                  "splitType":"PERCENTAGE",
                  "splits":[
                    {"userId":%d,"percentage":50.0},
                    {"userId":%d,"percentage":50.0}
                  ],
                  "vendorName":"Grand Hotel",
                  "gstin":"27AABCT1234F1Z5",
                  "invoiceNumber":"INV-77",
                  "isReimbursable":true,
                  "requireApproval":true
                }
                """.formatted(eventId.longValue(), adminId.longValue(), adminId.longValue(), memberId.longValue());

        MvcResult expRes = mockMvc.perform(post("/api/expenses")
                        .header("Authorization", "Bearer " + memberToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(expensePayload))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.approvalStatus").value("PENDING"))
                .andExpect(jsonPath("$.gstin").value("27AABCT1234F1Z5"))
                .andExpect(jsonPath("$.splits.length()").value(2))
                .andReturn();

        Number expenseId = JsonPath.read(expRes.getResponse().getContentAsString(), "$.id");

        // 6. RBAC Check: MEMBER cannot approve -> 403 Forbidden; ADMIN approves -> 200 OK
        mockMvc.perform(patch("/api/expenses/" + expenseId + "/approval")
                        .header("Authorization", "Bearer " + memberToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"status":"APPROVED"}
                                """))
                .andExpect(status().isForbidden());

        mockMvc.perform(patch("/api/expenses/" + expenseId + "/approval")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"status":"APPROVED"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.approvalStatus").value("APPROVED"));

        // 7. Budget summary alert should be WARNING (90%)
        mockMvc.perform(get("/api/v1/events/" + eventId + "/budget-summary")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.alertLevel").value("WARNING"))
                .andExpect(jsonPath("$.utilizationPercentage").value(90.0));

        // 8. Upload, list, download, and delete receipt attachment
        MockMultipartFile receipt = new MockMultipartFile(
                "file", "hotel_bill.png", "image/png", "PNGDATA".getBytes(StandardCharsets.UTF_8));

        MvcResult uploadRes = mockMvc.perform(multipart("/api/expenses/" + expenseId + "/attachments")
                        .file(receipt)
                        .header("Authorization", "Bearer " + memberToken))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.fileName").value("hotel_bill.png"))
                .andReturn();

        Number attachmentId = JsonPath.read(uploadRes.getResponse().getContentAsString(), "$.id");

        mockMvc.perform(get("/api/expenses/attachments/" + attachmentId + "/download")
                        .header("Authorization", "Bearer " + memberToken))
                .andExpect(status().isOk());

        mockMvc.perform(delete("/api/expenses/attachments/" + attachmentId)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isNoContent());

        // 9. Balances & Suggested Settlements with UPI Deep Link
        mockMvc.perform(get("/api/v1/events/" + eventId + "/balances")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2));

        MvcResult suggestedRes = mockMvc.perform(get("/api/v1/events/" + eventId + "/suggested-settlements")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].amount").value(450.0))
                .andExpect(jsonPath("$[0].payeeUpiId").value("admin@okhdfc"))
                .andReturn();

        String deepLink = JsonPath.read(suggestedRes.getResponse().getContentAsString(), "$[0].upiDeepLink");
        assertThat(deepLink).startsWith("upi://pay?pa=admin@okhdfc").contains("am=450.00");

        // 10. Record full settlement -> Suggested settlements becomes empty
        String settlementPayload = """
                {
                  "eventId":%d,
                  "payerId":%d,
                  "payeeId":%d,
                  "amount":450.00,
                  "paymentMethod":"UPI",
                  "transactionRef":"UPI-TEST-1"
                }
                """.formatted(eventId.longValue(), memberId.longValue(), adminId.longValue());

        mockMvc.perform(post("/api/v1/events/" + eventId + "/settlements")
                        .header("Authorization", "Bearer " + memberToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(settlementPayload))
                .andExpect(status().isCreated());

        mockMvc.perform(get("/api/v1/events/" + eventId + "/suggested-settlements")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));

        // 11. Organization Summary Report & Event Status PATCH
        mockMvc.perform(get("/api/v1/reports/summary")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalEvents").isNumber())
                .andExpect(jsonPath("$.totalApprovedSpend").isNumber());

        mockMvc.perform(patch("/api/v1/events/" + eventId + "/status")
                        .param("status", "COMPLETED")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMPLETED"));

        // 12. Audit Trail verification
        mockMvc.perform(get("/api/v1/events/" + eventId + "/audit-logs")
                        .header("Authorization", "Bearer " + memberToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(org.hamcrest.Matchers.greaterThanOrEqualTo(5)));

        mockMvc.perform(get("/api/v1/audit-logs")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());

        // 13. Security checks: public self-registration cannot escalate to ADMIN, and user cannot modify another user's UPI
        MvcResult outsiderReg = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Outsider","email":"outsider_ci@team.io","password":"password123","role":"ADMIN"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.role").value("MEMBER"))
                .andReturn();
        String outsiderToken = JsonPath.read(outsiderReg.getResponse().getContentAsString(), "$.token");

        mockMvc.perform(put("/api/users/" + adminId + "/profile")
                        .header("Authorization", "Bearer " + outsiderToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Admin Spoofed","upiId":"attacker@okicici"}
                                """))
                .andExpect(status().isForbidden());

        // Post-approval amount tampering resets approvalStatus back to PENDING
        String tamperedPayload = """
                {
                  "description":"Client Hotel",
                  "amount":950.00,
                  "category":"Accommodation",
                  "expenseDate":"2026-12-15",
                  "eventId":%d,
                  "userId":%d,
                  "splitType":"EQUAL",
                  "splits":[{"userId":%d},{"userId":%d}]
                }
                """.formatted(eventId.longValue(), adminId.longValue(), adminId.longValue(), memberId.longValue());

        mockMvc.perform(put("/api/expenses/" + expenseId)
                        .header("Authorization", "Bearer " + memberToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(tamperedPayload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.approvalStatus").value("PENDING"));

        mockMvc.perform(get("/api/v1/events/" + eventId)
                        .header("Authorization", "Bearer " + outsiderToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/v1/events/" + eventId + "/balances")
                        .header("Authorization", "Bearer " + outsiderToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/expenses/" + expenseId)
                        .header("Authorization", "Bearer " + outsiderToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/v1/events/" + eventId + "/audit-logs")
                        .header("Authorization", "Bearer " + outsiderToken))
                .andExpect(status().isForbidden());

        // 14. Self-service password change
        mockMvc.perform(post("/api/auth/change-password")
                        .header("Authorization", "Bearer " + outsiderToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"currentPassword":"wrongpass","newPassword":"newpassword123"}
                                """))
                .andExpect(status().isBadRequest());

        mockMvc.perform(post("/api/auth/change-password")
                        .header("Authorization", "Bearer " + outsiderToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"currentPassword":"password123","newPassword":"newpassword123"}
                                """))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"outsider_ci@team.io","password":"newpassword123"}
                                """))
                .andExpect(status().isOk());
    }

    @Test
    void multiTenantIsolation_separateOrganizationsCannotAccessEachOther() throws Exception {
        // Default workspace admin & event
        MvcResult defaultLogin = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"admin@team.io","password":"password123"}
                                """))
                .andExpect(status().isOk())
                .andReturn();
        String defaultToken = JsonPath.read(defaultLogin.getResponse().getContentAsString(), "$.token");
        Number defaultAdminId = JsonPath.read(defaultLogin.getResponse().getContentAsString(), "$.id");

        MvcResult defaultEventRes = mockMvc.perform(post("/api/v1/events")
                        .header("Authorization", "Bearer " + defaultToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"eventName":"Default Org Private Event","location":"Delhi"}
                                """))
                .andExpect(status().isCreated())
                .andReturn();
        Number defaultEventId = JsonPath.read(defaultEventRes.getResponse().getContentAsString(), "$.id");

        // Tenant 2 registers with new organizationName -> becomes ADMIN of Acme Corp
        MvcResult acmeReg = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Acme Boss","email":"boss@acme_ci.io","password":"password123","organizationName":"Acme Corp"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.role").value("ADMIN"))
                .andExpect(jsonPath("$.organizationName").value("Acme Corp"))
                .andReturn();

        String acmeToken = JsonPath.read(acmeReg.getResponse().getContentAsString(), "$.token");
        String acmeInviteCode = JsonPath.read(acmeReg.getResponse().getContentAsString(), "$.organizationInviteCode");

        // Second user joins Acme Corp via inviteCode -> MEMBER of Acme Corp
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Acme Dev","email":"dev@acme_ci.io","password":"password123","inviteCode":"%s"}
                                """.formatted(acmeInviteCode)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.role").value("MEMBER"))
                .andExpect(jsonPath("$.organizationName").value("Acme Corp"));

        // Acme Admin updates org GSTIN and views only Acme's 2 users & 0 cross-tenant events
        mockMvc.perform(put("/api/v1/organizations/current")
                        .header("Authorization", "Bearer " + acmeToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Acme Corp India","gstin":"29AABCA1234F1Z5"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Acme Corp India"))
                .andExpect(jsonPath("$.gstin").value("29AABCA1234F1Z5"));

        mockMvc.perform(get("/api/users/getUsersList")
                        .header("Authorization", "Bearer " + acmeToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2));

        mockMvc.perform(get("/api/v1/events")
                        .header("Authorization", "Bearer " + acmeToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));

        // Cross-tenant isolation: Acme Admin is blocked (403) from Default Workspace users & events
        mockMvc.perform(get("/api/v1/events/" + defaultEventId)
                        .header("Authorization", "Bearer " + acmeToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/users/getUser/" + defaultAdminId)
                        .header("Authorization", "Bearer " + acmeToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(delete("/api/users/deleteUser/" + defaultAdminId)
                        .header("Authorization", "Bearer " + acmeToken))
                .andExpect(status().isForbidden());
    }

    @Test
    void actuatorEndpoints_healthIsPublicAndMetricsRequireAdmin() throws Exception {
        mockMvc.perform(get("/actuator/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));

        mockMvc.perform(get("/actuator/metrics"))
                .andExpect(status().isUnauthorized());

        MvcResult adminLogin = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"admin@team.io","password":"password123"}
                                """))
                .andExpect(status().isOk())
                .andReturn();
        String adminToken = JsonPath.read(adminLogin.getResponse().getContentAsString(), "$.token");

        mockMvc.perform(get("/actuator/metrics")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());

        MvcResult memberReg = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Viewer Telemetry","email":"telemetry_viewer@team.io","password":"password123"}
                                """))
                .andExpect(status().isCreated())
                .andReturn();
        String memberToken = JsonPath.read(memberReg.getResponse().getContentAsString(), "$.token");

        mockMvc.perform(get("/actuator/metrics")
                        .header("Authorization", "Bearer " + memberToken))
                .andExpect(status().isForbidden());
    }

    @Test
    void refreshTokenRotation_reuseDetectionAndLogoutAllRevokeActiveTokens() throws Exception {
        MvcResult reg = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Refresh Tester","email":"refresh_tester@team.io","password":"password123"}
                                """))
                .andExpect(status().isCreated())
                .andReturn();

        String accessToken1 = JsonPath.read(reg.getResponse().getContentAsString(), "$.token");
        String refreshToken1 = JsonPath.read(reg.getResponse().getContentAsString(), "$.refreshToken");
        assertThat(refreshToken1).isNotBlank();

        // Rotate refresh token 1 -> refresh token 2
        MvcResult rotated = mockMvc.perform(post("/api/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"refreshToken":"%s"}
                                """.formatted(refreshToken1)))
                .andExpect(status().isOk())
                .andReturn();

        String refreshToken2 = JsonPath.read(rotated.getResponse().getContentAsString(), "$.refreshToken");
        assertThat(refreshToken2).isNotBlank().isNotEqualTo(refreshToken1);

        // Reusing refreshToken1 triggers reuse detection -> 401 & revokes active access + refresh tokens
        mockMvc.perform(post("/api/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"refreshToken":"%s"}
                                """.formatted(refreshToken1)))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/auth/me")
                        .header("Authorization", "Bearer " + accessToken1))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"refreshToken":"%s"}
                                """.formatted(refreshToken2)))
                .andExpect(status().isUnauthorized());

        // Login again and verify /api/auth/logout-all immediately revokes active JWT
        MvcResult relogin = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"refresh_tester@team.io","password":"password123"}
                                """))
                .andExpect(status().isOk())
                .andReturn();
        String accessToken2 = JsonPath.read(relogin.getResponse().getContentAsString(), "$.token");

        mockMvc.perform(post("/api/auth/logout-all")
                        .header("Authorization", "Bearer " + accessToken2))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/auth/me")
                        .header("Authorization", "Bearer " + accessToken2))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void multiCurrencyFx_recurringExpenses_receiptOcrAndGoogleSsoConfig() throws Exception {
        MvcResult reg = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"V3 Admin","email":"v3admin@studio.io","password":"password123","organizationName":"V3 Global Studio"}
                                """))
                .andExpect(status().isCreated())
                .andReturn();

        String token = JsonPath.read(reg.getResponse().getContentAsString(), "$.token");
        Number userId = JsonPath.read(reg.getResponse().getContentAsString(), "$.id");

        // 1. Verify Google OAuth config endpoint is public & invalid Google token returns 401
        mockMvc.perform(get("/api/auth/oauth/config"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.googleEnabled").value(false));

        mockMvc.perform(post("/api/auth/oauth/google")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"idToken":"invalid-token-for-ci"}
                                """))
                .andExpect(status().isUnauthorized());

        // 2. Verify FX rates endpoint
        mockMvc.perform(get("/api/v1/currencies/rates?base=INR")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.baseCurrency").value("INR"))
                .andExpect(jsonPath("$.toBaseRates.USD").value(84.5));

        // 3. Create event and record a USD expense -> automatically normalized to INR (100 USD = 8450 INR)
        MvcResult evRes = mockMvc.perform(post("/api/v1/events")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"eventName":"Global Summit","location":"London","eventType":"OFFSITE","budget":50000}
                                """))
                .andExpect(status().isCreated())
                .andReturn();
        Number eventId = JsonPath.read(evRes.getResponse().getContentAsString(), "$.id");

        mockMvc.perform(post("/api/expenses")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "description":"AWS Cloud Seats",
                                  "amount":100.00,
                                  "currency":"USD",
                                  "category":"Tech",
                                  "expenseDate":"2026-12-02",
                                  "eventId":%d,
                                  "userId":%d,
                                  "splitType":"EQUAL"
                                }
                                """.formatted(eventId.longValue(), userId.longValue())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.currency").value("USD"))
                .andExpect(jsonPath("$.originalAmount").value(100.00))
                .andExpect(jsonPath("$.amount").value(8450.00));

        // 4. Schedule recurring monthly expense & trigger immediate run
        MvcResult recRes = mockMvc.perform(post("/api/v1/recurring-expenses")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "description":"Figma Team Plan",
                                  "amount":20.00,
                                  "currency":"USD",
                                  "category":"Tech",
                                  "frequency":"MONTHLY",
                                  "eventId":%d,
                                  "userId":%d
                                }
                                """.formatted(eventId.longValue(), userId.longValue())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.frequency").value("MONTHLY"))
                .andReturn();
        Number recurringId = JsonPath.read(recRes.getResponse().getContentAsString(), "$.id");

        mockMvc.perform(post("/api/v1/recurring-expenses/" + recurringId + "/run-now")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.description").value("Figma Team Plan"))
                .andExpect(jsonPath("$.amount").value(1690.00));

        // 5. Receipt OCR parse endpoint
        MockMultipartFile receipt = new MockMultipartFile(
                "file",
                "aws_invoice.txt",
                MediaType.TEXT_PLAIN_VALUE,
                "Amazon Web Services\nGSTIN: 29ABCDE1234F1Z5\nInvoice No: INV-7721\nGrand Total: USD 50.00\n"
                        .getBytes(StandardCharsets.UTF_8));
        mockMvc.perform(multipart("/api/expenses/ocr-parse")
                        .file(receipt)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.gstin").value("29ABCDE1234F1Z5"))
                .andExpect(jsonPath("$.invoiceNumber").value("INV-7721"))
                .andExpect(jsonPath("$.amount").value(50.00))
                .andExpect(jsonPath("$.currency").value("USD"));
    }
}
