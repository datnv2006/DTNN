package com.fis.approval.model;

/** Bước đang mở đã giao: id task, khoá bước BPMN, tên bước (= chuỗi mốc chân ký), người được giao. */
public record AssignedTask(String taskId, String taskDefKey, String stepName, String assignee) {
}
