package edu.course.cms.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import edu.course.cms.store.EditorialMapper;
import edu.course.cms.store.WorkflowMapper;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Service;

import static edu.course.cms.service.Rules.require;
import static org.springframework.http.HttpStatus.BAD_REQUEST;

@Service
public class AuditDesk {
    private static final Set<String> MODULES = Set.of("","taxonomy","article","review","release","topic","admin");
    private static final int EXPORT_LIMIT = 500;
    private static final ZoneId COURSE_ZONE = ZoneId.of("Asia/Shanghai");
    private static final DateTimeFormatter CSV_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss").withZone(COURSE_ZONE);
    private final WorkflowMapper workflow;
    private final EditorialMapper editorial;

    public AuditDesk(WorkflowMapper workflow,EditorialMapper editorial) {
        this.workflow = workflow;
        this.editorial = editorial;
    }

    public Map<String,Object> query(int page,int size,Filters filters) {
        PageResult.validate(page,size);
        return Map.of("logs",queryPage(new Page<>(page,size),filters),"actions",workflow.auditActions());
    }

    @org.springframework.transaction.annotation.Transactional(readOnly=true, isolation=org.springframework.transaction.annotation.Isolation.REPEATABLE_READ)
    public String export(Filters filters) {
        StringBuilder csv = new StringBuilder("\uFEFF编号,时间（北京时间）,经办人,模块,操作,对象编号\r\n");
        // The pagination interceptor can have a smaller maxLimit than the export cap. Read fixed-size pages.
        for (int index = 1; index <= EXPORT_LIMIT/100; index++) {
            var rows = queryPage(new Page<>(index,100,index==1),filters).records();
            for (var row : rows) {
                csv.append(row.get("id")).append(',').append(cell(timestamp(row.get("created_at")))).append(',')
                        .append(cell(row.get("staff_name"))).append(',').append(cell(row.get("module"))).append(',')
                        .append(cell(row.get("action"))).append(',').append(row.get("target_id")).append("\r\n");
            }
            if (rows.size() < 100) break;
        }
        return csv.toString();
    }

    public Map<String,Object> matrix() {
        return Map.of("roles",editorial.roles(),"entries",workflow.matrix());
    }

    private PageResult<Map<String,Object>> queryPage(Page<Map<String,Object>> page,Filters filters) {
        PageResult.choice(filters.module(),MODULES);
        if (filters.from() != null && filters.to() != null)
            require(!filters.from().isAfter(filters.to()),BAD_REQUEST,"开始日期不能晚于结束日期");
        LocalDateTime start = filters.from() == null ? null : filters.from().atStartOfDay();
        LocalDateTime end = filters.to() == null ? null : filters.to().plusDays(1).atStartOfDay();
        return PageResult.of(workflow.auditPage(page,filters.module(),filters.actor(),filters.target(),
                start,end,PageResult.filter(filters.action(),30)));
    }

    private static String timestamp(Object raw) {
        if (raw instanceof java.sql.Timestamp value) return CSV_TIME.format(value.toInstant());
        if (raw instanceof Instant value) return CSV_TIME.format(value);
        return raw == null ? "" : raw.toString();
    }

    private static String cell(Object value) {
        String raw = value == null ? "" : value.toString();
        String stripped = raw.stripLeading();
        if (!stripped.isEmpty() && "=+-@".indexOf(stripped.charAt(0)) >= 0) raw = "'" + raw;
        return "\"" + raw.replace("\"", "\"\"") + "\"";
    }

    public record Filters(String module,Long actor,Long target,LocalDate from,LocalDate to,String action) {}
}

