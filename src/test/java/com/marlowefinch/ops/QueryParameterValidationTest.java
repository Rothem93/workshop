package com.marlowefinch.ops;

import static org.hamcrest.Matchers.greaterThan;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** TODO-232: server-side validation of from / to / limit on the /api endpoints. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("demo")
class QueryParameterValidationTest {

    private static final String FROM_NOT_ISO = "from must be an ISO date (YYYY-MM-DD)";
    private static final String TO_NOT_ISO = "to must be an ISO date (YYYY-MM-DD)";
    private static final String FROM_AFTER_TO = "from must be on or before to";
    private static final String RANGE_TOO_LONG = "the range must span at most 366 days";
    private static final String LIMIT = "limit must be an integer between 1 and 500";

    @Autowired
    private MockMvc mvc;

    private ResultActions expect400(MockHttpServletRequestBuilder request, String... errors) throws Exception {
        StringBuilder json = new StringBuilder("{\"errors\":[");
        for (int i = 0; i < errors.length; i++) {
            json.append(i == 0 ? "" : ",").append('"').append(errors[i]).append('"');
        }
        json.append("]}");
        return mvc.perform(request)
                .andExpect(status().isBadRequest())
                .andExpect(content().contentType(MediaType.APPLICATION_JSON))
                .andExpect(content().json(json.toString(), true))
                .andExpect(jsonPath("$.errors", hasSize(errors.length)));
    }

    // AC-1

    @Test
    void malformedFromIsRejected() throws Exception {
        expect400(get("/api/kpis").param("from", "next-tuesday"), FROM_NOT_ISO);
    }

    @Test
    void malformedToIsRejected() throws Exception {
        expect400(get("/api/kpis").param("to", "21/09/2026"), TO_NOT_ISO);
    }

    @Test
    void impossibleCalendarDateIsRejected() throws Exception {
        expect400(get("/api/kpis").param("from", "2026-13-01"), FROM_NOT_ISO);
    }

    // AC-2

    @Test
    void fromAfterToIsRejected() throws Exception {
        expect400(get("/api/kpis").param("from", "2026-09-21").param("to", "2026-09-01"), FROM_AFTER_TO);
    }

    @Test
    void a367DayRangeIsRejected() throws Exception {
        expect400(get("/api/kpis").param("from", "2025-09-19").param("to", "2026-09-21"), RANGE_TOO_LONG);
    }

    @Test
    void the366DayEdgeIsAccepted() throws Exception {
        mvc.perform(get("/api/kpis").param("from", "2025-09-20").param("to", "2026-09-21"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.from").value("2025-09-20"))
                .andExpect(jsonPath("$.to").value("2026-09-21"));
    }

    @Test
    void defaultsStillApplyWhenParametersAreMissing() throws Exception {
        mvc.perform(get("/api/kpis"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.from").value("2026-08-22"))
                .andExpect(jsonPath("$.to").value("2026-09-21"));
    }

    @Test
    void onlyFromInTheFutureWithToDefaultedIsRejected() throws Exception {
        expect400(get("/api/kpis").param("from", "2027-01-01"), FROM_AFTER_TO);
    }

    // AC-3

    @Test
    void limitZeroIsRejected() throws Exception {
        expect400(get("/api/deliveries/late").param("limit", "0"), LIMIT);
    }

    @Test
    void limit501IsRejected() throws Exception {
        expect400(get("/api/deliveries/late").param("limit", "501"), LIMIT);
    }

    @Test
    void negativeLimitIsRejected() throws Exception {
        expect400(get("/api/deliveries/late").param("limit", "-1"), LIMIT);
    }

    @Test
    void nonNumericLimitIsRejected() throws Exception {
        expect400(get("/api/deliveries/late").param("limit", "abc"), LIMIT);
    }

    @Test
    void limitOneIsAccepted() throws Exception {
        mvc.perform(get("/api/deliveries/late").param("limit", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)));
    }

    @Test
    void limit500IsAccepted() throws Exception {
        mvc.perform(get("/api/deliveries/late").param("limit", "500"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()", greaterThan(20)));
    }

    @Test
    void defaultLimitIsStill20() throws Exception {
        mvc.perform(get("/api/deliveries/late"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(20)));
    }

    // AC-4

    @Test
    void severalErrorsAreReportedTogetherInParameterOrder() throws Exception {
        expect400(get("/api/deliveries/late").param("from", "nope").param("to", "never").param("limit", "0"),
                FROM_NOT_ISO, TO_NOT_ISO, LIMIT);
    }

    @ParameterizedTest
    @ValueSource(strings = {"/api/kpis", "/api/deliveries/on-time", "/api/deliveries/late", "/api/tickets/by-category"})
    void malformedFromIsRejectedOnEveryEndpoint(String path) throws Exception {
        expect400(get(path).param("from", "next-tuesday"), FROM_NOT_ISO);
    }

    @Test
    void aValidRequestStillReturnsData() throws Exception {
        mvc.perform(get("/api/deliveries/late").param("from", "2026-09-14").param("to", "2026-09-21").param("limit", "3"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$", hasSize(3)))
                .andExpect(jsonPath("$[0].orderRef").isString());
    }
}
