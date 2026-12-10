package BITAmin.BE.project.dto;

public record UploadCompleteRequest(
        Long projectId,
        String type,
        String key
) {}
