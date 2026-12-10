package BITAmin.BE.project.dto;

import BITAmin.BE.project.enums.Award;

/** 프로젝트 목록용 조회 결과. 목록에 안 쓰는 description(TEXT)·날짜는 읽지 않습니다. */
public record ProjectListRow(
        Long projectId,
        String thumbnail,
        String ppt,
        String title,
        String cohort,
        String category,
        String period,
        String member,
        Award award
) {}
