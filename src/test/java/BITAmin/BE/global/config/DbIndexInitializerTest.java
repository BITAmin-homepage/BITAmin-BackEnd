package BITAmin.BE.global.config;

import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class DbIndexInitializerTest {

    private final JdbcTemplate jdbc = mock(JdbcTemplate.class);
    private final DbIndexInitializer initializer = new DbIndexInitializer(jdbc);

    @Test
    void createsOnlyMissingIndexes() {
        when(jdbc.queryForObject(anyString(), eq(Integer.class), eq("member"), eq("idx_member_status"))).thenReturn(1);
        when(jdbc.queryForObject(anyString(), eq(Integer.class), eq("member"), eq("idx_member_email"))).thenReturn(0);
        when(jdbc.queryForObject(anyString(), eq(Integer.class), eq("member"), eq("idx_member_username"))).thenReturn(1);
        when(jdbc.queryForObject(anyString(), eq(Integer.class), eq("project"), eq("idx_project_title"))).thenReturn(0);

        initializer.ensureIndexes();

        verify(jdbc).execute("CREATE INDEX idx_member_email ON member (email)");
        verify(jdbc).execute("CREATE INDEX idx_project_title ON project (title)");
        verify(jdbc, times(2)).execute(anyString());
    }

    @Test
    void failureOnOneIndex_doesNotStopOthers() {
        when(jdbc.queryForObject(anyString(), eq(Integer.class), anyString(), anyString())).thenReturn(0);
        doThrow(new RuntimeException("lock")).when(jdbc).execute("CREATE INDEX idx_member_status ON member (status)");

        initializer.ensureIndexes();

        verify(jdbc, times(4)).execute(anyString());
    }
}
