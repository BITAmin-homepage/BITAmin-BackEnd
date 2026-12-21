package BITAmin.BE.global.exception;

import BITAmin.BE.global.logging.RequestTraceFilter;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import software.amazon.awssdk.core.exception.SdkClientException;

import java.util.Map;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** 예외 종류별 상태코드·에러코드 확인. traceId는 로그에만 남고 응답에는 나가지 않아야 한다 */
class GlobalExceptionHandlerTest {

    @RestController
    static class FailingController {
        @GetMapping("/redis") void redis() { throw new RedisConnectionFailureException("Unable to connect to Redis"); }
        @GetMapping("/s3") void s3() { throw SdkClientException.create("S3 down"); }
        @GetMapping("/db") void db() { throw new DataIntegrityViolationException("dup"); }
        @GetMapping("/boom") void boom() { throw new IllegalStateException("boom"); }
        @PostMapping("/body") void body(@RequestBody Map<String, Object> body) { }
    }

    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.standaloneSetup(new FailingController())
                .setControllerAdvice(new GlobalExceptionHandler())
                .addFilters(new RequestTraceFilter())
                .build();
    }

    @Test
    void redis_장애는_503이고_오류번호는_응답에_없음() throws Exception {
        mvc.perform(get("/redis"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.code").value(ErrorCode.REDIS_UNAVAILABLE.getCode()))
                .andExpect(jsonPath("$.traceId").doesNotExist())
                .andExpect(header().doesNotExist("X-Trace-Id"));
    }

    @Test
    void s3_오류는_502() throws Exception {
        mvc.perform(get("/s3"))
                .andExpect(status().isBadGateway())
                .andExpect(jsonPath("$.code").value(ErrorCode.STORAGE_UNAVAILABLE.getCode()));
    }

    @Test
    void db_오류는_DB_ERROR() throws Exception {
        mvc.perform(get("/db"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.code").value(ErrorCode.DB_ERROR.getCode()));
    }

    @Test
    void 잘못된_요청_본문은_400() throws Exception {
        mvc.perform(post("/body").contentType("application/json").content("{not json"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(ErrorCode.BAD_REQUEST.getCode()));
    }

    @Test
    void 그_외_예외는_500이지만_내부_메시지를_노출하지_않음() throws Exception {
        mvc.perform(get("/boom"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.message").value(ErrorCode.UNEXPECTED_ERROR.getMessage()))
                .andExpect(jsonPath("$.traceId").doesNotExist());
    }
}
