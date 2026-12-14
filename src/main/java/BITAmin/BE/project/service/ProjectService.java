package BITAmin.BE.project.service;

import BITAmin.BE.global.exception.CustomException;
import BITAmin.BE.global.exception.ErrorCode;
import BITAmin.BE.global.generic.GenericService;
import BITAmin.BE.project.dto.ProjectDetail;
import BITAmin.BE.project.dto.ProjectInfoDto;
import BITAmin.BE.project.dto.ProjectPpt;
import BITAmin.BE.project.dto.ProjectThumbnail;
import BITAmin.BE.project.entity.Project;
import BITAmin.BE.project.enums.Award;
import BITAmin.BE.project.repository.ProjectRepository;
import BITAmin.BE.global.config.CacheConfig;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.CachePut;
import org.springframework.cache.annotation.Cacheable;
import BITAmin.BE.global.util.CdnUrls;
import org.springframework.transaction.annotation.Transactional;
import BITAmin.BE.project.dto.ProjectListRow;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.Arrays;
import java.util.List;

@Slf4j
@Service
public class ProjectService {
    private final ProjectRepository projectRepository;
    private final GenericService<Project, ProjectInfoDto> service;
    private final CdnUrls cdnUrls;
    private final S3Service s3Service;

    public ProjectService(ProjectRepository projectRepository, CdnUrls cdnUrls, S3Service s3Service) {
        this.projectRepository = projectRepository;
        this.cdnUrls = cdnUrls;
        this.s3Service = s3Service;
        this.service = new GenericService<>(projectRepository);
    }

    @CacheEvict(cacheNames = CacheConfig.PROJECT_LIST, allEntries = true)
    public ProjectInfoDto uploadFileInfo(ProjectInfoDto dto){
        Project projectInfo = dto.toEntity(dto);
        ProjectInfoDto savedDto = service.save(projectInfo);
        return savedDto;
    }
    @CacheEvict(cacheNames = CacheConfig.PROJECT_LIST, allEntries = true)
    public void deleteProject(Long projectId){
        service.delete(projectId);
    }

    /**
     * 프로젝트와 그 썸네일·발표 파일(S3)을 지웁니다.
     * DB를 먼저 지우고, 파일 삭제 실패는 로그만 남깁니다(남은 파일은 화면에 안 보임).
     */
    /**
     * 삭제 대상 id 결정. projectTitle은 이전 프론트 호환용이며, 제목이 겹치면 엉뚱한 프로젝트를 지울 수 있어 projectId 우선.
     */
    public Long resolveProjectId(Long projectId, String projectTitle) {
        if (projectId != null) {
            return projectId;
        }
        if (projectTitle == null || projectTitle.isBlank()) {
            throw new CustomException(ErrorCode.DB_NOT_FOUND);
        }
        return projectRepository.findIdByTitle(projectTitle)
                .orElseThrow(() -> new CustomException(ErrorCode.DB_NOT_FOUND));
    }

    @CacheEvict(cacheNames = CacheConfig.PROJECT_LIST, allEntries = true)
    public void deleteProjectWithFiles(Long projectId) {
        Project project = projectRepository.findById(projectId)
                .orElseThrow(() -> new CustomException(ErrorCode.DB_NOT_FOUND));
        List<String> keys = java.util.stream.Stream.of(project.getThumbnail(), project.getPpt())
                .map(s3Service::keyOf)
                .filter(java.util.Objects::nonNull)
                .toList();
        projectRepository.delete(project);
        for (String key : keys) {
            try {
                s3Service.deleteObject(key);
            } catch (Exception e) {
                log.warn("프로젝트 파일 삭제 실패 key={} ({})", key, e.toString());
            }
        }
    }
    @Transactional
    @CacheEvict(cacheNames = CacheConfig.PROJECT_LIST, allEntries = true)
    public ProjectInfoDto updateProject(Long projectId, ProjectInfoDto dto){
        Project project = projectRepository.findById(projectId)
                .orElseThrow(() -> new CustomException(ErrorCode.DB_NOT_FOUND));
        service.update(projectId, dto);
        return ProjectInfoDto.fromEntity(project);
    }
    @Transactional(readOnly = true)
    public ProjectDetail getCertainProject(Long projectId){
        Project project = projectRepository.findById(projectId)
                .orElseThrow(() -> new CustomException(ErrorCode.DB_NOT_FOUND));
        ProjectDetail d = ProjectDetail.fromEntity(project);
        return new ProjectDetail(d.projectId(), d.title(), d.category(), d.description(), d.cohort(), d.period(),
                d.award(), d.member(), d.startDate(), d.endDate(), cdnUrls.rewrite(d.ppt()), cdnUrls.rewrite(d.thumbnail()));
    }
    @Transactional(readOnly = true)
    public ProjectPpt getProjectPpt(Long projectId){
        Project project = projectRepository.findById(projectId)
                .orElseThrow(() -> new CustomException(ErrorCode.DB_NOT_FOUND));
        return new ProjectPpt(cdnUrls.rewrite(project.getPpt()));
    }
    @Transactional
    @CacheEvict(cacheNames = CacheConfig.PROJECT_LIST, allEntries = true)
    public void saveUrl(String type, String url, Long projectId) {
        Project project = projectRepository.findById(projectId)
                .orElseThrow(() -> new CustomException(ErrorCode.DB_NOT_FOUND));
        // MIME 타입도 처리
        if (type.startsWith("thumbnail")) {
            project.setThumbnail(url);
        } else if (type.startsWith("ppt") ||
                type.equals("application/vnd.ms-powerpoint") ||
                type.equals("application/vnd.openxmlformats-officedocument.presentationml.presentation")) {
            project.setPpt(url);
        } else if (type.startsWith("pdf") ||
                type.equals("application/pdf")) {
            project.setPpt(url);
        } else {
            throw new IllegalArgumentException("지원하지 않는 type: " + type);
        }

        projectRepository.save(project);
    }
    /**
     * 프로젝트 PPT가 아직 {@code expectedUrl}일 때만 {@code newUrl}로 바꿉니다.
     * 압축하는 동안 사용자가 다른 파일을 올렸으면 바꾸지 않습니다.
     */
    @Transactional
    @CacheEvict(cacheNames = CacheConfig.PROJECT_LIST, allEntries = true)
    public boolean replacePptIfUnchanged(Long projectId, String expectedUrl, String newUrl) {
        Project project = projectRepository.findById(projectId)
                .orElseThrow(() -> new CustomException(ErrorCode.DB_NOT_FOUND));
        if (!expectedUrl.equals(project.getPpt())) {
            return false;
        }
        project.setPpt(newUrl);
        return true;
    }

    @Transactional(readOnly = true)
    @Cacheable(CacheConfig.PROJECT_LIST)
    public List<ProjectThumbnail> getAllProjects() {
        return loadAllProjects();
    }

    /** 캐시를 새 값으로 채웁니다(ListCacheWarmer가 주기적으로 호출). */
    @Transactional(readOnly = true)
    @CachePut(cacheNames = CacheConfig.PROJECT_LIST, key = "T(org.springframework.cache.interceptor.SimpleKey).EMPTY")
    public List<ProjectThumbnail> refreshAllProjects() {
        return loadAllProjects();
    }

    private List<ProjectThumbnail> loadAllProjects() {
        List<ProjectListRow> rows = projectRepository.findListRows();

        return rows.stream()
                .map(row -> new ProjectThumbnail(
                        row.projectId(),
                        cdnUrls.rewrite(row.thumbnail()),
                        cdnUrls.rewrite(row.ppt()),
                        row.title(),
                        row.cohort() == null
                                ? List.of()
                                : Arrays.stream(row.cohort().split(","))
                                .map(String::trim)
                                .toList(),
                        row.category(),
                        row.period(),
                        row.member(),
                        row.award()
                ))
                .toList();
    }
}
