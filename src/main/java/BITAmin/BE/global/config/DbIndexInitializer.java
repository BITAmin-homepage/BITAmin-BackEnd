package BITAmin.BE.global.config;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * 조회에 쓰는 인덱스가 실제 DB에 있는지 확인하고 없으면 만듭니다.
 * 엔티티의 @Index는 ddl-auto=update일 때만 반영되는데, 서버 설정(ddl-auto)을 레포에서 알 수 없어 앱이 직접 보장합니다.
 * 테이블이 작아(수백 행) CREATE INDEX는 즉시 끝납니다. 실패해도 앱 시작은 막지 않습니다.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class DbIndexInitializer {

    record IndexSpec(String table, String name, String column) {
    }

    static final List<IndexSpec> INDEXES = List.of(
            new IndexSpec("member", "idx_member_status", "status"),
            new IndexSpec("member", "idx_member_email", "email"),
            new IndexSpec("member", "idx_member_username", "username"),
            new IndexSpec("project", "idx_project_title", "title"));

    private final JdbcTemplate jdbcTemplate;

    @EventListener(ApplicationReadyEvent.class)
    public void ensureIndexes() {
        for (IndexSpec spec : INDEXES) {
            try {
                Integer found = jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM information_schema.statistics "
                                + "WHERE table_schema = DATABASE() AND table_name = ? AND index_name = ?",
                        Integer.class, spec.table(), spec.name());
                if (found != null && found > 0) {
                    log.info("DB 인덱스 있음: {}.{}", spec.table(), spec.name());
                    continue;
                }
                // 이름은 위 상수에서만 오므로 SQL에 직접 넣어도 안전합니다.
                jdbcTemplate.execute("CREATE INDEX " + spec.name() + " ON " + spec.table() + " (" + spec.column() + ")");
                log.info("DB 인덱스 생성: {}.{}", spec.table(), spec.name());
            } catch (Exception e) {
                log.warn("DB 인덱스 확인·생성 실패: {}.{} ({})", spec.table(), spec.name(), e.toString());
            }
        }
    }
}
