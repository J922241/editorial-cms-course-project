package edu.course.cms.web;

record ApiResponse<T>(int code, String message, T data) {
    static <T> ApiResponse<T> ok(T data) { return new ApiResponse<>(0, "操作成功", data); }
}
