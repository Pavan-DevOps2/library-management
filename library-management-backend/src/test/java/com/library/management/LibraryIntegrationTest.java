package com.library.management;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.library.management.entity.LibCirculationTxn;
import com.library.management.repository.LibCirculationTxnRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.time.LocalDate;
import java.util.Map;

import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class LibraryIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private LibCirculationTxnRepository txnRepository;

    private String loginAndGetToken(String username, String password) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("username", username, "password", password))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.token").isNotEmpty())
            .andReturn();
        JsonNode root = objectMapper.readTree(res.getResponse().getContentAsString());
        return root.get("token").asText();
    }

    @Test
    void fullLibraryWorkflowAndStudentRbacIsolation() throws Exception {
        String librarianToken = loginAndGetToken("librarian", "Lib@1234");
        String stu1Token = loginAndGetToken("MBBS2026001", "Student@123");

        // 1. Student cannot call librarian endpoints
        mockMvc.perform(post("/api/library/catalog/titles")
                .header("Authorization", "Bearer " + stu1Token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("title", "Blocked", "authors", "Test"))))
            .andExpect(status().isForbidden());

        // 2. OPAC is locked behind auth (401 without token, 200 with student token) & copy search works for librarian
        mockMvc.perform(get("/api/library/opac/titles?q=Harrison"))
            .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/library/opac/titles?q=Harrison")
                .header("Authorization", "Bearer " + stu1Token))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.content[0].title", containsString("Harrison")))
            .andExpect(jsonPath("$.content[0].totalCopies").value(3));

        mockMvc.perform(get("/api/library/catalog/copies/search?q=Harrison&circulationType=LENDABLE")
                .header("Authorization", "Bearer " + librarianToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.content", hasSize(2)));

        // 3. Bulk CSV import new student with individual login
        String csv = "member_code,full_name,category_code,department,batch_year,semester_or_year,mobile,email\n"
            + "MBBS2026099,Rohan Verma,UG_STUDENT,Pathology,2026,Year 1,9999900001,rohan@college.edu";
        mockMvc.perform(post("/api/library/members/import-csv")
                .header("Authorization", "Bearer " + librarianToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of(
                    "csv", csv, "createLogins", true, "defaultPassword", "Welcome@2026"))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.importedCount").value(1))
            .andExpect(jsonPath("$.loginsCreated").value(1));

        String rohanToken = loginAndGetToken("MBBS2026099", "Welcome@2026");

        // 3b. Hard block: Rohan has no active subscription yet -> Issue & Reserve are blocked
        mockMvc.perform(post("/api/library/circulation/issue")
                .header("Authorization", "Bearer " + librarianToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of(
                    "memberCodeOrBarcode", "MBBS2026099",
                    "copyBarcodeOrAccession", "ACC-DEMO-0002"))))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.message", containsString("subscription")));

        JsonNode plans = objectMapper.readTree(mockMvc.perform(get("/api/library/fees/plans?activeOnly=true")
                .header("Authorization", "Bearer " + librarianToken))
            .andReturn().getResponse().getContentAsString());
        Long subUgPlanId = null;
        for (JsonNode p : plans) {
            if ("SUB_UG_ANNUAL".equals(p.get("code").asText())) {
                subUgPlanId = p.get("id").asLong();
                break;
            }
        }
        assertNotNull(subUgPlanId);

        // Collect Caution Deposit (Rs 2000) & Annual Subscription for Rohan
        mockMvc.perform(post("/api/library/fees/deposits/collect")
                .header("Authorization", "Bearer " + librarianToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of(
                    "memberCodeOrBarcode", "MBBS2026099",
                    "amount", 2000.0,
                    "entryType", "DEPOSIT_COLLECTED",
                    "paymentMode", "UPI"))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.balanceAfter").value(2000.0));

        mockMvc.perform(post("/api/library/fees/subscriptions/collect")
                .header("Authorization", "Bearer " + librarianToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of(
                    "memberCodeOrBarcode", "MBBS2026099",
                    "planId", subUgPlanId,
                    "paymentMode", "UPI"))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.status").value("ACTIVE"));

        // 4. Reference-only copy cannot be issued
        mockMvc.perform(post("/api/library/circulation/issue")
                .header("Authorization", "Bearer " + librarianToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of(
                    "memberCodeOrBarcode", "MBBS2026099",
                    "copyBarcodeOrAccession", "ACC-DEMO-0001"))))
            .andExpect(status().isBadRequest());

        // 5. Issue both lendable Harrison copies (0002 to Rohan, 0003 to Aarav)
        MvcResult issueRes = mockMvc.perform(post("/api/library/circulation/issue")
                .header("Authorization", "Bearer " + librarianToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of(
                    "memberCodeOrBarcode", "MBBS2026099",
                    "copyBarcodeOrAccession", "ACC-DEMO-0002"))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.status").value("ISSUED"))
            .andReturn();
        Long rohanTxnId = objectMapper.readTree(issueRes.getResponse().getContentAsString()).get("id").asLong();

        mockMvc.perform(post("/api/library/circulation/issue")
                .header("Authorization", "Bearer " + librarianToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of(
                    "memberCodeOrBarcode", "MBBS2026001",
                    "copyBarcodeOrAccession", "ACC-DEMO-0003"))))
            .andExpect(status().isOk());

        // 6. Student Rohan sees own loan in Student Portal
        mockMvc.perform(get("/api/library/student/loans")
                .header("Authorization", "Bearer " + rohanToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.content[0].accessionNo").value("ACC-DEMO-0002"));

        // 7. Student Diya (MBBS2026002) reserves Harrison since both lendable copies are out
        String diyaToken = loginAndGetToken("MBBS2026002", "Student@123");
        JsonNode harrisonPage = objectMapper.readTree(mockMvc.perform(get("/api/library/opac/titles?q=Harrison")
                .header("Authorization", "Bearer " + diyaToken))
            .andReturn().getResponse().getContentAsString());
        Long harrisonTitleId = harrisonPage.get("content").get(0).get("id").asLong();

        mockMvc.perform(post("/api/library/reservations")
                .header("Authorization", "Bearer " + diyaToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("titleId", harrisonTitleId))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.status").value("QUEUED"));

        // 8. Simulate Rohan's loan being 5 days overdue (grace=1 -> 4 chargeable days * Rs 2 = Rs 8)
        LibCirculationTxn txn = txnRepository.findById(rohanTxnId).orElseThrow();
        txn.setDueDate(LocalDate.now().minusDays(5));
        txnRepository.save(txn);

        // Return ACC-DEMO-0002 -> generates Rs 8 fine AND allocates copy to Diya's reservation
        MvcResult retRes = mockMvc.perform(post("/api/library/circulation/return")
                .header("Authorization", "Bearer " + librarianToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("copyBarcodeOrAccession", "ACC-DEMO-0002"))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.fineGenerated.assessedAmount").value(8.0))
            .andExpect(jsonPath("$.allocatedReservationMember", containsString("MBBS2026002")))
            .andReturn();
        Long fineId = objectMapper.readTree(retRes.getResponse().getContentAsString())
            .get("fineGenerated").get("id").asLong();

        // 9. No-Dues fails while fine unpaid; settle fine from Caution Deposit, then refund remaining Rs 1992 on No-Dues
        mockMvc.perform(get("/api/library/clearance/check?code=MBBS2026099")
                .header("Authorization", "Bearer " + librarianToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.eligible").value(false))
            .andExpect(jsonPath("$.depositBalance").value(2000.0));

        mockMvc.perform(post("/api/library/fines/" + fineId + "/pay")
                .header("Authorization", "Bearer " + librarianToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of(
                    "amount", 8.0,
                    "paymentMode", "DEPOSIT_ADJUSTMENT"))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.status").value("PAID"))
            .andExpect(jsonPath("$.paymentMode").value("DEPOSIT_ADJUSTMENT"));

        mockMvc.perform(post("/api/library/clearance/issue?code=MBBS2026099")
                .header("Authorization", "Bearer " + librarianToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of(
                    "remarks", "Graduation Clearance",
                    "refundDeposit", true,
                    "refundMode", "CASH"))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.certificateNo", startsWith("ND-")))
            .andExpect(jsonPath("$.refundedDepositAmount").value(1992.0));

        mockMvc.perform(get("/api/library/clearance/check?code=MBBS2026099")
                .header("Authorization", "Bearer " + librarianToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.depositBalance").value(0.0));

        // 10. Reading Room Gate Entry -> Exit
        mockMvc.perform(post("/api/library/gate/scan")
                .header("Authorization", "Bearer " + librarianToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("memberCodeOrBarcode", "MBBS2026099"))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.exitAt").value(nullValue()));

        mockMvc.perform(post("/api/library/gate/scan")
                .header("Authorization", "Bearer " + librarianToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("memberCodeOrBarcode", "MBBS2026099"))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.exitAt").isNotEmpty());
    }
}
