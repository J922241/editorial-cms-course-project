package edu.course.cms.service;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

final class RevisionDiff {
    private static final int MAX_MATRIX_CELLS = 180_000;

    record Line(String kind, Integer beforeLine, Integer afterLine, String text) {}
    record Result(List<Line> lines, int additions, int removals, boolean coarse) {}

    private RevisionDiff() {}

    static Result compare(String oldBody, String newBody) {
        String[] before = oldBody.split("\\R", -1);
        String[] after = newBody.split("\\R", -1);
        List<Line> changes = new ArrayList<>();
        int prefix = 0;
        while (prefix < before.length && prefix < after.length && Objects.equals(before[prefix], after[prefix])) {
            changes.add(new Line("same", prefix+1, prefix+1, before[prefix]));
            prefix++;
        }
        int beforeEnd = before.length;
        int afterEnd = after.length;
        while (beforeEnd > prefix && afterEnd > prefix && Objects.equals(before[beforeEnd-1], after[afterEnd-1])) {
            beforeEnd--;
            afterEnd--;
        }
        int oldSize = beforeEnd-prefix;
        int newSize = afterEnd-prefix;
        boolean coarse = (long)(oldSize+1)*(newSize+1) > MAX_MATRIX_CELLS;
        if (coarse) {
            for (int i = prefix; i < beforeEnd; i++) changes.add(new Line("remove", i+1, null, before[i]));
            for (int j = prefix; j < afterEnd; j++) changes.add(new Line("add", null, j+1, after[j]));
        } else {
            appendMiddle(changes, before, after, prefix, oldSize, newSize);
        }
        for (int i = beforeEnd, j = afterEnd; i < before.length; i++, j++) {
            changes.add(new Line("same", i+1, j+1, before[i]));
        }
        int added = 0;
        int removed = 0;
        for (Line line : changes) {
            if (line.kind().equals("add")) added++;
            if (line.kind().equals("remove")) removed++;
        }
        return new Result(List.copyOf(changes), added, removed, coarse);
    }

    private static void appendMiddle(List<Line> changes,String[] before,String[] after,int start,int oldSize,int newSize) {
        int[][] matches = new int[oldSize+1][newSize+1];
        for (int i = oldSize-1; i >= 0; i--) {
            for (int j = newSize-1; j >= 0; j--) {
                matches[i][j] = before[start+i].equals(after[start+j]) ? 1 + matches[i+1][j+1]
                        : Math.max(matches[i+1][j], matches[i][j+1]);
            }
        }
        int i = 0;
        int j = 0;
        while (i < oldSize || j < newSize) {
            if (i < oldSize && j < newSize && before[start+i].equals(after[start+j])) {
                changes.add(new Line("same",start+i+1,start+j+1,before[start+i]));
                i++;
                j++;
            } else if (i < oldSize && (j == newSize || matches[i+1][j] >= matches[i][j+1])) {
                changes.add(new Line("remove",start+i+1,null,before[start+i]));
                i++;
            } else {
                changes.add(new Line("add",null,start+j+1,after[start+j]));
                j++;
            }
        }
    }
}
