package edu.course.cms.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import edu.course.cms.store.EditorialMapper;
import edu.course.cms.store.WorkflowMapper;
import java.time.LocalDateTime;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import static edu.course.cms.service.Rules.require;
import static org.springframework.http.HttpStatus.*;

@Service
public class ReviewQueue {
    private final WorkflowMapper workflow;
    private final EditorialMapper editorial;

    public ReviewQueue(WorkflowMapper workflow, EditorialMapper editorial) {
        this.workflow = workflow;
        this.editorial = editorial;
    }

    public Map<String,Object> read(int page,int size,String state,Long person,String mode,String word,long actor) {
        PageResult.validate(page,size);
        PageResult.choice(state,Set.of("","PENDING","APPROVED","RETURNED"));
        PageResult.choice(mode,Set.of("","mine","unassigned","overdue"));
        Long assignee = "mine".equals(mode) ? Long.valueOf(actor) : person;
        LocalDateTime now = LocalDateTime.now();
        var results = workflow.reviewQueue(new Page<>(page,size),state,assignee,mode,PageResult.filter(word,100),now);
        return Map.of("queue",PageResult.of(results),"counts",workflow.queueCounts(now));
    }

    public Map<String,Object> details(long task) {
        require(editorial.reviewArticle(task) != null, NOT_FOUND, "审核任务不存在");
        return Map.of("conclusions",editorial.reviewEvents(task),"assignments",workflow.assignmentEvents(task));
    }

    @Transactional
    public void assign(long task,Long intended,LocalDateTime deadline,long actor) {
        requirePending(task);
        var grants = editorial.permissions(actor);
        long recipient = intended == null ? actor : intended;
        boolean admin = grants.contains("admin");
        require(recipient == actor || admin, FORBIDDEN, "只有运营主管可以为他人分配审核");
        require(editorial.permissions(recipient).contains("review"), BAD_REQUEST, "该人员没有审核权限");
        Long current = workflow.assignee(task);
        require(current == null || current.equals(actor) || admin, CONFLICT, "任务已由另一位审核员领取");
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime target = deadline == null ? now.plusHours(24) : deadline;
        require(target.isAfter(now) && !target.isAfter(now.plusDays(30)), BAD_REQUEST, "审核期限须在未来 30 天内");
        if (Objects.equals(current,recipient) && deadline == null) return;
        workflow.assignTask(task,recipient,target);
        String action = current == null && recipient == actor ? "CLAIM" : "ASSIGN";
        workflow.assignmentEvent(task,actor,recipient,action,target);
        editorial.audit(actor,"review",action.equals("CLAIM") ? "CLAIM_REVIEW" : "ASSIGN_REVIEW",task);
    }

    @Transactional
    public void release(long task,long actor) {
        requirePending(task);
        Long current = workflow.assignee(task);
        require(current != null, CONFLICT, "任务尚未分配");
        require(current.equals(actor) || editorial.permissions(actor).contains("admin"), FORBIDDEN, "仅当前经办人或运营主管可释放工单");
        LocalDateTime priorDeadline = workflow.deadline(task);
        workflow.releaseTask(task);
        workflow.assignmentEvent(task,actor,current,"RELEASE",priorDeadline);
        editorial.audit(actor,"review","RELEASE_REVIEW",task);
    }

    private void requirePending(long task) {
        String status = workflow.lockTask(task);
        require(status != null, NOT_FOUND, "审核任务不存在");
        require("PENDING".equals(status), CONFLICT, "只有待处理任务可分配");
    }
}

