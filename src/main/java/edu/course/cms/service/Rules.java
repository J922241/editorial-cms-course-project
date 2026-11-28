package edu.course.cms.service;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

public final class Rules {
    private Rules() {}

    public static void require(boolean valid, HttpStatus status, String message) {
        if (!valid) throw new ResponseStatusException(status, message);
    }

    public static String text(String input, int max, String label) {
        String value = input == null ? "" : input.strip();
        require(!value.isEmpty() && value.length() <= max, HttpStatus.BAD_REQUEST,
                label + "须填写且最多 " + max + " 字");
        return value;
    }

    public static void order(int number) {
        require(number >= 0 && number <= 9999, HttpStatus.BAD_REQUEST, "排序须在 0 至 9999 之间");
    }
}
